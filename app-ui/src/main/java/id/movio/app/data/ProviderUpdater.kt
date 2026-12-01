package id.movio.app.data

import java.security.MessageDigest

/** Kandidat pembaruan satu provider dari sumbernya sendiri. */
data class UpdateCandidate(
    val record: ArtifactRecord,
    val newVersion: Int,
    val downloadUrl: String,
    /** Sidik berkas baru menurut sumbernya (daftar bertanda tangan / deklarasi repository); null bila sumber tidak menyatakannya. */
    val expectedFileSha256: String?,
    val fileName: String,
    val sourceLabel: String,
)

/**
 * Pembaruan mandiri provider: provider memeriksa sumbernya sendiri —
 * daftar awal bertanda tangan untuk provider seed, daftar plugin
 * repository untuk provider repository — dan memasang versi yang lebih
 * baru lewat jalur impor biasa. Verifikasi tidak dikendorkan sedikit pun:
 * sidik berkas diperiksa terhadap pernyataan sumber, dan impornya sendiri
 * tetap melewati verifikasi tanda tangan/pin runtime. Versi yang gagal
 * verifikasi ditolak sebelum berkas lama disentuh, jadi versi lama tetap
 * terdaftar dan catatan manusianya masuk Hasil Import.
 *
 * Semua fungsi memblokir — panggil dari dispatcher IO.
 */
class ProviderUpdater(
    private val store: RegistryStore,
    private val registry: RegistryRepository,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {

    /** Cari kandidat pembaruan untuk satu provider; null bila tidak ada / sumber tak terjangkau. */
    fun check(record: ArtifactRecord, seedSources: List<String>): UpdateCandidate? {
        return when {
            record.repoId == SeedKeys.REPO_ID || record.source == "seed" -> checkSeed(record, seedSources)
            record.repoId != null -> checkRepository(record)
            else -> null
        }
    }

    private fun checkSeed(record: ArtifactRecord, seedSources: List<String>): UpdateCandidate? {
        val bootstrap = SeedBootstrap(store, registry, nowMs)
        val list = bootstrap.fetchVerifiedList(seedSources) ?: return null
        val entry = list.entries.firstOrNull { it.name == record.name } ?: return null
        if (entry.version <= record.version) return null
        return UpdateCandidate(
            record = record,
            newVersion = entry.version,
            downloadUrl = list.sourceBase + entry.file,
            expectedFileSha256 = entry.fileSha256,
            fileName = entry.file,
            sourceLabel = "daftar awal",
        )
    }

    private fun checkRepository(record: ArtifactRecord): UpdateCandidate? {
        val repo = store.repository(record.repoId ?: return null) ?: return null
        val preview = runCatching { RepositoryCatalog.fetch(repo.url) }.getOrNull() ?: return null
        store.upsertRepository(
            repo.copy(lastCheckMs = nowMs(), lastResult = "Diperiksa dari sudut Provider."),
        )
        val plugin = preview.plugins.firstOrNull {
            it.internalName == record.name || it.name == record.name
        } ?: return null
        if (plugin.version <= record.version) return null
        return UpdateCandidate(
            record = record,
            newVersion = plugin.version,
            downloadUrl = plugin.url,
            expectedFileSha256 = plugin.fileHash,
            fileName = plugin.internalName + ".cs3",
            sourceLabel = repo.name,
        )
    }

    /**
     * Pasang kandidat pembaruan. Mengembalikan kalimat hasil manusia:
     * sukses, atau alasan penolakannya (versi lama tetap terdaftar).
     */
    fun apply(candidate: UpdateCandidate): String {
        val record = candidate.record
        val bytes = try {
            HttpFetch.getBytes(candidate.downloadUrl, maxBytes = 16 * 1024 * 1024)
        } catch (e: FetchException) {
            val detail = "Pembaruan ${record.name} ke versi ${candidate.newVersion} tidak bisa diambil dari ${candidate.sourceLabel}."
            store.recordImportResult(record.name, detail, "rejected", "FETCH_${e.kind.name}", nowMs())
            return detail
        }
        if (candidate.expectedFileSha256 != null) {
            val actual = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
            if (!actual.equals(candidate.expectedFileSha256, true)) {
                val detail = "Isi berkas versi ${candidate.newVersion} tidak cocok dengan sidik yang dinyatakan ${candidate.sourceLabel} — versi ${record.version} tetap dipakai."
                store.recordImportResult(record.name, detail, "rejected", "SHA_MISMATCH", nowMs())
                return detail
            }
        }
        val report = registry.importAndRecord(
            artifactName = candidate.fileName,
            bytes = bytes,
            // Hanya sumber bertanda tangan yang impornya membawa id
            // verifikasi; repository biasa tetap lewat jalur pin.
            repositoryId = if (record.source == "seed") SeedKeys.REPO_ID else null,
            recordRepoId = record.repoId,
            source = record.source,
            recordOutcome = "updated",
            recordDetail = "Diperbarui ke versi ${candidate.newVersion} dari ${candidate.sourceLabel}.",
        )
        return if (report.ok) {
            "${record.name} diperbarui ke versi ${candidate.newVersion}."
        } else {
            "Pembaruan ${record.name} ditolak: ${ProviderLabels.importErrorReason(report.errorCode)} Versi ${record.version} tetap dipakai."
        }
    }
}
