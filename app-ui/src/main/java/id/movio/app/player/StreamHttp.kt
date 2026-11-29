package id.movio.app.player

import android.util.Log
import id.movio.domain.LinkRace
import id.movio.domain.RaceOutcome
import id.movio.domain.StreamLink
import java.io.IOException
import java.net.URI
import java.util.Collections
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Satu klien HTTP bersama untuk semua lalu lintas berkas putar: pemanasan
 * koneksi, balapan tautan, dan sumber data pemutar. Karena kolam koneksinya
 * satu, koneksi yang dibuka pemanasan benar-benar dipakai ulang pemutar
 * (DNS + TLS + soket tidak dibayar dua kali).
 */
object StreamHttp {
    const val DEFAULT_UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36"
    private const val TAG = "MovioStart"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun requestFor(link: StreamLink, range: String? = null): Request {
        val b = Request.Builder().url(link.url)
        var ua: String? = null
        for ((k, v) in link.headers) {
            if (k.equals("User-Agent", ignoreCase = true)) ua = v else b.header(k, v)
        }
        if (link.referer.isNotEmpty() && link.headers.keys.none { it.equals("Referer", ignoreCase = true) }) {
            b.header("Referer", link.referer)
        }
        b.header("User-Agent", ua ?: DEFAULT_UA)
        if (range != null) b.header("Range", range)
        return b.build()
    }

    /** Lama sampai byte pertama badan tiba (ms); null bila gagal atau melewati capMs. */
    suspend fun firstByteMs(link: StreamLink, capMs: Long): Long? {
        val started = System.nanoTime()
        val call = client.newCall(requestFor(link, range = "bytes=0-0"))
        return withTimeoutOrNull(capMs) {
            suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        val ms = try {
                            val first = response.body?.byteStream()?.read() ?: -1
                            if (first >= 0) (System.nanoTime() - started) / 1_000_000 else null
                        } catch (e: Exception) {
                            null
                        }
                        response.close()
                        if (cont.isActive) cont.resume(ms)
                    }
                })
            }
        }
    }

    /**
     * Pemanasan saat Detail dibuka: minta satu byte dari kandidat teratas
     * (host berbeda, maks 3) supaya DNS, TLS, dan soket ke host berkas sudah
     * terbuka sebelum pengguna menekan Putar. Hasil hanya dicatat.
     */
    fun warmUp(links: List<StreamLink>, scope: CoroutineScope) {
        val targets = links
            .distinctBy { runCatching { URI(it.url).host }.getOrNull() ?: it.url }
            .take(3)
        if (targets.isEmpty()) return
        scope.launch {
            val results = coroutineScope {
                targets.map { link ->
                    async {
                        val host = runCatching { URI(link.url).host }.getOrNull() ?: "?"
                        "$host=${firstByteMs(link, 8_000) ?: -1}ms"
                    }
                }.awaitAll()
            }
            Log.i(TAG, "pemanasan ${results.joinToString(" ")}")
        }
    }
}

/**
 * Balapan tautan: kandidat teratas (maks 3) diminta byte pertamanya
 * bersamaan; byte pertama yang tiba menentukan urutan putar lewat
 * [LinkRace.order]. Batas total balapan pendek — bila tidak ada byte yang
 * tiba sampai batasnya, urutan mutu semula dipakai apa adanya.
 */
object LinkRacer {
    private const val TAG = "MovioStart"
    private const val MAX_RACERS = 3
    private const val RACE_CAP_MS = 3_500L

    suspend fun race(candidates: List<StreamLink>): List<StreamLink> {
        if (candidates.size < 2) return candidates
        val racers = candidates.take(MAX_RACERS)
        val outcomes = Collections.synchronizedList(mutableListOf<RaceOutcome>())
        val winnerUrl = withTimeoutOrNull(RACE_CAP_MS) {
            coroutineScope {
                val firstSuccess = Channel<String>(Channel.UNLIMITED)
                val jobs = racers.map { link ->
                    launch {
                        val ms = StreamHttp.firstByteMs(link, RACE_CAP_MS)
                        outcomes += RaceOutcome(link.url, ms)
                        if (ms != null) firstSuccess.trySend(link.url)
                    }
                }
                val w = firstSuccess.receive()
                jobs.forEach { it.cancel() }
                w
            }
        }
        val summary = outcomes.joinToString(" ") { o ->
            val host = runCatching { URI(o.url).host }.getOrNull() ?: "?"
            "$host=${o.firstByteMs ?: -1}ms"
        }
        Log.i(TAG, "balapan pemenang=${winnerUrl?.let { runCatching { URI(it).host }.getOrNull() } ?: "-"} $summary")
        if (winnerUrl == null) return candidates
        return LinkRace.order(candidates, outcomes)
    }
}
