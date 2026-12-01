package id.movio.app.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

/** Satu repository yang dikenal sudut Provider. */
data class RepositoryRecord(
    val repoId: String,
    val name: String,
    val url: String,
    /** "seed" untuk sumber daftar awal, "cloudstream" untuk repository format CloudStream. */
    val kind: String,
    val addedSeq: Long,
    val lastCheckMs: Long?,
    val lastResult: String?,
)

/** Satu artefak provider yang tercatat permanen, dikunci hash isinya. */
data class ArtifactRecord(
    val contentSha: String,
    val fileSha: String,
    val providerId: String,
    val name: String,
    val version: Int,
    val repoId: String?,
    /** "seed" | "repository" | "bundled" | "file" */
    val source: String,
    val enabled: Boolean,
    val access: String?,
    val authorization: String?,
    val rights: String?,
    val proofStage: String?,
    val fileName: String,
    val updatedMs: Long,
)

/** Satu baris riwayat Hasil Import. */
data class ImportResultRecord(
    val seq: Long,
    val createdMs: Long,
    val title: String,
    val detail: String,
    /** "installed" | "updated" | "rejected" | "skipped" | "info" */
    val outcome: String,
    val errorCode: String?,
)

/**
 * Penyimpanan registry provider & repository di basis data yang sama
 * dengan Koleksi. Registry runtime hidup di memori proses pembantu dan
 * boleh hilang kapan saja; tabel-tabel inilah ingatan permanennya —
 * dari sinilah pemulihan registry membaca siapa saja yang seharusnya
 * terdaftar, dan siapa yang sedang dinonaktifkan.
 */
class RegistryStore(private val db: SQLiteDatabase) {

    // ---------- repositories ----------

    fun repositories(): List<RepositoryRecord> =
        db.rawQuery(
            "SELECT repo_id, name, url, kind, added_seq, last_check_ms, last_result " +
                "FROM repositories ORDER BY added_seq",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    RepositoryRecord(
                        repoId = c.getString(0),
                        name = c.getString(1),
                        url = c.getString(2),
                        kind = c.getString(3),
                        addedSeq = c.getLong(4),
                        lastCheckMs = if (c.isNull(5)) null else c.getLong(5),
                        lastResult = if (c.isNull(6)) null else c.getString(6),
                    ),
                )
            }
        }

    fun repository(repoId: String): RepositoryRecord? =
        repositories().firstOrNull { it.repoId == repoId }

    fun repositoryByUrl(url: String): RepositoryRecord? =
        repositories().firstOrNull { it.url == url }

    fun upsertRepository(record: RepositoryRecord) {
        val values = ContentValues().apply {
            put("repo_id", record.repoId)
            put("name", record.name)
            put("url", record.url)
            put("kind", record.kind)
            put("added_seq", record.addedSeq)
            putNullableLong("last_check_ms", record.lastCheckMs)
            putNullableText("last_result", record.lastResult)
        }
        db.insertWithOnConflict("repositories", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteRepository(repoId: String) {
        db.delete("repositories", "repo_id = ?", arrayOf(repoId))
    }

    // ---------- artifacts ----------

    fun artifacts(): List<ArtifactRecord> =
        db.rawQuery(
            "SELECT content_sha, file_sha, provider_id, name, version, repo_id, source, enabled, " +
                "access, authorization, rights, proof_stage, file_name, updated_ms " +
                "FROM provider_artifacts ORDER BY name",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    ArtifactRecord(
                        contentSha = c.getString(0),
                        fileSha = c.getString(1),
                        providerId = c.getString(2),
                        name = c.getString(3),
                        version = c.getInt(4),
                        repoId = if (c.isNull(5)) null else c.getString(5),
                        source = c.getString(6),
                        enabled = c.getInt(7) != 0,
                        access = if (c.isNull(8)) null else c.getString(8),
                        authorization = if (c.isNull(9)) null else c.getString(9),
                        rights = if (c.isNull(10)) null else c.getString(10),
                        proofStage = if (c.isNull(11)) null else c.getString(11),
                        fileName = c.getString(12),
                        updatedMs = c.getLong(13),
                    ),
                )
            }
        }

    fun artifactByProviderId(providerId: String): ArtifactRecord? =
        artifacts().firstOrNull { it.providerId == providerId }

    fun artifactByContentSha(contentSha: String): ArtifactRecord? =
        artifacts().firstOrNull { it.contentSha == contentSha }

    fun upsertArtifact(record: ArtifactRecord) {
        val values = ContentValues().apply {
            put("content_sha", record.contentSha)
            put("file_sha", record.fileSha)
            put("provider_id", record.providerId)
            put("name", record.name)
            put("version", record.version)
            putNullableText("repo_id", record.repoId)
            put("source", record.source)
            put("enabled", if (record.enabled) 1 else 0)
            putNullableText("access", record.access)
            putNullableText("authorization", record.authorization)
            putNullableText("rights", record.rights)
            putNullableText("proof_stage", record.proofStage)
            put("file_name", record.fileName)
            put("updated_ms", record.updatedMs)
        }
        db.insertWithOnConflict("provider_artifacts", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        // Satu provider hanya punya satu artefak aktif: baris versi lain dari
        // berkas yang sama adalah sisa versi lama (mis. sesudah pembaruan)
        // dan dibersihkan supaya pemulihan tidak mengimpor berkas dua kali.
        db.delete(
            "provider_artifacts",
            "provider_id = ? AND file_name = ? AND content_sha != ?",
            arrayOf(record.providerId, record.fileName, record.contentSha),
        )
    }

    fun setEnabled(contentSha: String, enabled: Boolean) {
        val values = ContentValues().apply { put("enabled", if (enabled) 1 else 0) }
        db.update("provider_artifacts", values, "content_sha = ?", arrayOf(contentSha))
    }

    fun deleteArtifact(contentSha: String) {
        db.delete("provider_artifacts", "content_sha = ?", arrayOf(contentSha))
    }

    // ---------- import results ----------

    fun recordImportResult(title: String, detail: String, outcome: String, errorCode: String?, createdMs: Long) {
        val values = ContentValues().apply {
            put("created_ms", createdMs)
            put("title", title)
            put("detail", detail)
            put("outcome", outcome)
            putNullableText("error_code", errorCode)
        }
        db.insert("import_results", null, values)
        // Riwayat hasil import adalah catatan sudut Provider, bukan arsip
        // abadi: simpan 100 baris terakhir saja.
        db.execSQL(
            "DELETE FROM import_results WHERE seq NOT IN " +
                "(SELECT seq FROM import_results ORDER BY seq DESC LIMIT 100)",
        )
    }

    fun importResults(limit: Int = 50): List<ImportResultRecord> =
        db.rawQuery(
            "SELECT seq, created_ms, title, detail, outcome, error_code " +
                "FROM import_results ORDER BY seq DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    ImportResultRecord(
                        seq = c.getLong(0),
                        createdMs = c.getLong(1),
                        title = c.getString(2),
                        detail = c.getString(3),
                        outcome = c.getString(4),
                        errorCode = if (c.isNull(5)) null else c.getString(5),
                    ),
                )
            }
        }
}

private fun ContentValues.putNullableText(key: String, value: String?) {
    if (value == null) putNull(key) else put(key, value)
}

private fun ContentValues.putNullableLong(key: String, value: Long?) {
    if (value == null) putNull(key) else put(key, value)
}
