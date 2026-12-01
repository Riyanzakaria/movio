package com.lagradost.nicehttp

import com.lagradost.cloudstream3.CallContext
import com.lagradost.cloudstream3.NetworkGate
import com.lagradost.cloudstream3.utils.AppUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.reflect.KClass

/** Parser respons yang dapat dipasang plugin/host (padanan nicehttp.ResponseParser). */
interface ResponseParser {
    fun <T : Any> parse(text: String, kClass: KClass<T>): T
    fun <T : Any> parseSafe(text: String, kClass: KClass<T>): T?
}

/** Parser bawaan berbasis Jackson host (AppUtils). */
object JacksonResponseParser : ResponseParser {
    override fun <T : Any> parse(text: String, kClass: KClass<T>): T = AppUtils.parseJson(text, kClass)
    override fun <T : Any> parseSafe(text: String, kClass: KClass<T>): T? =
        runCatching { AppUtils.parseJson(text, kClass) }.getOrNull()
}

/** Respons HTTP untuk plugin: teks mentah, dokumen jsoup, atau hasil parse JSON.
 *  Permukaan mengikuti library NiceHttp resmi: headers adalah okhttp3.Headers
 *  (plugin yang dikompilasi terhadap library resmi memanggil
 *  getHeaders()Lokhttp3/Headers; — bentuk Map buatan sendiri mematahkannya
 *  dengan NoSuchMethodError, terbukti pada LayarKaca), dan getDocumentLarge()
 *  tersedia untuk dokumen besar (pada library resmi varian ini mem-parse
 *  tanpa plafon ukuran badan aliran; di sini teks sudah utuh di memori,
 *  jadi parse penuh memang tanpa plafon). */
class NiceResponse(
    val code: Int,
    val text: String,
    val headers: Headers,
    val url: String,
    val parser: ResponseParser? = null
) {
    val isSuccessful: Boolean get() = code in 200..299
    /** Cookie dari header Set-Cookie respons ini (plugin nyata
     * memanggil getCookies() — padanan properti cookies di NiceResponse resmi). */
    val cookies: Map<String, String>
        get() {
            val out = mutableMapOf<String, String>()
            headers.toMultimap().entries.filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                .flatMap { it.value }
                .forEach { sc ->
                    val pair = sc.substringBefore(';').trim()
                    val eq = pair.indexOf('=')
                    if (eq > 0) out[pair.substring(0, eq).trim()] = pair.substring(eq + 1).trim()
                }
            return out
        }
    val document: Document by lazy { Jsoup.parse(text, url) }
    fun getDocumentLarge(): Document = Jsoup.parse(text, url)
    fun header(name: String): String? = headers[name]

    inline fun <reified T : Any> parsed(): T =
        parser?.parse(text, T::class) ?: AppUtils.parseJson(text)
}

/**
 * Klien HTTP plugin (padanan NiceHttp `Requests`, tanda tangan mengikuti library resmi
 * agar $default bridge yang dikompilasi plugin dapat terhubung). Semua permintaan —
 * termasuk setiap lompatan redirect — melewati NetworkGate (allowlist per plugin dari
 * companion) dan pengalih fixture companion bila aktif. Cookie diisolasi per provider
 * (SessionScope) + host. Parameter cacheTime diterima demi kompatibilitas tanda tangan;
 * runtime ini tidak memiliki lapisan cache sehingga nilainya tidak dipakai.
 * verify=false memasang SSL permisif (semantik yang sama dengan library resmi).
 */
open class Requests(
    var baseClient: OkHttpClient = OkHttpClient(),
    var baseHeaders: Map<String, String> = mapOf(),
    var baseReferer: String? = null,
    var baseParams: Map<String, String> = mapOf(),
    var baseCookies: Map<String, String> = mapOf(),
    var baseTimeout: Int = 0,
    var baseTimeUnit: TimeUnit = TimeUnit.SECONDS,
    var baseCacheTime: Long = 0,
    var baseResponseParser: ResponseParser? = null
) {
    /** Cookie jar per instance Requests, dikunci per (scope provider, host).
     *  Peta bersama wajib aman-utas: satu instance Requests (mis. `app` global)
     *  dipakai banyak coroutine plugin yang berjalan paralel saat loadLinks. */
    private val cookieStore = java.util.concurrent.ConcurrentHashMap<String, MutableMap<String, String>>()

    private fun scopeKey(host: String): String =
        (com.lagradost.cloudstream3.SessionScope.current ?: "global") + "|" + host

    private fun client(timeout: Int, timeUnit: TimeUnit, interceptor: Interceptor?, followRedirects: Boolean, verify: Boolean): OkHttpClient {
        val effective = when {
            timeout > 0 -> timeout.toLong()
            baseTimeout > 0 -> baseTimeUnit.convert(baseTimeout.toLong(), baseTimeUnit)
            else -> 20L
        }
        val unit = if (timeout > 0) timeUnit else if (baseTimeout > 0) baseTimeUnit else TimeUnit.SECONDS
        val b = baseClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(effective, unit)
            .followRedirects(followRedirects)
            .addInterceptor { chain ->
                val orig = chain.request()
                val eff = NetworkGate.rewrite(orig.url.toString())
                    ?.let { u -> orig.newBuilder().url(u).build() } ?: orig
                NetworkGate.requireAllowed(eff.url.toString())
                chain.proceed(eff)
            }
        if (interceptor != null) b.addInterceptor(interceptor)
        if (!verify) {
            val tm = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(tm), SecureRandom()) }
            b.sslSocketFactory(ssl.socketFactory, tm).hostnameVerifier { _, _ -> true }
        }
        return b.build()
    }

    private fun buildRequest(
        url: String, method: String, headers: Map<String, String>, referer: String?,
        params: Map<String, String>, cookies: Map<String, String>, body: RequestBody?
    ): Request {
        val httpUrl = url.toHttpUrl().newBuilder().apply {
            (baseParams + params).forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        val stored = cookieStore[scopeKey(httpUrl.host)]
        val mergedCookies = (if (stored != null) HashMap(stored) else emptyMap()) + baseCookies + cookies
        return Request.Builder().url(httpUrl).apply {
            (baseHeaders + headers).forEach { (k, v) -> header(k, v) }
            val ref = referer ?: baseReferer
            if (ref != null) header("Referer", ref)
            if (mergedCookies.isNotEmpty()) header("Cookie", mergedCookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
            when (method) {
                "POST" -> post(body ?: "".toRequestBody(null))
                "HEAD" -> head()
                else -> get()
            }
        }.build()
    }

    private suspend fun execute(
        req: Request, timeout: Int, timeUnit: TimeUnit, interceptor: Interceptor?,
        followRedirects: Boolean, verify: Boolean, responseParser: ResponseParser?
    ): NiceResponse {
        // Konteks panggilan (sesi provider + pengalih fixture) thread-local:
        // jepret di thread pemanggil, pulihkan di thread IO — tanpa ini hop
        // Dispatchers.IO memutus sesi dan gerbang jaringan fail-closed.
        val snap = CallContext.snapshot()
        return withContext(Dispatchers.IO) {
            CallContext.restore(snap)
            try {
                val effReq = NetworkGate.rewrite(req.url.toString())
                    ?.let { u -> req.newBuilder().url(u).build() } ?: req
                NetworkGate.requireAllowed(effReq.url.toString())
                client(timeout, timeUnit, interceptor, followRedirects, verify).newCall(effReq).execute().use { resp ->
                    val key = scopeKey(resp.request.url.host)
                    resp.headers("Set-Cookie").forEach { sc ->
                        val pair = sc.substringBefore(';').split('=', limit = 2)
                        if (pair.size == 2) {
                            synchronized(cookieStore) {
                                cookieStore.getOrPut(key) { java.util.concurrent.ConcurrentHashMap() }[pair[0].trim()] = pair[1].trim()
                            }
                        }
                    }
                    NiceResponse(resp.code, resp.body?.string() ?: "", resp.headers, resp.request.url.toString(), responseParser ?: baseResponseParser)
                }
            } finally {
                CallContext.clear()
            }
        }
    }

    suspend fun get(
        url: String, headers: Map<String, String> = mapOf(), referer: String? = null,
        params: Map<String, String> = mapOf(), cookies: Map<String, String> = mapOf(),
        verify: Boolean = true, timeout: Int = 0, timeUnit: TimeUnit = TimeUnit.SECONDS,
        cacheTime: Long = 0, interceptor: Interceptor? = null, followRedirects: Boolean = true,
        responseParser: ResponseParser? = null
    ): NiceResponse = execute(buildRequest(url, "GET", headers, referer, params, cookies, null), timeout, timeUnit, interceptor, followRedirects, verify, responseParser)

    suspend fun head(
        url: String, headers: Map<String, String> = mapOf(), referer: String? = null,
        params: Map<String, String> = mapOf(), cookies: Map<String, String> = mapOf(),
        verify: Boolean = true, timeout: Int = 0, timeUnit: TimeUnit = TimeUnit.SECONDS,
        cacheTime: Long = 0, interceptor: Interceptor? = null, followRedirects: Boolean = true,
        responseParser: ResponseParser? = null
    ): NiceResponse = execute(buildRequest(url, "HEAD", headers, referer, params, cookies, null), timeout, timeUnit, interceptor, followRedirects, verify, responseParser)

    suspend fun post(
        url: String, headers: Map<String, String> = mapOf(), referer: String? = null,
        params: Map<String, String> = mapOf(), cookies: Map<String, String> = mapOf(),
        data: Map<String, String> = mapOf(), files: List<MultipartBody.Part>? = null,
        json: Any? = null, requestBody: RequestBody? = null,
        verify: Boolean = true, timeout: Int = 0, timeUnit: TimeUnit = TimeUnit.SECONDS,
        cacheTime: Long = 0, interceptor: Interceptor? = null, followRedirects: Boolean = true,
        responseParser: ResponseParser? = null
    ): NiceResponse {
        val body: RequestBody = when {
            requestBody != null -> requestBody
            files != null -> MultipartBody.Builder().setType(MultipartBody.FORM).apply {
                data.forEach { (k, v) -> addFormDataPart(k, v) }
                files.forEach { addPart(it) }
            }.build()
            json != null -> (if (json is String) json else com.lagradost.cloudstream3.mapper.writeValueAsString(json))
                .toRequestBody("application/json".toMediaType())
            else -> FormBody.Builder().apply { data.forEach { (k, v) -> add(k, v) } }.build()
        }
        return execute(buildRequest(url, "POST", headers, referer, params, cookies, body), timeout, timeUnit, interceptor, followRedirects, verify, responseParser)
    }
}

/** Sesi HTTP dengan klien dasar sendiri (padanan nicehttp.Session). */
class Session(baseClient: OkHttpClient = OkHttpClient()) : Requests(baseClient = baseClient)
