package id.movio.app.data

/**
 * Orkestrasi registry provider: menjembatani runtime (keadaan hidup di
 * memori proses pembantu) dengan [RegistryStore] (ingatan permanen).
 *
 * Aturannya:
 * - Setiap impor yang berhasil tercatat permanen beserta sumbernya.
 * - Setiap kegagalan impor tercatat di Hasil Import dengan alasan manusia
 *   dan kode galat terstrukturnya — tidak ada kegagalan yang hilang diam-diam.
 * - Daftar provider dari runtime diselaraskan ke ingatan permanen tanpa
 *   menimpa keputusan pengguna (aktif/nonaktif tidak pernah diatur ulang
 *   oleh penyelarasan).
 * - Pemulihan: bila ingatan permanen punya provider aktif yang tidak ada
 *   di runtime, runtime diminta mengimpor ulang artefak tersimpannya.
 *
 * Semua fungsi memblokir — panggil dari dispatcher IO.
 */
class RegistryRepository(
    private val store: RegistryStore,
    private val client: HttpCompanionClient,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {

    /** Selaraskan daftar runtime ke ingatan permanen. Mengembalikan catatan kini. */
    fun syncWithRuntime(): List<ArtifactRecord> {
        val infos = client.providersInfo()
        for (info in infos) {
            if (info.contentSha256.isEmpty()) continue
            val existing = store.artifactByContentSha(info.contentSha256)
                ?: store.artifactByProviderId(info.id)
            store.upsertArtifact(
                ArtifactRecord(
                    contentSha = info.contentSha256,
                    fileSha = info.fileSha256.ifEmpty { existing?.fileSha ?: "" },
                    providerId = info.id,
                    name = info.name,
                    version = info.version,
                    repoId = info.repoId ?: existing?.repoId,
                    source = existing?.source ?: when (info.repoId) {
                        SEED_REPO_ID -> "seed"
                        null -> "file"
                        else -> "repository"
                    },
                    enabled = existing?.enabled ?: true,
                    access = info.access ?: existing?.access,
                    authorization = info.authorization ?: existing?.authorization,
                    rights = info.rights ?: existing?.rights,
                    proofStage = ProviderLabels.higherProofStage(existing?.proofStage, info.proofStage),
                    fileName = existing?.fileName ?: runtimeFileName(info.name),
                    updatedMs = nowMs(),
                ),
            )
        }
        return store.artifacts()
    }

    /**
     * Impor satu artefak dan catat hasilnya. [source] salah satu dari
     * "seed" | "repository" | "bundled" | "file". Mengembalikan laporan
     * runtime apa adanya supaya pemanggil bisa menampilkannya.
     */
    /**
     * [repositoryId] adalah id verifikasi yang diteruskan ke runtime
     * (hanya untuk repository bertanda tangan yang kuncinya tertanam).
     * [recordRepoId] adalah id katalog yang dicatat pada artefaknya —
     * untuk repository CloudStream biasa keduanya berbeda: impornya lewat
     * jalur pin tanpa id, tetapi catatannya tetap menunjuk repository
     * asalnya supaya pemeriksaan pembaruan tahu ke mana bertanya.
     */
    fun importAndRecord(
        artifactName: String,
        bytes: ByteArray,
        repositoryId: String?,
        source: String,
        recordRepoId: String? = repositoryId,
        attestedProofStage: String? = null,
        attestedAccess: String? = null,
        attestedAuthorization: String? = null,
        attestedRights: String? = null,
        recordOutcome: String = "installed",
        recordDetail: String? = null,
    ): ImportReport {
        val report = client.importArtifactDetailed(artifactName, bytes, repositoryId)
        val now = nowMs()
        if (report.ok && report.providerIds.isNotEmpty()) {
            // Selaraskan dari runtime supaya hash isi + klasifikasi yang
            // tercatat adalah yang runtime sendiri laporkan.
            val infos = runCatching { client.providersInfo() }.getOrDefault(emptyList())
            val byId = infos.associateBy { it.id }
            for (id in report.providerIds) {
                val info = byId[id]
                val contentSha = info?.contentSha256?.ifEmpty { null }
                    ?: report.contentSha256
                    ?: continue
                val existing = store.artifactByContentSha(contentSha)
                store.upsertArtifact(
                    ArtifactRecord(
                        contentSha = contentSha,
                        fileSha = info?.fileSha256?.ifEmpty { null } ?: report.fileSha256 ?: existing?.fileSha ?: "",
                        providerId = id,
                        name = info?.name ?: artifactName.substringBeforeLast('.'),
                        version = info?.version ?: existing?.version ?: 0,
                        repoId = recordRepoId ?: info?.repoId ?: existing?.repoId,
                        source = source,
                        enabled = existing?.enabled ?: true,
                        access = info?.access ?: attestedAccess ?: existing?.access,
                        authorization = info?.authorization ?: attestedAuthorization ?: existing?.authorization,
                        rights = info?.rights ?: attestedRights ?: existing?.rights,
                        proofStage = ProviderLabels.higherProofStage(
                            ProviderLabels.higherProofStage(existing?.proofStage, info?.proofStage),
                            attestedProofStage,
                        ),
                        fileName = artifactName,
                        updatedMs = now,
                    ),
                )
            }
            val names = report.providerIds.joinToString(", ")
            store.recordImportResult(
                title = names,
                detail = recordDetail ?: when (source) {
                    "seed" -> "Terpasang dari daftar awal."
                    "repository" -> "Terpasang dari repository."
                    "bundled" -> "Terpasang dari inti terbundel aplikasi."
                    else -> "Terpasang dari berkas."
                },
                outcome = recordOutcome,
                errorCode = null,
                createdMs = now,
            )
        } else {
            store.recordImportResult(
                title = artifactName.substringBeforeLast('.'),
                detail = ProviderLabels.importErrorReason(report.errorCode),
                outcome = "rejected",
                errorCode = report.errorCode,
                createdMs = now,
            )
        }
        return report
    }

    /**
     * Pulihkan registry runtime dari ingatan permanen bila ada provider
     * aktif yang hilang dari runtime. Mengembalikan true bila pemulihan
     * dijalankan (dipakai penjaga kesehatan untuk menandai perubahan).
     */
    fun restoreIfNeeded(): Boolean {
        val artifacts = store.artifacts()
        if (artifacts.isEmpty()) return false
        val runtimeIds = runCatching { client.providersInfo() }.getOrDefault(emptyList())
            .map { it.id }.toSet()
        val missing = artifacts.filter { it.enabled && it.providerId !in runtimeIds }
        if (missing.isEmpty()) return false
        val disabled = artifacts.filter { !it.enabled }.map { it.contentSha }
        val items = runCatching { client.restoreRegistry(disabled) }.getOrDefault(emptyList())
        val now = nowMs()
        var restoredCount = 0
        for (item in items) {
            when {
                item.ok -> restoredCount += item.providerIds.size
                item.errorCode == "DISABLED" -> Unit // keadaan nonaktif memang ditegakkan
                else -> store.recordImportResult(
                    title = item.file.substringBeforeLast('.'),
                    detail = ProviderLabels.importErrorReason(item.errorCode),
                    outcome = "rejected",
                    errorCode = item.errorCode,
                    createdMs = now,
                )
            }
        }
        if (restoredCount > 0) {
            store.recordImportResult(
                title = "Registry dipulihkan",
                detail = "$restoredCount provider kembali terdaftar sesudah runtime menyala lagi.",
                outcome = "info",
                errorCode = null,
                createdMs = now,
            )
            runCatching { syncWithRuntime() }
        }
        return true
    }

    fun setEnabled(record: ArtifactRecord, enabled: Boolean) {
        store.setEnabled(record.contentSha, enabled)
    }

    /**
     * Hapus provider sepenuhnya: runtime menghapus artefak tersimpan +
     * providernya, lalu catatan permanennya dibuang — jadi pemulihan
     * registry tidak mengembalikannya. Judul-judulnya di Koleksi tidak
     * ikut terhapus; sumbernya saja yang berhenti ada.
     */
    fun forget(record: ArtifactRecord) {
        runCatching { client.deleteArtifact(record.fileName) }
        store.deleteArtifact(record.contentSha)
        store.recordImportResult(
            title = record.name,
            detail = "Provider dihapus dari aplikasi. Judulnya di Koleksi tidak ikut terhapus.",
            outcome = "info",
            errorCode = null,
            createdMs = nowMs(),
        )
    }

    companion object {
        const val SEED_REPO_ID = "movio-seed"

        /** Nama berkas artefak seperti yang dipakai runtime untuk menyimpannya. */
        fun runtimeFileName(providerName: String): String =
            providerName.replace(Regex("[^A-Za-z0-9_.-]"), "_") + ".cs3"
    }
}
