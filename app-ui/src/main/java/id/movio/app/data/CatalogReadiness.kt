package id.movio.app.data

import android.content.Context
import android.os.SystemClock
import id.movio.app.runtime.RuntimeRecovery
import id.movio.companionclient.CompanionNotConnectedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Gerbang kesiapan untuk muatan katalog.
 *
 * Dibuat untuk apa: membedakan “runtime belum siap” dari “katalog gagal”.
 * Saat aplikasi baru dibuka, runtime memang butuh waktu untuk naik; keadaan
 * sesaat itu adalah bagian dari muatan, bukan kegagalan yang layak tampil.
 * Logikanya bagaimana: muatan menunggu status siap, mencoba lagi sesudah
 * pemulihan bila panggilan atau hasilnya masih menunjukkan runtime belum
 * siap, dan hanya menyerah ketika batas total muatan itu sendiri habis.
 * Hasilnya apa: layar tetap berada di keadaan memuat selama jendela start
 * yang wajar, lalu langsung berisi; layar gagal hanya muncul untuk
 * kegagalan yang bertahan melewati batas yang jujur.
 */
object CatalogReadiness {

    suspend fun <T> load(
        context: Context,
        deadlineMs: Long,
        resultNotReady: (T) -> Boolean = { false },
        block: suspend () -> T,
    ): T {
        val deadline = SystemClock.elapsedRealtime() + deadlineMs
        var lastError: Exception? = null
        while (true) {
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining <= 0L) {
                throw lastError ?: CompanionNotConnectedException("Runtime belum terhubung.")
            }
            if (!RuntimeRecovery.awaitReady(context, remaining)) {
                throw lastError ?: CompanionNotConnectedException("Runtime belum terhubung.")
            }
            try {
                val result = block()
                if (!resultNotReady(result)) return result
                lastError = CompanionNotConnectedException("Runtime belum terhubung.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isRuntimeNotReady(e)) throw e
                lastError = e
            }
            RuntimeRecovery.requestRecovery(context)
            val waitMs = minOf(750L, deadline - SystemClock.elapsedRealtime())
            if (waitMs <= 0L) {
                throw lastError ?: CompanionNotConnectedException("Runtime belum terhubung.")
            }
            delay(waitMs)
        }
    }

    fun isRuntimeNotReady(e: Exception): Boolean =
        e is CompanionNotConnectedException ||
            (e is CompanionCallException &&
                (e.code == "EXT_UNAVAILABLE" || e.code == "EXT_TIMEOUT"))

    fun homeResultNotReady(
        outcome: HomeOutcome,
        seedAvailable: Boolean,
        restoreSettled: Boolean = true,
    ): Boolean {
        // Kosong sebelum pemulihan registry selesai dinilai belum
        // berarti kosong: menerbitkannya membuat layar "belum ada
        // sumber" berkedip sebelum isi datang. Tunggu sampai selesai;
        // batas total muatan yang memutuskan bila pemulihan tak kunjung
        // tuntas, bukan tebakan kosong di tengah jalan.
        if (outcome.noProviders && !restoreSettled) return true
        if (!seedAvailable) return false
        if (outcome.noProviders) return true
        return outcome.rails.isEmpty() &&
            outcome.failures.isNotEmpty() &&
            outcome.failures.all { it.reason == RUNTIME_NOT_CONNECTED_MESSAGE }
    }

    fun searchResultNotReady(outcome: SearchOutcome, seedAvailable: Boolean): Boolean {
        if (!seedAvailable) return false
        if (outcome.noProviders) return true
        return outcome.groups.isEmpty() &&
            outcome.failures.isNotEmpty() &&
            outcome.failures.all { it.reason == RUNTIME_NOT_CONNECTED_MESSAGE }
    }

    private const val RUNTIME_NOT_CONNECTED_MESSAGE =
        "Runtime belum terhubung. Tunggu sebentar, lalu coba lagi."
}
