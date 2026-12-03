package id.streamingmodular.companion.webview

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.getQualityFromName
import id.streamingmodular.companion.HostNetwork
import java.io.ByteArrayInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Fallback terakhir loadExtractor: memuat halaman embed di WebView tanpa
 *  kepala dan menangkap alamat aliran yang diminta skrip halaman itu sendiri.
 *
 *  Dibuat untuk apa: keluarga embed yang halamannya hanya menyerahkan alamat
 *  aliran lewat JavaScript (shell pemutar JS murni) tidak terjangkau extractor
 *  berbasis pola teks. Logikanya bagaimana: WebView menjalankan halaman
 *  seperti peramban pengguna; setiap permintaannya digerbang potret allowlist
 *  sesi plugin, yang cocok pola aliran ditangkap sebagai ExtractorLink
 *  ber-referer halaman embed, dan halaman tantangan membatalkan sesi tanpa
 *  dilewati. Hasil yang dilayaninya: plugin yang tadinya berhenti di nol
 *  tautan mendapat tautan yang bisa diverifikasi dan diputar.
 *
 *  Jalur gagalnya jujur dan tidak mengubah perilaku lama: tanpa tangkapan,
 *  tantangan, atau WebView yang tidak bisa dibuat, hasilnya false dan plugin
 *  berperilaku persis seperti sebelum fallback ini ada. */
object JsWebViewExtractor {
    private const val TAG = "MovioJsExt"
    private const val SESSION_TIMEOUT_MS = 30_000L
    private const val POLL_MS = 200L
    private const val HTML_CHECK_MS = 500L

    // Penilaian bersih hanya sah dari cuplikan substantif: dokumen awal yang
    // masih kosong (outerHTML beberapa puluh karakter) belum membuktikan
    // apa pun tentang halaman yang sebenarnya akan dimuat.
    private const val MIN_CLEARING_SNIPPET_CHARS = 64

    // Satu sesi WebView pada satu waktu untuk seluruh proses: WebView berat
    // dan halaman embed tidak bisa dipercaya perilakunya bila ditumpuk.
    private val sessionMutex = Mutex()

    /** Host + potongan awal path untuk log; query tidak pernah dicatat. */
    internal fun logTarget(url: String): String {
        val host = HostNetwork.extractHost(url) ?: return "(tanpa-host)"
        val path = url.substringAfter("://", "").substringAfter('/', "")
            .substringBefore('?').substringBefore('#')
        val short = if (path.length > 40) path.substring(0, 40) + "…" else path
        return if (short.isEmpty()) host else "$host/$short"
    }

    suspend fun tryExtract(
        url: String,
        referer: String?,
        callback: (ExtractorLink) -> Unit,
    ): Boolean {
        if (!WebViewFallbackRuntime.isAvailable()) return false
        // Potret allowlist WAJIB ditangkap di sini, di thread pemanggil yang
        // masih membawa konteks sesi plugin; thread WebView tidak membawanya.
        val snapshot = HostNetwork.snapshotAllowlist()
        val outcome = sessionMutex.withLock {
            withTimeoutOrNull(SESSION_TIMEOUT_MS + 5_000L) { runSession(url, snapshot) }
        }
        // Halaman tantangan membatalkan sesi sepenuhnya: tangkapan yang sempat
        // terkumpul sebelum tantangan terlihat tidak boleh bocor jadi tautan.
        if (outcome?.second == SessionEnd.Challenge) return false
        val links = outcome?.first ?: emptyList()
        if (links.isEmpty()) return false
        val embedHost = HostNetwork.extractHost(url) ?: "embed"
        for ((streamUrl, kind) in links) {
            callback(
                ExtractorLink(
                    source = embedHost,
                    name = embedHost,
                    url = streamUrl,
                    referer = url,
                    quality = getQualityFromName(streamUrl),
                    type = when (kind) {
                        StreamUrlClassifier.Kind.HLS -> ExtractorLinkType.M3U8
                        StreamUrlClassifier.Kind.DASH -> ExtractorLinkType.DASH
                        StreamUrlClassifier.Kind.VIDEO -> ExtractorLinkType.VIDEO
                    },
                )
            )
        }
        return true
    }

    private sealed interface SessionEnd {
        object Captured : SessionEnd
        object Challenge : SessionEnd
        object TimedOut : SessionEnd
        object Failed : SessionEnd
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun runSession(
        embedUrl: String,
        snapshot: Set<String>,
    ): Pair<List<Pair<String, StreamUrlClassifier.Kind>>, SessionEnd> {
        val context = WebViewFallbackRuntime.appContext
            ?: return emptyList<Pair<String, StreamUrlClassifier.Kind>>() to SessionEnd.Failed
        Log.i(TAG, "session start embed=${logTarget(embedUrl)}")
        // Tangkapan ditahan gerbang sampai penilaian tantangan pertama selesai
        // bersih; tantangan yang terlihat kapan pun membuang semuanya.
        val gate = SessionCaptureGate()
        var endReason: SessionEnd = SessionEnd.TimedOut

        val links: List<Pair<String, StreamUrlClassifier.Kind>> = withContext(Dispatchers.Main) {
            val webView = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    !WebViewFallbackRuntime.dataDirectorySuffixApplied
                ) {
                    // Proses utama memakai direktori data WebView bawaan
                    // (trailer); proses :ext wajib akhiran sendiri. Sekali
                    // per proses, sebelum WebView pertama dibuat.
                    WebView.setDataDirectorySuffix("ext")
                    WebViewFallbackRuntime.dataDirectorySuffixApplied = true
                }
                WebView(context)
            } catch (e: Throwable) {
                Log.w(TAG, "webview unavailable: ${e.javaClass.simpleName}")
                WebViewFallbackRuntime.disabledPermanently = true
                endReason = SessionEnd.Failed
                return@withContext emptyList<Pair<String, StreamUrlClassifier.Kind>>()
            }
            try {
                webView.settings.javaScriptEnabled = true
                webView.settings.domStorageEnabled = true
                webView.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest,
                    ): WebResourceResponse? {
                        val reqUrl = request.url?.toString() ?: return null
                        if (!HostNetwork.isAllowedBySnapshot(snapshot, reqUrl)) {
                            Log.i(TAG, "gate block ${logTarget(reqUrl)}")
                            return WebResourceResponse(
                                "text/plain", "utf-8", 403, "Blocked by plugin allowlist",
                                emptyMap(), ByteArrayInputStream(ByteArray(0)),
                            )
                        }
                        if (gate.offer(reqUrl, System.currentTimeMillis())) {
                            Log.i(TAG, "capture ${logTarget(reqUrl)}")
                        }
                        return null
                    }

                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                        if (ChallengeDetector.isChallenge(url, view.title, null)) {
                            gate.onAssessment(isChallenge = true, System.currentTimeMillis())
                        }
                    }
                }
                webView.loadUrl(embedUrl)

                val deadline = System.currentTimeMillis() + SESSION_TIMEOUT_MS
                var lastHtmlCheck = 0L
                while (System.currentTimeMillis() < deadline) {
                    if (gate.isChallengeDetected()) {
                        endReason = SessionEnd.Challenge
                        break
                    }
                    // Keluar-dini hanya dari tangkapan yang sudah lolos
                    // penilaian tantangan pertama (keputusan gerbang).
                    if (gate.earlyExitReady(System.currentTimeMillis())) {
                        endReason = SessionEnd.Captured
                        break
                    }
                    // Penanda kuat pada URL/judul saja sudah cukup menutup
                    // sesi; jalur ini tidak pernah membuka penahanan.
                    if (ChallengeDetector.isChallenge(webView.url, webView.title, null)) {
                        gate.onAssessment(isChallenge = true, System.currentTimeMillis())
                        continue
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastHtmlCheck >= HTML_CHECK_MS) {
                        lastHtmlCheck = now
                        // Judul + cuplikan muatan awal cukup untuk mengenali
                        // halaman tantangan; isi halaman tidak disimpan.
                        // Hasil evaluasi inilah penilaian yang dicatat gerbang:
                        // bersih membuka penahanan, tantangan membuang sesi.
                        webView.evaluateJavascript(
                            "(function(){try{return document.documentElement.outerHTML.slice(0,4000)}catch(e){return ''}})()"
                        ) { result ->
                            if (result != null) {
                                val snippet = if (result.length > 2) {
                                    result.trim('"')
                                        .replace("\\u003C", "<").replace("\\\"", "\"")
                                } else {
                                    ""
                                }
                                val isChallenge = ChallengeDetector.isChallenge(
                                    webView.url, webView.title, snippet,
                                )
                                if (isChallenge) {
                                    gate.onAssessment(
                                        isChallenge = true, System.currentTimeMillis(),
                                    )
                                } else if (snippet.length >= MIN_CLEARING_SNIPPET_CHARS) {
                                    val wasCleared = gate.isCleared()
                                    gate.onAssessment(
                                        isChallenge = false, System.currentTimeMillis(),
                                    )
                                    if (!wasCleared && gate.isCleared()) {
                                        Log.i(TAG, "challenge check passed embed=${logTarget(embedUrl)}")
                                    }
                                }
                            }
                        }
                    }
                    delay(POLL_MS)
                }
                if (gate.isChallengeDetected()) {
                    endReason = SessionEnd.Challenge
                }
                if (endReason == SessionEnd.Challenge) {
                    Log.i(TAG, "challenge ACCESS_CHALLENGE embed=${logTarget(embedUrl)}")
                } else if (endReason == SessionEnd.TimedOut && gate.isEmpty()) {
                    Log.i(TAG, "timeout no-capture embed=${logTarget(embedUrl)}")
                }
                gate.publishable()
            } catch (e: Throwable) {
                Log.w(TAG, "session failed embed=${logTarget(embedUrl)}: ${e.javaClass.simpleName}")
                gate.publishable()
            } finally {
                // Isolasi antar sesi: cookie (termasuk milik tantangan) dibuang
                // dan WebView dihancurkan, selalu di main thread.
                try { webView.stopLoading() } catch (_: Throwable) { }
                try {
                    val cm = CookieManager.getInstance()
                    cm.removeAllCookies(null)
                    cm.flush()
                } catch (_: Throwable) { }
                try { webView.destroy() } catch (_: Throwable) { }
            }
        }
        return links to endReason
    }
}
