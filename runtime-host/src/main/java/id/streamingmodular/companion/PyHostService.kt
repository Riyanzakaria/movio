package id.streamingmodular.companion

import android.app.Service
import android.content.Intent
import android.os.*
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Service di proses :py — satu-satunya tempat runtime Python (Chaquopy) hidup.
 *  Runtime Kodi: CPython tertanam + shim xbmc menjalankan
 *  addon Kodi nyata (plugin.video.vimeo) dan memetakan model direktorinya.
 *  Protokol Messenger: what 1=PYINFO 2=KODI_LOAD(addon) 3=KODI_CALL(addon,url,query) 4=KODI_PROBE.
 *  Balasan selalu Bundle{resultJson} atau Bundle{errorCode,error} — pola sama dengan :ext.
 *  Python dimulai malas (panggilan pertama) di thread handler; dispatch addon
 *  berjalan di proses ini saja, tidak pernah di proses utama. */
class PyHostService : Service() {
    @Volatile private var runner: com.chaquo.python.PyObject? = null

    private fun ensureRunner(): com.chaquo.python.PyObject {
        runner?.let { return it }
        extractAddonAssets()
        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(applicationContext))
        }
        val r = Python.getInstance().getModule("movio_kodi.runner")
        val grants = JSONObject()
            .put("plugin.video.vimeo", JSONArray(listOf("api.vimeo.com", "player.vimeo.com")))
            .put("plugin.video.netzkino_de", JSONArray(listOf("api.netzkino.de.simplecache.net")))
            .put("probe.play", JSONArray(listOf("media.fixture.local")))
        val fixture = JSONObject()
            .put("api.vimeo.com", "http://10.0.2.2:18081")
            .put("player.vimeo.com", "http://10.0.2.2:18081")
            .put("api.netzkino.de.simplecache.net", "http://10.0.2.2:18082")
            .put("media.fixture.local", "http://10.0.2.2:18082")
        val cfg = JSONObject().put("grants", grants).put("fixture", fixture)
        r.callAttr("init", applicationContext.filesDir.absolutePath, cfg.toString())
        runner = r
        return r
    }

    /** Salin pohon aset kodi-addons dari APK ke filesDir (sekali; penanda versi sederhana). */
    private fun extractAddonAssets() {
        val dest = File(applicationContext.filesDir, "kodi-addons")
        val marker = File(applicationContext.filesDir, "kodi-addons.extracted")
        if (marker.exists()) return
        copyAssetTree("kodi-addons", dest)
        marker.writeText("1")
    }

    private fun copyAssetTree(assetPath: String, dest: File) {
        val am = applicationContext.assets
        val children = am.list(assetPath) ?: return
        if (children.isEmpty()) {
            dest.parentFile?.mkdirs()
            am.open(assetPath).use { input -> dest.outputStream().use { input.copyTo(it) } }
            return
        }
        dest.mkdirs()
        for (child in children) {
            copyAssetTree("$assetPath/$child", File(dest, child))
        }
    }

    private fun callPython(fn: String, vararg args: Any?): String {
        val r = ensureRunner()
        return r.callAttr(fn, *args)?.toString() ?: "{}"
    }

    private val handler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            // Python dispatch bisa lambat (impor pertama); jalankan di thread pekerja
            // agar tidak memblokir looper proses :py, balasan tetap via Messenger.
            val replyTo = msg.replyTo
            val what = msg.what
            val data = Bundle(msg.data)
            Thread {
                val out = Bundle()
                out.putInt("reqId", data.getInt("reqId", -1))
                try {
                    val json = when (what) {
                        1 -> callPython("py_info")
                        2 -> callPython("kodi_load", data.getString("addon")!!)
                        3 -> callPython("kodi_call", data.getString("addon")!!, data.getString("url")!!, data.getString("query") ?: "")
                        4 -> callPython("kodi_probe")
                        else -> throw CallException(Err.BAD_REQUEST, "what tidak dikenal: $what")
                    }
                    out.putString("resultJson", json)
                } catch (e: CallException) {
                    out.putString("errorCode", e.code); out.putString("error", e.message ?: e.code)
                } catch (e: Throwable) {
                    val root = Err.root(e)
                    out.putString("errorCode", Err.INTERNAL)
                    out.putString("error", "${root.javaClass.simpleName}: ${root.message}")
                }
                val reply = Message.obtain()
                reply.data = out
                try { replyTo?.send(reply) } catch (_: RemoteException) { }
            }.start()
        }
    }
    private val messenger = Messenger(handler)
    override fun onBind(intent: Intent?): IBinder = messenger.binder
}
