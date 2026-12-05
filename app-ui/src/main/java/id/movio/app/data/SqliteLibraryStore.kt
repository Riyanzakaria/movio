package id.movio.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteOpenHelper
import id.movio.domain.HistoryRow
import id.movio.domain.TastePref
import id.movio.domain.TitleKind
import id.movio.domain.WatchlistEntry

/**
 * Implementasi SQLite dari [LibraryStore]. SQL hanya hidup di berkas
 * ini; kebijakan (ambang, retensi, resolusi) tidak tahu-menahu soal
 * basis data.
 */
class SqliteLibraryStore(private val db: SQLiteDatabase) : LibraryStore {

    /** Basis data yang sama untuk penyimpanan lain yang berbagi berkas ini (mis. identitas lokal). */
    val database: SQLiteDatabase get() = db

    init {
        // Penyembuhan skema setiap buka: penambahan kolom versi ini
        // idempoten dan murah, jadi tidak digantungkan pada catatan
        // versi SQLiteOpenHelper saja. Berkas warisan yang versinya
        // sudah terlanjur naik tanpa kolomnya ikut pulih di sini,
        // sebelum kueri pertama berjalan.
        LibrarySchema.ensureColumns(db)
    }

    override fun <T> inTransaction(block: () -> T): T {
        db.beginTransaction()
        try {
            val result = block()
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    /** Lipat WAL ke berkas utama supaya salinan berkas memuat seluruh isi terkini. */
    fun checkpoint() {
        db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
    }

    override fun nextSeq(): Long {
        val current = db.query(
            "library_meta", arrayOf("value"), "key = ?", arrayOf(KEY_SEQ),
            null, null, null,
        ).use { c -> if (c.moveToFirst()) c.getString(0).toLongOrNull() ?: 0L else 0L }
        val next = current + 1
        val values = ContentValues().apply {
            put("key", KEY_SEQ)
            put("value", next.toString())
        }
        db.insertWithOnConflict("library_meta", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        return next
    }

    // ---------- watchlist ----------

    override fun upsertWatchlist(entry: WatchlistEntry) {
        val values = ContentValues().apply {
            put("title_key", entry.titleKey)
            put("title_name", entry.titleName)
            put("kind", entry.kind.name)
            putNullable("year", entry.year)
            putNullable("poster_url", entry.posterUrl)
            putNullable("provider_id", entry.providerId)
            putNullable("title_url", entry.titleUrl)
            put("added_seq", entry.addedSeq)
        }
        db.insertWithOnConflict("watchlist", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun deleteWatchlist(titleKey: String) {
        db.delete("watchlist", "title_key = ?", arrayOf(titleKey))
    }

    override fun watchlistEntry(titleKey: String): WatchlistEntry? =
        db.rawQuery(
            "SELECT title_key, title_name, kind, year, poster_url, provider_id, title_url, added_seq " +
                "FROM watchlist WHERE title_key = ?",
            arrayOf(titleKey),
        ).use { c -> if (c.moveToFirst()) c.readWatchlist() else null }

    override fun watchlistAll(): List<WatchlistEntry> =
        db.rawQuery(
            "SELECT title_key, title_name, kind, year, poster_url, provider_id, title_url, added_seq " +
                "FROM watchlist ORDER BY added_seq DESC",
            null,
        ).use { c -> buildList { while (c.moveToNext()) c.readWatchlist()?.let { add(it) } } }

    // ---------- history ----------

    override fun upsertHistory(row: HistoryRow) {
        val values = ContentValues().apply {
            put("title_key", row.titleKey)
            putNullable("episode_number", row.episodeNumber)
            put("episode_index", row.episodeIndex)
            put("title_name", row.titleName)
            put("kind", row.kind.name)
            putNullable("year", row.year)
            putNullable("poster_url", row.posterUrl)
            putNullable("episode_count", row.episodeCount)
            put("provider_id", row.providerId)
            put("provider_name", row.providerName)
            putNullable("title_url", row.titleUrl)
            putNullable("episode_data", row.episodeData)
            put("position_ms", row.positionMs)
            put("duration_ms", row.durationMs)
            put("finished", if (row.finished) 1 else 0)
            put("seq", row.seq)
            putNullable("deleted_at", row.deletedAtMs)
        }
        db.insertWithOnConflict("history", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun deleteHistoryRow(titleKey: String, episodeIndex: Int) {
        db.delete("history", "title_key = ? AND episode_index = ?", arrayOf(titleKey, episodeIndex.toString()))
    }

    override fun deleteTitleHistory(titleKey: String) {
        db.delete("history", "title_key = ?", arrayOf(titleKey))
    }

    override fun historyRow(titleKey: String, episodeIndex: Int): HistoryRow? =
        db.rawQuery(
            "$HISTORY_COLUMNS FROM history WHERE title_key = ? AND episode_index = ? AND deleted_at IS NULL",
            arrayOf(titleKey, episodeIndex.toString()),
        ).use { c -> if (c.moveToFirst()) c.readHistory() else null }

    override fun historyRowByNumber(titleKey: String, episodeNumber: Int): HistoryRow? =
        db.rawQuery(
            "$HISTORY_COLUMNS FROM history WHERE title_key = ? AND episode_number = ? AND deleted_at IS NULL " +
                "ORDER BY seq DESC LIMIT 1",
            arrayOf(titleKey, episodeNumber.toString()),
        ).use { c -> if (c.moveToFirst()) c.readHistory() else null }

    override fun historyForTitle(titleKey: String): List<HistoryRow> =
        db.rawQuery(
            "$HISTORY_COLUMNS FROM history WHERE title_key = ? AND deleted_at IS NULL ORDER BY seq",
            arrayOf(titleKey),
        ).use { c -> buildList { while (c.moveToNext()) c.readHistory()?.let { add(it) } } }

    override fun latestRowPerTitle(): List<HistoryRow> =
        db.rawQuery(
            "$HISTORY_COLUMNS FROM history h WHERE h.deleted_at IS NULL AND h.seq = (" +
                "SELECT MAX(seq) FROM history WHERE title_key = h.title_key AND deleted_at IS NULL" +
                ") ORDER BY h.seq DESC",
            null,
        ).use { c -> buildList { while (c.moveToNext()) c.readHistory()?.let { add(it) } } }

    override fun latestSeqPerTitle(): Map<String, Long> =
        db.rawQuery(
            "SELECT title_key, MAX(seq) FROM history WHERE deleted_at IS NULL GROUP BY title_key",
            null,
        ).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getLong(1)) }
        }

    override fun softDeleteTitle(titleKey: String, deletedAtMs: Long) {
        val values = ContentValues().apply { put("deleted_at", deletedAtMs) }
        db.update("history", values, "title_key = ? AND deleted_at IS NULL", arrayOf(titleKey))
    }

    override fun undeleteTitle(titleKey: String) {
        val values = ContentValues().apply { putNull("deleted_at") }
        db.update("history", values, "title_key = ? AND deleted_at IS NOT NULL", arrayOf(titleKey))
    }

    override fun purgeDeletedBefore(cutoffMs: Long) {
        db.delete("history", "deleted_at IS NOT NULL AND deleted_at < ?", arrayOf(cutoffMs.toString()))
    }

    override fun refreshSnapshots(titleKey: String, titleName: String, posterUrl: String?) {
        val watchValues = ContentValues().apply {
            put("title_name", titleName)
            if (posterUrl != null) put("poster_url", posterUrl)
        }
        db.update("watchlist", watchValues, "title_key = ?", arrayOf(titleKey))
        val historyValues = ContentValues().apply {
            put("title_name", titleName)
            if (posterUrl != null) put("poster_url", posterUrl)
        }
        db.update("history", historyValues, "title_key = ?", arrayOf(titleKey))
    }

    // ---------- taste ----------

    override fun tastePref(scope: String, scopeKey: String): TastePref? =
        db.rawQuery(
            "SELECT scope, scope_key, subtitle_lang, quality, provider_id, updated_seq FROM taste_prefs " +
                "WHERE scope = ? AND scope_key = ?",
            arrayOf(scope, scopeKey),
        ).use { c -> if (c.moveToFirst()) c.readTaste() else null }

    override fun upsertTastePref(pref: TastePref) {
        val values = ContentValues().apply {
            put("scope", pref.scope)
            put("scope_key", pref.scopeKey)
            putNullable("subtitle_lang", pref.subtitleLang)
            putNullable("quality", pref.quality)
            putNullable("provider_id", pref.providerId)
            put("updated_seq", pref.updatedSeq)
        }
        db.insertWithOnConflict("taste_prefs", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun tasteAll(): List<TastePref> =
        db.rawQuery(
            "SELECT scope, scope_key, subtitle_lang, quality, provider_id, updated_seq FROM taste_prefs",
            null,
        ).use { c -> buildList { while (c.moveToNext()) add(c.readTaste()) } }

    // ---------- pembaca baris ----------

    private fun Cursor.readWatchlist(): WatchlistEntry? {
        // Baris berjenis tak dikenal dikarantina saat baca: tidak tampil,
        // tidak dihapus, dan tidak menjatuhkan pembacaan baris lain.
        val kind = parseTitleKindOrNull(getString(2)) ?: return null
        return WatchlistEntry(
            titleKey = getString(0),
            titleName = getString(1),
            kind = kind,
            year = if (isNull(3)) null else getInt(3),
            posterUrl = if (isNull(4)) null else getString(4),
            providerId = if (isNull(5)) null else getString(5),
            titleUrl = if (isNull(6)) null else getString(6),
            addedSeq = getLong(7),
        )
    }

    private fun Cursor.readHistory(): HistoryRow? {
        // Sama seperti daftar pantau: jenis tak dikenal dikarantina saat
        // baca, bukan menjatuhkan seluruh riwayat (temuan uji migrasi —
        // satu baris asing pernah membuat aplikasi berhenti saat dibuka).
        val kind = parseTitleKindOrNull(getString(4)) ?: return null
        return HistoryRow(
            titleKey = getString(0),
            episodeIndex = getInt(1),
            episodeNumber = if (isNull(2)) null else getInt(2),
            titleName = getString(3),
            kind = kind,
            year = if (isNull(5)) null else getInt(5),
            posterUrl = if (isNull(6)) null else getString(6),
            episodeCount = if (isNull(7)) null else getInt(7),
            providerId = getString(8),
            providerName = getString(9),
            titleUrl = if (isNull(10)) null else getString(10),
            episodeData = if (isNull(11)) null else getString(11),
            positionMs = getLong(12),
            durationMs = getLong(13),
            finished = getInt(14) != 0,
            seq = getLong(15),
            deletedAtMs = if (isNull(16)) null else getLong(16),
        )
    }

    private fun Cursor.readTaste(): TastePref = TastePref(
        scope = getString(0),
        scopeKey = getString(1),
        subtitleLang = if (isNull(2)) null else getString(2),
        quality = if (isNull(3)) null else getInt(3),
        providerId = if (isNull(4)) null else getString(4),
        updatedSeq = getLong(5),
    )

    companion object {
        private const val KEY_SEQ = "seq"
        private const val HISTORY_COLUMNS =
            "SELECT title_key, episode_index, episode_number, title_name, kind, year, poster_url, " +
                "episode_count, provider_id, provider_name, title_url, episode_data, position_ms, " +
                "duration_ms, finished, seq, deleted_at"
    }
}

/**
 * Parse jenis judul dari teks tersimpan, dengan jalur aman: nama yang
 * tidak dikenal (baris asing, sisa versi lain, data rusak sebagian)
 * menghasilkan null — bukan pengecualian. Data yang ditulis aplikasi
 * sendiri selalu nama enum yang sah, jadi jalur normal tidak berubah;
 * jalur aman hanya menahan baris yang memang tidak bisa ditafsirkan,
 * supaya satu baris buruk tidak menjatuhkan seluruh daftar.
 */
internal fun parseTitleKindOrNull(raw: String?): TitleKind? =
    raw?.let { name -> TitleKind.entries.firstOrNull { it.name == name } }

private fun ContentValues.putNullable(key: String, value: String?) {
    if (value == null) putNull(key) else put(key, value)
}

private fun ContentValues.putNullable(key: String, value: Int?) {
    if (value == null) putNull(key) else put(key, value)
}

private fun ContentValues.putNullable(key: String, value: Long?) {
    if (value == null) putNull(key) else put(key, value)
}

/** Skema perpustakaan versi 3. Semua pernyataan idempoten: jalur migrasi memakai ulang daftar yang sama. */
object LibrarySchema {
    const val VERSION = 3

    val CREATE_STATEMENTS = listOf(
        """
        CREATE TABLE IF NOT EXISTS watchlist (
          title_key   TEXT PRIMARY KEY,
          title_name  TEXT NOT NULL,
          kind        TEXT NOT NULL,
          year        INTEGER,
          poster_url  TEXT,
          provider_id TEXT,
          title_url   TEXT,
          added_seq   INTEGER NOT NULL
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS history (
          title_key      TEXT NOT NULL,
          episode_number INTEGER,
          episode_index  INTEGER NOT NULL,
          title_name     TEXT NOT NULL,
          kind           TEXT NOT NULL,
          year           INTEGER,
          poster_url     TEXT,
          episode_count  INTEGER,
          provider_id    TEXT NOT NULL,
          provider_name  TEXT NOT NULL,
          title_url      TEXT,
          episode_data   TEXT,
          position_ms    INTEGER NOT NULL DEFAULT 0,
          duration_ms    INTEGER NOT NULL DEFAULT 0,
          finished       INTEGER NOT NULL DEFAULT 0,
          seq            INTEGER NOT NULL,
          deleted_at     INTEGER,
          PRIMARY KEY (title_key, episode_index)
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS idx_history_seq ON history(seq DESC) WHERE deleted_at IS NULL",
        """
        CREATE TABLE IF NOT EXISTS taste_prefs (
          scope         TEXT NOT NULL,
          scope_key     TEXT NOT NULL,
          subtitle_lang TEXT,
          quality       INTEGER,
          provider_id   TEXT,
          updated_seq   INTEGER NOT NULL,
          PRIMARY KEY (scope, scope_key)
        )
        """.trimIndent(),
        "CREATE TABLE IF NOT EXISTS library_meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)",
        """
        CREATE TABLE IF NOT EXISTS local_profile (
          id           INTEGER PRIMARY KEY,
          display_name TEXT NOT NULL,
          created_at   INTEGER NOT NULL
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS room_contacts (
          contact_id TEXT PRIMARY KEY,
          name       TEXT NOT NULL,
          friend_code TEXT NOT NULL,
          code_key   TEXT NOT NULL UNIQUE,
          added_seq  INTEGER NOT NULL
        )
        """.trimIndent(),
        // --- Registry provider & repository (sudut Provider) ---
        // Keadaan ini milik pengguna, bukan milik proses runtime: runtime
        // boleh lahir kembali kosong, tabel inilah ingatan permanennya.
        """
        CREATE TABLE IF NOT EXISTS repositories (
          repo_id     TEXT PRIMARY KEY,
          name        TEXT NOT NULL,
          url         TEXT NOT NULL,
          kind        TEXT NOT NULL,
          added_seq   INTEGER NOT NULL,
          last_check_ms INTEGER,
          last_result TEXT
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS provider_artifacts (
          content_sha   TEXT PRIMARY KEY,
          file_sha      TEXT NOT NULL,
          provider_id   TEXT NOT NULL,
          name          TEXT NOT NULL,
          version       INTEGER NOT NULL DEFAULT 0,
          repo_id       TEXT,
          source        TEXT NOT NULL,
          enabled       INTEGER NOT NULL DEFAULT 1,
          access        TEXT,
          authorization TEXT,
          rights        TEXT,
          proof_stage   TEXT,
          file_name     TEXT NOT NULL,
          updated_ms    INTEGER NOT NULL
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS import_results (
          seq         INTEGER PRIMARY KEY AUTOINCREMENT,
          created_ms  INTEGER NOT NULL,
          title       TEXT NOT NULL,
          detail      TEXT NOT NULL,
          outcome     TEXT NOT NULL,
          error_code  TEXT
        )
        """.trimIndent(),
    )

    /** Kolom wajib per tabel pada versi ini, untuk migrasi penambah kolom. */
    val COLUMNS: Map<String, List<Pair<String, String>>> = mapOf(
        "watchlist" to listOf(
            "title_key" to "TEXT", "title_name" to "TEXT", "kind" to "TEXT",
            "year" to "INTEGER", "poster_url" to "TEXT", "provider_id" to "TEXT",
            "title_url" to "TEXT", "added_seq" to "INTEGER",
        ),
        "history" to listOf(
            "title_key" to "TEXT", "episode_number" to "INTEGER", "episode_index" to "INTEGER",
            "title_name" to "TEXT", "kind" to "TEXT", "year" to "INTEGER",
            "poster_url" to "TEXT", "episode_count" to "INTEGER", "provider_id" to "TEXT",
            "provider_name" to "TEXT", "title_url" to "TEXT", "episode_data" to "TEXT",
            "position_ms" to "INTEGER", "duration_ms" to "INTEGER", "finished" to "INTEGER",
            "seq" to "INTEGER", "deleted_at" to "INTEGER",
        ),
        "taste_prefs" to listOf(
            "scope" to "TEXT", "scope_key" to "TEXT", "subtitle_lang" to "TEXT",
            "quality" to "INTEGER", "provider_id" to "TEXT", "updated_seq" to "INTEGER",
        ),
        "library_meta" to listOf("key" to "TEXT", "value" to "TEXT"),
        "local_profile" to listOf(
            "id" to "INTEGER", "display_name" to "TEXT", "created_at" to "INTEGER",
        ),
        "room_contacts" to listOf(
            "contact_id" to "TEXT", "name" to "TEXT", "friend_code" to "TEXT",
            "code_key" to "TEXT", "added_seq" to "INTEGER",
        ),
        "repositories" to listOf(
            "repo_id" to "TEXT", "name" to "TEXT", "url" to "TEXT", "kind" to "TEXT",
            "added_seq" to "INTEGER", "last_check_ms" to "INTEGER", "last_result" to "TEXT",
        ),
        "provider_artifacts" to listOf(
            "content_sha" to "TEXT", "file_sha" to "TEXT", "provider_id" to "TEXT",
            "name" to "TEXT", "version" to "INTEGER", "repo_id" to "TEXT",
            "source" to "TEXT", "enabled" to "INTEGER", "access" to "TEXT",
            "authorization" to "TEXT", "rights" to "TEXT", "proof_stage" to "TEXT",
            "file_name" to "TEXT", "updated_ms" to "INTEGER",
        ),
        "import_results" to listOf(
            "seq" to "INTEGER", "created_ms" to "INTEGER", "title" to "TEXT",
            "detail" to "TEXT", "outcome" to "TEXT", "error_code" to "TEXT",
        ),
    )

    /**
     * Buat tabel yang belum ada dan tambahkan kolom versi ini yang
     * belum ada, satu per satu. Idempoten: aman dipanggil berulang
     * pada basis data yang sudah sehat (tidak mengubah apa pun).
     */
    fun ensureColumns(db: SQLiteDatabase) {
        CREATE_STATEMENTS.forEach(db::execSQL)
        for ((table, columns) in COLUMNS) {
            val existing = db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
            }
            for ((column, type) in columns) {
                if (column !in existing) {
                    db.execSQL("ALTER TABLE $table ADD COLUMN $column $type")
                }
            }
        }
    }
}

class LibraryOpenHelper(context: Context) :
    SQLiteOpenHelper(
        context,
        LibraryDatabase.DB_NAME,
        null,
        LibrarySchema.VERSION,
        // Penangan galat bawaan Android MENGHAPUS berkas yang rusak
        // lalu membuat basis data kosong dalam diam — itu membypass
        // seluruh jalur pemulihan (cadangan tidak pernah dicoba dan
        // pengguna tidak pernah diberi tahu). Di sini kerusakan
        // dilempar sebagai pengecualian supaya LibraryDatabase yang
        // memutuskan: pulihkan dari cadangan atau mulai dari kosong,
        // selalu dengan pemberitahuan ke pengguna.
        DatabaseErrorHandler {
            throw SQLiteDatabaseCorruptException("Berkas basis data koleksi rusak")
        },
    ) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        LibrarySchema.CREATE_STATEMENTS.forEach(db::execSQL)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Migrasi idempoten: kegagalan di tengah transaksi migrasi
        // membatalkan seluruhnya dan berkas lama tetap utuh untuk
        // dibuka ulang. Logika yang sama juga dijalankan setiap buka
        // lewat SqliteLibraryStore, jadi tidak bergantung pada
        // pemanggilan ini saja.
        LibrarySchema.ensureColumns(db)
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Versi dari masa depan tidak ditebak: lempar supaya jalur
        // pemulihan basis data yang memutuskan (cadangan atau mulai baru).
        throw IllegalStateException("Versi basis data $oldVersion lebih baru dari yang dikenal ($newVersion)")
    }
}
