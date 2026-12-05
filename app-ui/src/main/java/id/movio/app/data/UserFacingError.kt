package id.movio.app.data

import android.util.Log
import id.movio.companionclient.CompanionNotConnectedException

/**
 * Pesan galat yang boleh tampil ke pengguna. Hanya kalimat manusia yang
 * lolos ke UI; nama kelas pengecualian, alamat lokal, dan rincian teknis
 * lain cukup tercatat di log.
 */
object UserFacingError {
    private const val TAG = "MovioError"

    fun message(e: Exception, fallback: String): String {
        Log.w(TAG, "galat untuk pengguna: ${e.javaClass.simpleName}: ${e.message}")
        return when (e) {
            is CompanionNotConnectedException ->
                "Runtime belum terhubung. Tunggu sebentar, lalu coba lagi."
            is CompanionCallException -> when {
                // Kode kesiapan runtime: proses pendamping belum terikat.
                e.code == "EXT_UNAVAILABLE" || e.code == "EXT_TIMEOUT" ->
                    "Runtime belum terhubung. Tunggu sebentar, lalu coba lagi."
                else -> e.message?.takeIf { it.isNotBlank() && !looksTechnical(it) } ?: fallback
            }
            else -> fallback
        }
    }

    private fun looksTechnical(text: String): Boolean =
        text.contains("127.0.0.1") || text.contains(":17890") ||
            text.contains("Exception") || text.contains("HTTP_") ||
            text.contains(":ext") || text.contains(":py") || text.contains(":js") ||
            text.contains("logcat", ignoreCase = true)
}
