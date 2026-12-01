package id.movio.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Pemilik tunggal [LibraryRepository] untuk proses aplikasi, dengan
 * sinyal versi yang naik setiap penulisan — permukaan yang membaca
 * perpustakaan (Beranda, Koleksi, Detail) memuat ulang bacaannya yang
 * murah dari sinyal ini, bukan dari tebak-tebakan siklus hidup layar.
 */
object LibraryRuntime {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var repositoryInstance: LibraryRepository? = null

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    fun repository(context: Context): LibraryRepository {
        repositoryInstance?.let { return it }
        synchronized(this) {
            repositoryInstance?.let { return it }
            val created = LibraryRepository(
                store = LibraryDatabase.store(context),
                onChanged = { _version.value += 1 },
            )
            repositoryInstance = created
            return created
        }
    }

    /** Pemanasan mulai dingin: buka basis data + bersihkan hapus kedaluwarsa, di luar utas utama. */
    fun warmUp(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                repository(appContext).purgeExpiredDeletes()
            }
        }
    }

    suspend fun <T> read(context: Context, block: (LibraryRepository) -> T): T =
        withContext(Dispatchers.IO) { block(repository(context)) }

    fun pendingNotice(context: Context): String? = LibraryDatabase.pendingNotice(context)

    fun clearNotice(context: Context) = LibraryDatabase.clearNotice(context)
}
