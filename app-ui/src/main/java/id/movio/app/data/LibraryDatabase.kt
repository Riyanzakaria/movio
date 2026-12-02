package id.movio.app.data

import android.content.Context
import id.movio.domain.IncidentKind
import java.io.File

/**
 * Pembukaan basis data perpustakaan dengan jalur pemulihan penuh.
 * Aturannya, sesuai urutan:
 * 1. Sebelum migrasi apa pun, berkas lama disalin ke cadangan.
 * 2. Basis data yang gagal pemeriksaan utuh dicoba diganti cadangan
 *    terakhir yang sehat; pemberitahuan ke pengguna dicatat.
 * 3. Cadangan pun tidak sehat: basis data baru yang kosong dibuat dan
 *    pemberitahuannya dicatat. Aplikasi tidak pernah berhenti di
 *    layar galat karena basis data lokal.
 * 4. Sesudah terbuka sehat, cadangan disegarkan sekali per proses.
 */
object LibraryDatabase {

    const val DB_NAME = "movio-library.db"

    private const val PREFS = "movio-library"
    private const val KEY_NOTICE = "recovery_notice"

    /** Cadangan memulihkan sebagian data. */
    const val NOTICE_RESTORED_FROM_BACKUP = "backup"

    /** Cadangan tidak bisa dipakai; perpustakaan dimulai kosong. */
    const val NOTICE_STARTED_FRESH = "fresh"

    @Volatile
    private var cachedStore: SqliteLibraryStore? = null

    @Volatile
    private var cachedIdentityStore: SqliteIdentityStore? = null

    @Volatile
    private var cachedRegistryStore: RegistryStore? = null

    fun store(context: Context): SqliteLibraryStore {
        cachedStore?.let { return it }
        synchronized(this) {
            cachedStore?.let { return it }
            val opened = openWithRecovery(context.applicationContext)
            cachedStore = opened
            return opened
        }
    }

    /** Penyimpanan identitas lokal di atas basis data yang sama dengan perpustakaan. */
    fun identityStore(context: Context): SqliteIdentityStore {
        cachedIdentityStore?.let { return it }
        synchronized(this) {
            cachedIdentityStore?.let { return it }
            val created = SqliteIdentityStore(store(context).database)
            cachedIdentityStore = created
            return created
        }
    }

    /** Penyimpanan registry provider & repository di atas basis data yang sama. */
    fun registryStore(context: Context): RegistryStore {
        cachedRegistryStore?.let { return it }
        synchronized(this) {
            cachedRegistryStore?.let { return it }
            val created = RegistryStore(store(context).database)
            cachedRegistryStore = created
            return created
        }
    }

    /** Pemberitahuan pemulihan yang belum disampaikan ke pengguna, bila ada. */
    fun pendingNotice(context: Context): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_NOTICE, null)

    fun clearNotice(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_NOTICE).apply()
    }

    private fun setNotice(context: Context, notice: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_NOTICE, notice).apply()
    }

    private fun openWithRecovery(context: Context): SqliteLibraryStore {
        val dbFile = context.getDatabasePath(DB_NAME)
        dbFile.parentFile?.mkdirs()
        val bakFile = File(dbFile.path + ".bak")

        // Langkah 1: salinan pra-migrasi. Versi dibaca dari berkas yang
        // ada; berkas yang tidak terbaca sama sekali dibiarkan ke jalur
        // pemulihan di bawah (menyalin berkas rusak tidak menolong).
        val existingVersion = if (dbFile.exists()) readVersion(dbFile) else null
        if (existingVersion != null && existingVersion < LibrarySchema.VERSION) {
            runCatching { copyFile(dbFile, bakFile) }
        }

        // Langkah 1b: berkas yang tajuknya bukan lagi basis data
        // SQLite tidak boleh diserahkan ke SQLiteOpenHelper sama
        // sekali — di versi Android baru kerangka itu menghapus
        // berkas rusak dan membuat basis data kosong dalam diam,
        // sehingga jalur pemulihan tidak pernah terpanggil dan
        // cadangan yang sehat ikut tertimpa. Periksa tajuknya di
        // sini, dengan bacaan berkas biasa, sebelum SQLite terlibat.
        if (dbFile.exists() && !hasSqliteHeader(dbFile)) {
            deleteDatabaseFiles(dbFile)
            if (bakFile.exists() && hasSqliteHeader(bakFile)) {
                val restored = runCatching {
                    copyFile(bakFile, dbFile)
                    openChecked(context)
                }.getOrNull()
                if (restored != null) {
                    setNotice(context, NOTICE_RESTORED_FROM_BACKUP)
                    recordRecovery(context, restored = true, trigger = "Tajuk berkas basis data tidak lagi dikenali sebagai SQLite.")
                    refreshBackup(restored, dbFile, bakFile)
                    return restored
                }
                deleteDatabaseFiles(dbFile)
            }
            val fresh = openChecked(context)
            setNotice(context, NOTICE_STARTED_FRESH)
            recordRecovery(context, restored = false, trigger = "Tajuk berkas basis data tidak lagi dikenali sebagai SQLite dan cadangan tidak bisa dipakai.")
            refreshBackup(fresh, dbFile, bakFile)
            return fresh
        }

        try {
            val store = openChecked(context)
            refreshBackup(store, dbFile, bakFile)
            return store
        } catch (firstFailure: Exception) {
            // Langkah 2 & 3: buang berkas yang gagal, coba cadangan,
            // terakhir mulai kosong. Setiap kegagalan dicatat apa adanya.
            deleteDatabaseFiles(dbFile)
            if (bakFile.exists()) {
                val restored = runCatching {
                    copyFile(bakFile, dbFile)
                    openChecked(context)
                }.getOrNull()
                if (restored != null) {
                    setNotice(context, NOTICE_RESTORED_FROM_BACKUP)
                    recordRecovery(context, restored = true, trigger = "Basis data gagal dibuka atau gagal pemeriksaan utuh: ${firstFailure.javaClass.simpleName}.")
                    refreshBackup(restored, dbFile, bakFile)
                    return restored
                }
                deleteDatabaseFiles(dbFile)
            }
            val fresh = openChecked(context)
            setNotice(context, NOTICE_STARTED_FRESH)
            recordRecovery(context, restored = false, trigger = "Basis data gagal dibuka atau gagal pemeriksaan utuh: ${firstFailure.javaClass.simpleName}; cadangan juga tidak bisa dipakai.")
            refreshBackup(fresh, dbFile, bakFile)
            return fresh
        }
    }

    /**
     * Catatan log insiden untuk setiap pemakaian jalur pemulihan.
     * Murni pencatatan di samping pemberitahuan pengguna yang sudah
     * ada — tidak mengubah jalur buka, pulih, atau cadangan sedikit pun.
     */
    private fun recordRecovery(context: Context, restored: Boolean, trigger: String) {
        IncidentLog.record(
            context,
            IncidentKind.DATABASE_RECOVERY,
            if (restored) "Data perpustakaan dipulihkan dari cadangan"
            else "Perpustakaan dimulai dari kosong",
            trigger,
        )
    }

    /** Buka dan buktikan sehat lewat pemeriksaan utuh SQLite. */
    private fun openChecked(context: Context): SqliteLibraryStore {
        val helper = LibraryOpenHelper(context)
        val db = helper.writableDatabase
        val healthy = runCatching {
            db.rawQuery("PRAGMA quick_check", null).use { cursor ->
                cursor.moveToFirst() && cursor.getString(0) == "ok"
            }
        }.getOrDefault(false)
        if (!healthy) {
            runCatching { helper.close() }
            throw IllegalStateException("Pemeriksaan utuh basis data gagal")
        }
        return SqliteLibraryStore(db)
    }

    /** Segarkan cadangan dari keadaan sehat: checkpoint WAL dulu, baru salin berkas utama. */
    private fun refreshBackup(store: SqliteLibraryStore, dbFile: File, bakFile: File) {
        runCatching {
            store.checkpoint()
            if (dbFile.exists()) copyFile(dbFile, bakFile)
        }
    }

    /** Tajuk 16 byte pertama setiap berkas basis data SQLite. */
    private fun hasSqliteHeader(file: File): Boolean = runCatching {
        val magic = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        val head = ByteArray(magic.size)
        file.inputStream().use { input -> input.read(head) }
        head.contentEquals(magic)
    }.getOrDefault(false)

    /**
     * Versi skema dibaca dari byte tajuk berkas (offset 60, 4 byte
     * big-endian) — BUKAN dengan membuka berkas lewat SQLite.
     * Membuka berkas rusak lewat SQLite memicu penanganan korupsi
     * kerangka yang menghapus berkas itu dalam diam, sebelum jalur
     * pemulihan sempat melihatnya.
     */
    private fun readVersion(dbFile: File): Int? = runCatching {
        if (!hasSqliteHeader(dbFile)) return@runCatching null
        val head = ByteArray(64)
        val read = dbFile.inputStream().use { input -> input.read(head) }
        if (read < 64) return@runCatching null
        ((head[60].toInt() and 0xFF) shl 24) or
            ((head[61].toInt() and 0xFF) shl 16) or
            ((head[62].toInt() and 0xFF) shl 8) or
            (head[63].toInt() and 0xFF)
    }.getOrNull()

    private fun deleteDatabaseFiles(dbFile: File) {
        for (suffix in listOf("", "-wal", "-shm", "-journal")) {
            runCatching { File(dbFile.path + suffix).delete() }
        }
    }

    private fun copyFile(from: File, to: File) {
        from.inputStream().use { input ->
            to.outputStream().use { output -> input.copyTo(output) }
        }
    }
}
