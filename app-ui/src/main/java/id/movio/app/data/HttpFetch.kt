package id.movio.app.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Kegagalan ambil HTTP yang sudah diklasifikasikan untuk diterjemahkan ke kalimat manusia. */
class FetchException(val kind: Kind, message: String) : Exception(message) {
    enum class Kind { NETWORK, HTTP, TOO_LARGE, BAD_FORMAT }
}

/**
 * Pengambil HTTP sederhana untuk kebutuhan sudut Provider (repository,
 * daftar awal, artefak). Sengaja terpisah dari klien runtime: ini lalu
 * lintas internet biasa dari proses utama, bukan panggilan loopback.
 * Semua fungsi memblokir — panggil dari dispatcher IO.
 */
object HttpFetch {
    private const val USER_AGENT = "Movio/0.1 (Android)"

    fun getBytes(url: String, maxBytes: Int = 8 * 1024 * 1024, timeoutMs: Int = 20_000): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", USER_AGENT)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw FetchException(FetchException.Kind.HTTP, "HTTP $code dari $url")
            }
            val declared = conn.contentLength
            if (declared > maxBytes) {
                throw FetchException(FetchException.Kind.TOO_LARGE, "Ukuran jawaban melebihi batas")
            }
            return conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(32 * 1024)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) {
                        throw FetchException(FetchException.Kind.TOO_LARGE, "Ukuran jawaban melebihi batas")
                    }
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
        } catch (e: FetchException) {
            throw e
        } catch (e: IOException) {
            throw FetchException(FetchException.Kind.NETWORK, "Tidak terjangkau: ${e.message}")
        } finally {
            conn.disconnect()
        }
    }

    fun getText(url: String, maxBytes: Int = 8 * 1024 * 1024, timeoutMs: Int = 20_000): String =
        String(getBytes(url, maxBytes, timeoutMs), Charsets.UTF_8)
}
