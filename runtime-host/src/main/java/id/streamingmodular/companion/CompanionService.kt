package id.streamingmodular.companion

import android.app.Service
import android.content.*
import android.os.*
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.io.*
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Server HTTP lokal (127.0.0.1:17890) di proses utama. Tidak pernah memuat kode extension;
 *  semua pekerjaan extension diteruskan ke ExtHostService (:ext) lewat Messenger.
 *  Autentikasi: header X-Companion-Token wajib di semua endpoint kecuali /health.
 *  Token: dari intent extra "token" (dipakai pengujian) atau dibuat acak & dicatat di log/prefs. */
class CompanionService : Service() {
    @Volatile private var token: String = ""
    @Volatile private var running = false
    private var extMessenger: Messenger? = null
    private var pyMessenger: Messenger? = null
    private var jsMessenger: Messenger? = null
    /** Karantina bridge JS: >=3 timeout panggilan per
     *  provider dalam 1 jam -> provider ditahan dengan JS_QUARANTINED. */
    private val jsStrikes = mutableMapOf<String, ArrayDeque<Long>>()
    private val replies = mutableMapOf<Int, Pair<CountDownLatch, Bundle?>>()
    private var seq = 0

    private val replyMessenger = Messenger(object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            val id = msg.data.getInt("reqId", -1)
            synchronized(replies) { replies[id]?.let { replies[id] = it.first to msg.data } }
            replies[id]?.first?.countDown()
        }
    })

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) { extMessenger = Messenger(binder) }
        override fun onServiceDisconnected(name: ComponentName?) { extMessenger = null; bindHosts() }
    }

    private val connPy = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) { pyMessenger = Messenger(binder) }
        override fun onServiceDisconnected(name: ComponentName?) { pyMessenger = null; bindHosts() }
    }

    private val connJs = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) { jsMessenger = Messenger(binder) }
        override fun onServiceDisconnected(name: ComponentName?) { jsMessenger = null; bindHosts() }
    }

    override fun onCreate() {
        super.onCreate()
        bindHosts()
    }

    /**
     * Mengikat proses-proses pembantu yang belum terhubung. Ikatan adalah
     * satu-satunya jalan pekerjaan sampai ke extension, dan proses
     * pembantu bisa dibunuh sistem kapan pun aplikasi berada di latar
     * belakang — jadi ikatan tidak boleh dianggap sekali jadi: fungsi ini
     * dipanggil saat layanan dibuat, setiap kali sebuah ikatan putus, dan
     * setiap kali layanan disentuh ulang lewat perintah mulai. Yang sudah
     * terhubung dilewati; memanggilnya berulang tidak berbahaya.
     */
    private fun bindHosts() {
        if (extMessenger == null) {
            try { bindService(Intent(this, ExtHostService::class.java), conn, Context.BIND_AUTO_CREATE) }
            catch (e: Exception) { Log.w("Companion", "Mengikat proses :ext belum berhasil: ${e.message}") }
        }
        if (pyMessenger == null) {
            try { bindService(Intent(this, PyHostService::class.java), connPy, Context.BIND_AUTO_CREATE) }
            catch (e: Exception) { Log.w("Companion", "Mengikat proses :py belum berhasil: ${e.message}") }
        }
        if (jsMessenger == null) {
            try { bindService(Intent(this, JsHostService::class.java), connJs, Context.BIND_AUTO_CREATE) }
            catch (e: Exception) { Log.w("Companion", "Mengikat proses :js belum berhasil: ${e.message}") }
        }
    }

    private fun jsQuarantineCheck(provider: String) {
        val now = System.currentTimeMillis()
        synchronized(jsStrikes) {
            val q = jsStrikes[provider] ?: return
            while (q.isNotEmpty() && now - q.first() > 3_600_000) q.removeFirst()
            if (q.size >= 3) throw CallException(Err.JS_QUARANTINED, "Provider JS dikarantina (3x timeout dalam 1 jam): $provider")
        }
    }

    private fun jsRecordStrike(provider: String) {
        synchronized(jsStrikes) { jsStrikes.getOrPut(provider) { ArrayDeque() }.addLast(System.currentTimeMillis()) }
    }

    private fun callJs(what: Int, data: Bundle, timeoutSec: Long = 30, strikeProvider: String? = null): JSONObject {
        val m = jsMessenger ?: throw CallException(Err.EXT_UNAVAILABLE, "Proses :js belum terhubung")
        val id = synchronized(this) { ++seq }
        val latch = CountDownLatch(1)
        synchronized(replies) { replies[id] = latch to null }
        val msg = Message.obtain(null, what).apply { this.data = data.apply { putInt("reqId", id) }; replyTo = replyMessenger }
        try {
            m.send(msg)
        } catch (e: RemoteException) {
            // Binder mati: proses pembantunya sudah tidak ada. Bersihkan
            // pegangan lama, ikat ulang, dan jawab dengan kode yang jujur —
            // bukan galat internal generik.
            jsMessenger = null
            synchronized(replies) { replies.remove(id) }
            bindHosts()
            throw CallException(Err.EXT_UNAVAILABLE, "Proses :js belum terhubung")
        }
        if (!latch.await(timeoutSec, TimeUnit.SECONDS)) {
            synchronized(replies) { replies.remove(id) }
            if (strikeProvider != null) jsRecordStrike(strikeProvider)
            throw CallException(Err.JS_TIMEOUT, "Timeout ${timeoutSec} dtk menunggu proses :js")
        }
        val b = synchronized(replies) { replies.remove(id)?.second }
        b?.getString("error")?.let { throw CallException(b.getString("errorCode") ?: Err.INTERNAL, it) }
        return JSONObject(b?.getString("resultJson") ?: "{}")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        token = resolveToken(intent?.getStringExtra("token"))
        bindHosts()
        if (!running) { running = true; Thread { serve() }.start() }
        return START_STICKY
    }

    /**
     * Token layanan harus selalu sama dengan token yang dibaca aplikasi.
     * Urutannya: token yang dibawa perintah mulai (jalur normal dari
     * activity), lalu token tersimpan yang ditulis aplikasi, lalu token
     * yang sudah dipegang layanan ini, dan terakhir token acak baru yang
     * langsung disimpan. Tanpa urutan ini, layanan yang lahir kembali
     * lewat restart otomatis sistem — tanpa intent — akan memakai token
     * acak yang tidak dikenal siapa pun, dan semua panggilan aplikasi
     * ditolak sebagai tidak sah sampai activity berikutnya menimpanya.
     * Nama berkas dan kunci di bawah ini pasangan yang disengaja dengan
     * tempat penyimpanan token di sisi aplikasi.
     */
    private fun resolveToken(fromIntent: String?): String {
        if (!fromIntent.isNullOrEmpty()) return fromIntent
        val prefs = getSharedPreferences("movio-runtime", Context.MODE_PRIVATE)
        val saved = prefs.getString("token", null)
        if (!saved.isNullOrEmpty()) return saved
        if (token.isNotEmpty()) return token
        val fresh = java.util.UUID.randomUUID().toString()
        prefs.edit().putString("token", fresh).apply()
        Log.i("Companion", "Token dibuat: $fresh")
        return fresh
    }

    private fun callPy(what: Int, data: Bundle, timeoutSec: Long = 60): JSONObject {
        val m = pyMessenger ?: throw CallException(Err.EXT_UNAVAILABLE, "Proses :py belum terhubung")
        val id = synchronized(this) { ++seq }
        val latch = CountDownLatch(1)
        synchronized(replies) { replies[id] = latch to null }
        val msg = Message.obtain(null, what).apply { this.data = data.apply { putInt("reqId", id) }; replyTo = replyMessenger }
        try {
            m.send(msg)
        } catch (e: RemoteException) {
            pyMessenger = null
            synchronized(replies) { replies.remove(id) }
            bindHosts()
            throw CallException(Err.EXT_UNAVAILABLE, "Proses :py belum terhubung")
        }
        if (!latch.await(timeoutSec, TimeUnit.SECONDS)) {
            synchronized(replies) { replies.remove(id) }
            throw CallException(Err.EXT_TIMEOUT, "Timeout ${timeoutSec} dtk menunggu proses :py")
        }
        val b = synchronized(replies) { replies.remove(id)?.second }
        b?.getString("error")?.let { throw CallException(b.getString("errorCode") ?: Err.INTERNAL, it) }
        return JSONObject(b?.getString("resultJson") ?: "{}")
    }

    /** Anggaran dispatch :ext per kelas panggilan (pasangan tabel DispatchBudgets
     *  di domain aplikasi): resolusi tautan dapat mengurai halaman batch berisi
     *  puluhan episode beserta cerminnya, jadi kelasnya paling longgar; detail
     *  di tengah; katalog tetap pendek. Watchdog tetap memutus tepat pada
     *  batas kelasnya — dispatch menggantung tidak pernah ditunggu tanpa batas. */
    private fun extBudgetSec(method: String?): Long = when (method) {
        "loadLinks" -> 120
        "load" -> 60
        else -> 20
    }

    private fun callExt(what: Int, data: Bundle, timeoutSec: Long = 20): JSONObject {
        val m = extMessenger ?: throw CallException(Err.EXT_UNAVAILABLE, "Proses :ext belum terhubung")
        val id = synchronized(this) { ++seq }
        val latch = CountDownLatch(1)
        synchronized(replies) { replies[id] = latch to null }
        // Korelasi balasan via reqId yang digemakan proses :ext di Bundle balasannya.
        val msg = Message.obtain(null, what).apply { this.data = data.apply { putInt("reqId", id) }; replyTo = replyMessenger }
        try {
            m.send(msg)
        } catch (e: RemoteException) {
            extMessenger = null
            synchronized(replies) { replies.remove(id) }
            bindHosts()
            throw CallException(Err.EXT_UNAVAILABLE, "Proses :ext belum terhubung")
        }
        if (!latch.await(timeoutSec, TimeUnit.SECONDS)) {
            synchronized(replies) { replies.remove(id) }
            throw CallException(Err.EXT_TIMEOUT, "Timeout ${timeoutSec} dtk menunggu proses :ext (kemungkinan crash — periksa logcat)")
        }
        val b = synchronized(replies) { replies.remove(id)?.second }
        b?.getString("error")?.let { throw CallException(b.getString("errorCode") ?: Err.INTERNAL, it) }
        return JSONObject(b?.getString("resultJson") ?: "{}")
    }

    private fun errorJson(code: String, msg: String?): String =
        JSONObject().put("error", JSONObject().put("code", code).put("message", msg ?: code)).toString()

    private fun serve() {
        ServerSocket(17890, 50, InetAddress.getByName("127.0.0.1")).use { server ->
            Log.i("Companion", "HTTP lokal di 127.0.0.1:17890")
            while (running) {
                val sock = try {
                    server.accept()
                } catch (e: Exception) {
                    // Satu pengecualian accept tidak boleh membunuh server
                    // selamanya sementara proses utama tetap hidup — itu
                    // jalur "runtime tidak tersambung" yang tidak punya
                    // jalan pulih dari dalam aplikasi. Berhenti hanya bila
                    // memang sedang dimatikan; selain itu catat dan
                    // lanjutkan mendengarkan.
                    if (!running || server.isClosed) break
                    Log.w("Companion", "accept() gagal, server tetap mendengarkan: ${e.message}")
                    Thread.sleep(200)
                    continue
                }
                // Klien yang terhubung lalu diam tidak boleh menahan utas
                // penangan selamanya; batas ini di atas anggaran dispatch
                // terpanjang (loadLinks 120 detik).
                sock.soTimeout = 130_000
                // Klien boleh memutus sambungan kapan pun — misalnya muatan
                // dibatalkan saat dispatch masih berjalan — dan penulisan
                // respons ke soket yang sudah mati melempar pengecualian.
                // Itu kejadian biasa pada sambungan yang ditinggalkan, bukan
                // alasan membunuh seluruh proses: tangkap di batas utas,
                // catat, dan biarkan server tetap hidup.
                Thread {
                    try {
                        handle(sock)
                    } catch (e: Exception) {
                        Log.w("Companion", "penangan sambungan berakhir: ${e.javaClass.simpleName}: ${e.message}")
                    }
                }.start()
            }
        }
    }

    private fun handle(sock: java.net.Socket) {
        sock.use {
            val reader = BufferedReader(InputStreamReader(it.getInputStream()))
            val first = reader.readLine() ?: return
            val (method, path) = first.split(" ").let { p -> p[0] to p[1] }
            var len = 0; var tok: String? = null
            while (true) { val line = reader.readLine() ?: break; if (line.isEmpty()) break
                if (line.lowercase().startsWith("content-length:")) len = line.split(":")[1].trim().toInt()
                if (line.lowercase().startsWith("x-companion-token:")) tok = line.split(":", limit = 2)[1].trim() }
            if (len > 64_000_000) {
                val out = errorJson(Err.PAYLOAD_TOO_LARGE, "Badan permintaan terlalu besar: $len byte")
                val bytes = out.toByteArray()
                it.getOutputStream().apply {
                    write("HTTP/1.1 413 OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    write(bytes); flush()
                }
                return
            }
            // Badan dibaca per karakter SAMBIL menghitung byte UTF-8-nya, berhenti
            // tepat di Content-Length (satuan byte). Cara lama membaca sebanyak
            // Content-Length KARAKTER: badan berisi aksara multibyte (mis. emoji
            // pada id provider) membuat hitungan karakter tak pernah mencapai
            // jumlah byte, sehingga handler menggantung menunggu aksara yang
            // tidak pernah ada - akar anomali timeout plugin ber-id non-ASCII.
            val body = buildString {
                var bytes = 0
                while (bytes < len) {
                    val c = reader.read()
                    if (c < 0) break
                    val ch = c.toChar()
                    append(ch)
                    bytes += when {
                        ch.code < 0x80 -> 1
                        ch.code < 0x800 -> 2
                        ch.isHighSurrogate() || ch.isLowSurrogate() -> 2
                        else -> 3
                    }
                }
            }
            val (code, out) = try {
                when {
                    path == "/health" -> 200 to JSONObject().put("ok", true).put("service", "streaming-companion").toString()
                    tok != token -> 401 to errorJson(Err.AUTH, "Token salah/hilang")
                    path == "/import" && method == "POST" -> {
                        val j = JSONObject(body)
                        // Setiap impor menulis berkas tibanya sendiri secara
                        // atomik (lihat IncomingArtifacts): nama bersama yang
                        // ditimpa di tempat membuat impor bersamaan saling
                        // memotong zip dan gagal BAD_PACKAGE pada proses segar.
                        val f = IncomingArtifacts.writeAtomically(
                            File(filesDir, "extensions"), "incoming", "cs3",
                            Base64.decode(j.getString("contentBase64"), Base64.DEFAULT),
                        )
                        val data = Bundle().apply { putString("path", f.absolutePath); putString("sha", j.optString("expectedSha256", null)); putString("repoId", j.optString("repoId", null)) }
                        try {
                            200 to callExt(1, data).toString()
                        } finally {
                            IncomingArtifacts.discard(f)
                        }
                    }
                    path == "/providers" -> 200 to callExt(3, Bundle()).toString()
                    path == "/delete" && method == "POST" -> {
                        val j = JSONObject(body)
                        val data = Bundle().apply { putString("path", j.getString("fileName")) }
                        200 to callExt(5, data).toString()
                    }
                    path == "/restore" && method == "POST" -> {
                        // Pemulihan registry: :ext mengimpor ulang artefak
                        // tersimpannya; daftar hash isi nonaktif diteruskan
                        // apa adanya sebagai argsJson.
                        val j = JSONObject(body)
                        val data = Bundle().apply { putString("argsJson", j.optJSONArray("disabled")?.toString() ?: "[]") }
                        200 to callExt(4, data, timeoutSec = 120).toString()
                    }
                    path == "/py/info" -> 200 to callPy(1, Bundle()).toString()
                    path == "/kodi/load" && method == "POST" -> {
                        val j = JSONObject(body)
                        val data = Bundle().apply { putString("addon", j.getString("addon")) }
                        200 to callPy(2, data).toString()
                    }
                    path == "/kodi/call" && method == "POST" -> {
                        val j = JSONObject(body)
                        val data = Bundle().apply { putString("addon", j.getString("addon")); putString("url", j.getString("url")); putString("query", j.optString("query", "")) }
                        200 to callPy(3, data).toString()
                    }
                    path == "/kodi/probe" && method == "POST" -> 200 to callPy(4, Bundle()).toString()
                    path == "/js/import" && method == "POST" -> {
                        val j = JSONObject(body)
                        val f = IncomingArtifacts.writeAtomically(
                            File(filesDir, "js-extensions"), "incoming", "js3",
                            Base64.decode(j.getString("contentBase64"), Base64.DEFAULT),
                        )
                        val data = Bundle().apply { putString("path", f.absolutePath); putString("sha", j.optString("expectedSha256", null)) }
                        try {
                            200 to callJs(1, data).toString()
                        } finally {
                            IncomingArtifacts.discard(f)
                        }
                    }
                    path == "/js/providers" -> 200 to callJs(3, Bundle()).toString()
                    path == "/js/info" -> 200 to callJs(4, Bundle()).toString()
                    path == "/js/globals" -> 200 to callJs(5, Bundle()).toString()
                    path == "/js/call" && method == "POST" -> {
                        val j = JSONObject(body)
                        val provider = j.getString("provider")
                        jsQuarantineCheck(provider)
                        val data = Bundle().apply { putString("provider", provider); putString("method", j.getString("method")); putString("argsJson", j.optJSONObject("args")?.toString() ?: "{}") }
                        200 to callJs(2, data, strikeProvider = provider).toString()
                    }
                    path == "/call" && method == "POST" -> {
                        val j = JSONObject(body)
                        val callMethod = j.getString("method")
                        val data = Bundle().apply { putString("provider", j.getString("provider")); putString("method", callMethod); putString("argsJson", j.optJSONObject("args")?.toString() ?: "{}") }
                        200 to callExt(2, data, timeoutSec = extBudgetSec(callMethod)).toString()
                    }
                    else -> 404 to errorJson("NOT_FOUND", "Endpoint tidak dikenal: $method $path")
                }
            } catch (e: CallException) { Err.httpStatus(e.code) to errorJson(e.code, e.message) }
            catch (e: org.json.JSONException) { 400 to errorJson(Err.BAD_REQUEST, "JSON tidak valid: ${e.message}") }
            catch (e: Exception) { 500 to errorJson(Err.INTERNAL, "${e.javaClass.simpleName}: ${e.message}") }
            val bytes = out.toByteArray()
            it.getOutputStream().apply {
                write("HTTP/1.1 $code OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                write(bytes); flush()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() {
        running = false
        try { unbindService(conn) } catch (_: Exception) { }
        try { unbindService(connPy) } catch (_: Exception) { }
        try { unbindService(connJs) } catch (_: Exception) { }
        super.onDestroy()
    }
}
