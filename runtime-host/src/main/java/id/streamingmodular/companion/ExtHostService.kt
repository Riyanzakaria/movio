package id.streamingmodular.companion

import android.app.Service
import android.content.Intent
import android.os.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Service di proses :ext — satu-satunya tempat kode extension hidup.
 *  Protokol Messenger: what 1=IMPORT(path,sha,repoId?) 2=CALL(provider,method,argsJson) 3=LIST
 *  4=RESTORE(argsJson = JSONArray hash isi yang dinonaktifkan)
 *  5=DELETE(path = nama berkas artefak).
 *  Balasan selalu Bundle{resultJson} atau Bundle{error}. Crash di sini tidak menjatuhkan proses utama.
 *
 *  Konkurensi terbatas (pengganti model serial lama): pesan TIDAK lagi
 *  dikerjakan di main looper :ext. Handler hanya menyalin isi pesan lalu
 *  menyerahkan ke lajur pekerja sesuai kelas panggilannya (ExtDispatchPolicy):
 *  resolusi tautan (loadLinks, yang di dalamnya sesi WebView fallback berjalan
 *  serial dan lama) punya lajur terbatas sendiri, sedangkan pekerjaan katalog
 *  berjalan di lajur dengan antrean yang menampung fan-out semua provider.
 *  Kelebihan beban ditolak seketika dengan kode QUEUE_SATURATED, bukan menumpuk
 *  tanpa batas di belakang satu provider yang menggantung. Keadaan gerbang per
 *  panggilan (sesi, allowlist, fixture) thread-local / registry per provider,
 *  jadi dispatch yang berjalan bersamaan tidak saling menimpa. */
class ExtHostService : Service() {
    private lateinit var manager: ExtManager

    private class Task(
        val what: Int, val reqId: Int, val replyTo: Messenger?,
        val path: String?, val sha: String?, val repoId: String?,
        val provider: String?, val method: String?, val argsJson: String?,
    )

    private fun lanePool(lane: ExtDispatchPolicy.Lane) = ThreadPoolExecutor(
        ExtDispatchPolicy.workers(lane), ExtDispatchPolicy.workers(lane),
        0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(ExtDispatchPolicy.queueCapacity(lane)),
        { r -> Thread(r, "ext-${lane.name.lowercase()}").apply { isDaemon = true } },
    )

    private val catalogPool = lanePool(ExtDispatchPolicy.Lane.CATALOG)
    private val linksPool = lanePool(ExtDispatchPolicy.Lane.LINKS)

    private val handler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            val task = Task(
                what = msg.what,
                reqId = msg.data.getInt("reqId", -1),
                replyTo = msg.replyTo,
                path = msg.data.getString("path"),
                sha = msg.data.getString("sha"),
                repoId = msg.data.getString("repoId"),
                provider = msg.data.getString("provider"),
                method = msg.data.getString("method"),
                argsJson = msg.data.getString("argsJson"),
            )
            val lane = ExtDispatchPolicy.laneFor(task.what, task.method)
            val pool = if (lane == ExtDispatchPolicy.Lane.LINKS) linksPool else catalogPool
            try {
                pool.execute { dispatch(task) }
            } catch (e: RejectedExecutionException) {
                reply(task, Bundle().apply {
                    putString("errorCode", Err.QUEUE_SATURATED)
                    putString("error", ExtDispatchPolicy.saturatedMessage(lane))
                })
            }
        }
    }

    private fun reply(task: Task, out: Bundle) {
        out.putInt("reqId", task.reqId)
        val msg = Message.obtain()
        msg.data = out
        try { task.replyTo?.send(msg) } catch (_: RemoteException) { }
    }

    private fun dispatch(task: Task) {
        val out = Bundle()
        val t0 = System.currentTimeMillis()
        android.util.Log.i("MovioDispatch", "start what=${task.what} provider=${task.provider} method=${task.method} thread=${Thread.currentThread().name}")
        try {
            when (task.what) {
                1 -> {
                    val r = manager.importCs3(File(task.path!!), task.sha, task.repoId)
                    out.putString("resultJson", r.toString())
                }
                2 -> {
                    val r = manager.call(task.provider!!, task.method!!, JSONObject(task.argsJson ?: "{}"))
                    out.putString("resultJson", r.toString())
                }
                3 -> out.putString("resultJson", JSONObject().put("providers", manager.listProviders()).toString())
                4 -> {
                    val arr = JSONArray(task.argsJson ?: "[]")
                    val disabled = (0 until arr.length()).map { arr.getString(it) }.toSet()
                    out.putString("resultJson", manager.restoreArtifacts(disabled).toString())
                }
                5 -> out.putString("resultJson", manager.deleteArtifact(task.path!!).toString())
                else -> out.putString("error", "what tidak dikenal: ${task.what}")
            }
        } catch (e: CallException) {
            out.putString("errorCode", e.code); out.putString("error", e.message ?: e.code)
        } catch (e: Throwable) {
            out.putString("errorCode", Err.INTERNAL); out.putString("error", "${e.javaClass.simpleName}: ${e.message}")
        }
        android.util.Log.i("MovioDispatch", "end what=${task.what} provider=${task.provider} method=${task.method} dur=${System.currentTimeMillis() - t0}ms code=${out.getString("errorCode") ?: "ok"}")
        reply(task, out)
    }

    private val messenger = Messenger(handler)
    override fun onCreate() {
        super.onCreate()
        com.lagradost.cloudstream3.HostContextHolder.appContext = applicationContext
        // Fallback WebView untuk loadExtractor hidup di proses ini; tanpa
        // wiring ini ia nonaktif dan loadExtractor berperilaku lama.
        id.streamingmodular.companion.webview.WebViewFallbackRuntime.init(applicationContext)
        // Gerbang jaringan plugin (NiceHttp) menegakkan allowlist HostNetwork milik companion.
        com.lagradost.cloudstream3.NetworkGate.checker = { url -> HostNetwork.requireAllowed(url) }
        // Extractor bawaan host untuk jalur loadExtractor generik plugin.
        com.lagradost.cloudstream3.utils.extractorApis.addAll(
            listOf(
                com.lagradost.cloudstream3.extractors.JWPlayer(),
                com.lagradost.cloudstream3.extractors.Blogger(),
                com.lagradost.cloudstream3.extractors.PixelDrain(),
                com.lagradost.cloudstream3.extractors.VidhideExtractor(),
                com.lagradost.cloudstream3.extractors.VidHidePro(),
                com.lagradost.cloudstream3.extractors.VidHidePro6(),
                com.lagradost.cloudstream3.extractors.VidHidePro1(),
                com.lagradost.cloudstream3.extractors.VidHidePro2(),
                com.lagradost.cloudstream3.extractors.VidHidePro3(),
                com.lagradost.cloudstream3.extractors.Acefile(),
                com.lagradost.cloudstream3.extractors.EmturbovidExtractor(),
                com.lagradost.cloudstream3.extractors.FileMoonIn(),
                com.lagradost.cloudstream3.extractors.Dailymotion(),
                com.lagradost.cloudstream3.extractors.Geodailymotion(),
            )
        )
        manager = ExtManager(applicationContext)
    }
    override fun onBind(intent: Intent?): IBinder = messenger.binder
    override fun onDestroy() {
        catalogPool.shutdownNow()
        linksPool.shutdownNow()
        super.onDestroy()
    }
}
