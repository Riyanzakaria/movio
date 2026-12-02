package id.movio.app.data

import android.content.Context
import id.movio.app.runtime.RuntimePrefs

/**
 * Jembatan penjaga kesehatan runtime ke registry permanen: dipasang oleh
 * MainActivity sebagai pemulih registry di RuntimeRecovery. Setiap kali
 * runtime menyala (lagi), registry yang tercatat permanen tetapi hilang
 * dari runtime dipulihkan dari artefak tersimpan — tanpa impor ulang
 * manual dan tanpa menyentuh keadaan nonaktif pengguna.
 */
object RegistryRestorer {

    /** True bila ingatan permanen punya provider aktif yang tercatat. */
    fun hasEnabledArtifacts(context: Context): Boolean = runCatching {
        val any = LibraryDatabase.registryStore(context).artifacts().any { it.enabled }
        if (any) id.movio.app.runtime.RuntimeRecovery.registryFillerPresent = true
        id.movio.app.runtime.RuntimeRecovery.registryRestoreSettled = true
        any
    }.getOrDefault(false)

    /** Jalankan pemulihan bila perlu. True bila pemulihan dijalankan. */
    suspend fun restoreIfNeeded(context: Context): Boolean {
        val app = context.applicationContext
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val token = app.getSharedPreferences(RuntimePrefs.FILE, Context.MODE_PRIVATE)
                .getString(RuntimePrefs.KEY_TOKEN, null)
                ?: return@withContext false
            val store = LibraryDatabase.registryStore(app)
            if (store.artifacts().any { it.enabled }) {
                id.movio.app.runtime.RuntimeRecovery.registryFillerPresent = true
            }
            // Ingatan permanen sudah dibaca proses ini: mulai sekarang
            // katalog kosong berarti memang kosong, bukan belum pulih.
            id.movio.app.runtime.RuntimeRecovery.registryRestoreSettled = true
            val repo = RegistryRepository(store, HttpCompanionClient(token))
            runCatching { repo.restoreIfNeeded() }.getOrDefault(false)
        }
    }
}
