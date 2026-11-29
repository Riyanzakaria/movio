package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.app

/**
 * Compatibility layer: meniru utils.UnshortenUrl (ShortLink) upstream untuk kasus umum —
 * unshorten mengikuti rantai redirect lewat lapisan jaringan host (NetworkGate tetap berlaku).
 * Varian khusus layanan (adfly/linkup/dll.) mendelegasikan ke jalur generik ini;
 * tidak ada pengakalan autentikasi/paywall: halaman perantara yang menuntut interaksi
 * akan berhenti di URL terakhir yang terjangkau dan dikembalikan apa adanya.
 */
object ShortLink {
    data class ShortUrl(val url: String, val isShortened: Boolean)

    private val SHORT_HOSTS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "rb.gy", "s.id", "shorturl.at",
        "is.gd", "cutt.ly", "rebrand.ly", "bl.ink", "short.io", "tiny.cc"
    )

    fun isShortLink(url: String): Boolean {
        val host = runCatching { java.net.URI(url).host?.lowercase() }.getOrNull() ?: return false
        return SHORT_HOSTS.any { host == it || host.endsWith(".$it") }
    }

    suspend fun unshorten(url: String, type: String? = null): String {
        // Requests host mengikuti redirect; URL akhir respons = hasil unshorten generik.
        val resp = app.get(url)
        return resp.url.ifBlank { url }
    }

    suspend fun unshortenAdfly(url: String): String = unshorten(url)
    suspend fun unshortenLinkup(url: String): String = unshorten(url)
    fun unshortenLinksafe(url: String): String = url.substringAfter("url=", url)
    suspend fun unshortenNuovoIndirizzo(url: String): String = unshorten(url)
    suspend fun unshortenNuovoLink(url: String): String = unshorten(url)
    suspend fun unshortenUprot(url: String): String = unshorten(url)
    fun unshortenDavisonbarker(url: String): String = url
    suspend fun unshortenIsecure(url: String): String = unshorten(url)
}
