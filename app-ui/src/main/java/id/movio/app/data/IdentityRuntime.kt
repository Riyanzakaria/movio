package id.movio.app.data

import android.content.Context
import java.util.Random
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * Pemilik tunggal [IdentityRepository] untuk proses aplikasi, dengan
 * sinyal versi yang naik setiap penulisan — permukaan yang membaca
 * identitas (Profil, Teman Room, statistik) memuat ulang bacaannya
 * dari sinyal ini.
 */
object IdentityRuntime {

    private val random = Random()

    @Volatile
    private var repositoryInstance: IdentityRepository? = null

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    fun repository(context: Context): IdentityRepository {
        repositoryInstance?.let { return it }
        synchronized(this) {
            repositoryInstance?.let { return it }
            val created = IdentityRepository(
                store = LibraryDatabase.identityStore(context),
                clock = System::currentTimeMillis,
                randomBelow = { bound -> random.nextInt(bound) },
                idGenerator = { UUID.randomUUID().toString() },
                onChanged = { _version.value += 1 },
            )
            repositoryInstance = created
            return created
        }
    }

    suspend fun <T> read(context: Context, block: (IdentityRepository) -> T): T =
        withContext(Dispatchers.IO) { block(repository(context)) }
}
