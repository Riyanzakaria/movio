package com.lagradost.cloudstream3.network

import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Padanan network.CloudflareKiller di library resmi, TERBATAS secara jujur:
 * companion :ext tidak memiliki WebView sehingga tantangan Cloudflare TIDAK bisa
 * dipecahkan di sini (dan memecahkannya pun berada di luar otorisasi companion).
 * Kelas ini menyediakan permukaan API yang dirujuk plugin — penyimpanan cookie
 * per host dan pengurai cookie — serta meneruskan permintaan apa adanya;
 * NetworkGate companion tetap menjadi penegak allowlist yang sebenarnya.
 */
class CloudflareKiller : Interceptor {

    val savedCookies: MutableMap<String, Map<String, String>> = mutableMapOf()

    fun getCookieHeaders(url: String): Headers {
        val host = runCatching { java.net.URI(url).host }.getOrNull() ?: return Headers.Builder().build()
        val cookies = savedCookies[host] ?: return Headers.Builder().build()
        val b = Headers.Builder()
        if (cookies.isNotEmpty()) b.add("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
        return b.build()
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val resp = chain.proceed(chain.request())
        val host = resp.request.url.host
        resp.headers("Set-Cookie").forEach { sc ->
            val parsed = parseCookieMap(sc.substringBefore(';'))
            if (parsed.isNotEmpty()) {
                synchronized(savedCookies) {
                    savedCookies[host] = (savedCookies[host] ?: emptyMap()) + parsed
                }
            }
        }
        return resp
    }

    companion object {
        const val TAG = "CloudflareKiller"

        fun parseCookieMap(cookie: String): Map<String, String> =
            cookie.split(';').mapNotNull { part ->
                val kv = part.trim().split('=', limit = 2)
                if (kv.size == 2 && kv[0].isNotEmpty()) kv[0] to kv[1] else null
            }.toMap()
    }
}
