package id.streamingmodular.companion

import android.app.Service
import android.content.Intent
import android.os.*
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** Service di proses :js — satu-satunya tempat QuickJS hidup.
 *  Protokol Messenger: what 1=IMPORT(path,sha) 2=CALL(provider,method,argsJson)
 *  3=LIST 4=INFO 5=GLOBALS. Balasan selalu Bundle{resultJson} atau
 *  Bundle{errorCode,error} — pola sama dengan :ext/:py.
 *  Semua pekerjaan JS berjalan di SATU thread pekerja (serial): konteks
 *  QuickJS tidak pernah disentuh dua thread, dan satu panggilan yang
 *  menggantung tidak menumpuk panggilan lain di proses ini — supervisor di
 *  proses utama menegakkan deadline + karantina. */
class JsHostService : Service() {
    private lateinit var manager: JsManager
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "movio-js").apply { isDaemon = true } }

    private val handler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            val replyTo = msg.replyTo
            val what = msg.what
            val data = Bundle(msg.data)
            worker.execute {
                val out = Bundle()
                out.putInt("reqId", data.getInt("reqId", -1))
                try {
                    val json = when (what) {
                        1 -> manager.importJs(File(data.getString("path")!!), data.getString("sha")).toString()
                        2 -> manager.call(data.getString("provider")!!, data.getString("method")!!, JSONObject(data.getString("argsJson") ?: "{}")).toString()
                        3 -> JSONObject().put("providers", manager.listProviders()).toString()
                        4 -> manager.info().toString()
                        5 -> manager.globalsAudit().toString()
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
            }
        }
    }
    private val messenger = Messenger(handler)
    override fun onCreate() {
        super.onCreate()
        manager = JsManager(applicationContext)
    }
    override fun onBind(intent: Intent?): IBinder = messenger.binder
    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
