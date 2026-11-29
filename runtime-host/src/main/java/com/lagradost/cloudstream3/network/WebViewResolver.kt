package com.lagradost.cloudstream3.network

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Padanan network.WebViewResolver di library resmi, TERBATAS secara jujur:
 * proses :ext tidak memiliki WebView, jadi resolver ini TIDAK memuat halaman di
 * WebView dan tidak dapat mengintersepsi URL dari WebView. Ia meneruskan
 * permintaan apa adanya agar plugin yang memasangnya sebagai interceptor tetap
 * dapat berjalan; pengambilan halaman tetap lewat jalur OkHttp + NetworkGate.
 */
class WebViewResolver(
    val interceptUrl: Regex = Regex(".*"),
    val additionalUrls: List<String> = emptyList(),
    val userAgent: String? = null,
    val useOkhttp: Boolean = false,
    val referer: String? = null,
    val onIntercept: ((String) -> Unit)? = null,
    val timeout: Long = 15_000L
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response = chain.proceed(chain.request())

    companion object {
        var webViewUserAgent: String? = null
    }
}
