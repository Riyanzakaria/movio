package id.streamingmodular.companion

import android.content.Context
import android.util.Log
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.File
import java.net.InetAddress
import java.net.URI
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

/** Berjalan HANYA di proses :js. Mengimpor, memverifikasi, dan memanggil
 *  provider JavaScript lewat sandbox QuickJS.
 *  Gerbang impor meniru ExtManager (.cs3): SHA-256 -> struktur -> tanda
 *  tangan/pin -> dependensi jsBridgeApi:>=N -> izin subset dikenal -> wajib
 *  registrasi provider. Eksekusi: konteks QuickJS SEGAR tiap panggilan,
 *  kapabilitas deny-by-default, jaringan hanya lewat gerbang di kelas ini. */
class JsManager(private val ctx: Context) {

    data class JsProviderEntry(
        val id: String, val manifest: JSONObject, val bytecode: ByteArray,
        val networkAllowlist: Set<String>, val fixtureBase: String = "", val fixtureScope: String = "",
        val sha256: String, val meta: JSONObject
    )

    /** Keadaan satu panggilan kontrak: kuota, log, dokumen jsoup, sesi HTTP. */
    inner class JsSession(val entry: JsProviderEntry) {
        var requestCount = 0
        var logLines = 0
        var logBytes = 0
        var logTruncated = false
        val logs = mutableListOf<String>()
        val docs = mutableMapOf<String, org.jsoup.nodes.Document>()
        var docSeq = 0
        var fixtureUsed = false
    }

    val providers = mutableMapOf<String, JsProviderEntry>()
    val bridge = JsHostBridge(this)
    @Volatile private var session: JsSession? = null
    @Volatile private var restored = false
    private val restoreLock = Any()

    /** Provider yang pernah diimpor tersimpan sebagai berkas di
     *  filesDir/js-extensions, tetapi registri di memori hilang bila
     *  proses :js mati dan lahir kembali. Pulihkan registri dari berkas
     *  tersimpan pada akses pertama; setiap berkas diverifikasi ulang
     *  penuh oleh importJs (tanda tangan/pin, dependensi, izin), jadi
     *  berkas yang berubah sesudah impor tetap ditolak. */
    private fun ensureRestored() {
        if (restored) return
        synchronized(restoreLock) {
            if (restored) return
            restored = true
            val dir = File(ctx.filesDir, "js-extensions")
            val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".js3") }
                ?.sortedBy { it.name } ?: return
            for (stored in files) {
                try {
                    // Impor dari salinan sementara: importJs menyalin berkas
                    // sumber ke tujuannya, dan menyalin berkas ke dirinya
                    // sendiri bisa merusak isinya.
                    val tmp = File(ctx.cacheDir, "js-restore-${stored.name}")
                    stored.copyTo(tmp, overwrite = true)
                    val report = importJs(tmp, null)
                    tmp.delete()
                    if (!report.optBoolean("ok")) {
                        Log.w("JsManager", "Pemulihan provider JS ditolak untuk ${stored.name}: ${report.optString("error")}")
                    }
                } catch (e: Exception) {
                    Log.w("JsManager", "Pemulihan provider JS gagal untuk ${stored.name}: ${e.message}")
                }
            }
        }
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    /** Cookie jar per provider (proses-lifetime), dikunci per (provider, host). */
    private val cookieJars = mutableMapOf<String, MutableMap<String, MutableMap<String, String>>>()
    private val selectorPool = Executors.newCachedThreadPool()

    companion object {
        const val ENGINE = "quickjs-ng"
        const val ENGINE_VERSION = "0.18.0"
        const val MAX_REQUESTS_PER_CALL = 50
        const val MAX_RESPONSE_BYTES = 5_000_000
        const val MAX_RESULT_CHARS = 2_000_000
        const val MAX_RESULT_DEPTH = 32
        const val MAX_LOG_LINES = 100
        const val MAX_LOG_BYTES = 16_384
        const val MAX_STORAGE_VALUE_CHARS = 256_000
        const val MAX_STORAGE_TOTAL_CHARS = 1_000_000
        const val CALL_DEADLINE_MS = 10_000L
        const val COMPANION_UA = "Mozilla/5.0 (Linux; Android 14) MovioCompanion/1.0"
        /** Alias host emulator (10.0.2.2) adalah infrastruktur fixture milik
         *  lingkungan uji sendiri; pengecualian SSRF hanya untuk host ini dan
         *  hanya bila ia memang dituju (rewriter fixture / allowlist eksplisit). */
        const val FIXTURE_HOST = "10.0.2.2"
    }

    // ---------------------------------------------------------------- impor
    private fun fail(report: JSONObject, code: String, msg: String): JSONObject =
        report.put("ok", false).put("errorCode", code).put("error", msg)

    fun importJs(file: File, expectedSha256: String?): JSONObject {
        if (!Keys.JS_BRIDGE_ENABLED) throw CallException(Err.JS_BRIDGE_DISABLED, "Bridge JS nonaktif di build ini (jsBridge=off)")
        if (!JsNative.available) throw CallException(Err.LOAD_FAILED, "libmoviojs.so tidak tersedia di build ini")
        val report = JSONObject()
        val bytes = file.readBytes()
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        report.put("sha256", sha).put("engine", "$ENGINE $ENGINE_VERSION")
        if (expectedSha256 != null && !sha.equals(expectedSha256, true))
            return fail(report, Err.SHA_MISMATCH, "SHA-256 tidak cocok dengan yang diharapkan")
        try {
            ZipFile(file).use { zip ->
                val manifestEntry = zip.getEntry("manifest.json")
                    ?: return fail(report, Err.BAD_PACKAGE, "manifest.json hilang")
                val manifestBytes = zip.getInputStream(manifestEntry).readBytes()
                val manifest = JSONObject(String(manifestBytes, Charsets.UTF_8))
                val scriptName = manifest.optString("script", "provider.js")
                val scriptEntry = zip.getEntry(scriptName)
                    ?: return fail(report, Err.BAD_PACKAGE, "Berkas skrip hilang: $scriptName")
                val scriptBytes = zip.getInputStream(scriptEntry).readBytes()
                val script = String(scriptBytes, Charsets.UTF_8)
                report.put("manifest", manifest)

                // 1) Kepercayaan: tanda tangan RSA atas (manifest || skrip), atau pin SHA-256.
                val sigEntry = zip.getEntry("META-INF/plugin.sig")
                if (sigEntry != null) {
                    val sigBytes = Base64.getDecoder().decode(String(zip.getInputStream(sigEntry).readBytes()).trim())
                    val pub = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(Keys.PLUGIN_PUBKEY_B64)))
                    val verifier = Signature.getInstance("SHA256withRSA").apply { initVerify(pub); update(manifestBytes); update(scriptBytes) }
                    if (!verifier.verify(sigBytes)) return fail(report, Err.SIGNATURE_INVALID, "Tanda tangan tidak valid")
                    report.put("signatureOk", true).put("trustMode", "signature")
                } else if (sha in Keys.PINNED_SHA256) {
                    report.put("signatureOk", false).put("pinOk", true).put("trustMode", "sha256-pin")
                } else {
                    return fail(report, Err.UNTRUSTED, "Tidak ada jangkar kepercayaan: plugin.sig hilang dan SHA-256 tidak ada di pin hasil review")
                }

                // 2) Dependensi: hanya jsBridgeApi:>=N yang dikenal.
                val deps = manifest.optJSONArray("dependencies") ?: JSONArray()
                for (i in 0 until deps.length()) {
                    val d = deps.getString(i)
                    if (d.startsWith("jsBridgeApi:>=")) {
                        if (d.removePrefix("jsBridgeApi:>=").toInt() > Keys.JS_BRIDGE_API_VERSION)
                            return fail(report, Err.DEPENDENCY_UNMET, "Dependensi tidak terpenuhi: $d (bridge v${Keys.JS_BRIDGE_API_VERSION})")
                    } else return fail(report, Err.DEPENDENCY_UNMET, "Dependensi tidak dikenal untuk paket JS: $d")
                }

                // 3) Izin: subset yang dikenal; network:<host> menjadi allowlist.
                val perms = manifest.optJSONArray("permissions") ?: JSONArray()
                val allowlist = mutableSetOf<String>()
                for (i in 0 until perms.length()) {
                    val p = perms.getString(i)
                    if (p.startsWith("network:")) allowlist.add(p.removePrefix("network:"))
                    else if (p !in Keys.ALLOWED_PERMISSIONS) return fail(report, Err.PERMISSION_DENIED, "Izin tidak dikenal/ditolak: $p")
                }
                val grant = Keys.GRANTS[sha]
                if (grant != null) {
                    grant.networkCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { allowlist.add(it) }
                    report.put("grantNetwork", grant.networkCsv)
                    if (grant.fixtureBase.isNotEmpty()) report.put("fixtureScope", grant.fixtureScope)
                }
                report.put("networkAllowlist", JSONArray(allowlist.toList()))

                // 4) Kompilasi bytecode sekali + validasi registrasi di konteks sekali pakai.
                val bytecode = JsNative.nativeCompile(script)
                    ?: return fail(report, Err.LOAD_FAILED, "Kompilasi QuickJS gagal: ${JsNative.nativeCompileError()}")
                val meta = validateRegistration(bytecode)
                    ?: return fail(report, Err.NO_PROVIDER, "Skrip tidak mendaftarkan provider (registerProvider / fungsi global)")
                val id = meta.optString("name").ifEmpty { manifest.getString("name") }
                meta.put("bytecodeBytes", bytecode.size)

                val dest = File(ctx.filesDir, "js-extensions/${id.replace(Regex("[^A-Za-z0-9_.-]"), "_")}.js3")
                dest.parentFile?.mkdirs(); file.copyTo(dest, overwrite = true); dest.setReadOnly()

                providers[id] = JsProviderEntry(id, manifest, bytecode, allowlist, grant?.fixtureBase ?: "", grant?.fixtureScope ?: "", sha, meta)
                return report.put("ok", true).put("providers", JSONArray(listOf(id))).put("meta", meta)
            }
        } catch (e: CallException) {
            return fail(report, e.code, e.message ?: e.code)
        } catch (e: Exception) {
            return fail(report, Err.BAD_PACKAGE, "Paket tidak valid: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /** Jalankan bytecode di konteks segar dan baca metadata registrasi. */
    private fun validateRegistration(bytecode: ByteArray): JSONObject? {
        val h = JsNative.nativeCreate(bridge)
        try {
            JsNative.nativeSetDeadline(h, CALL_DEADLINE_MS)
            val env = JSONObject(JsNative.nativeEvalBytecode(h, bytecode))
            if (!env.optBoolean("ok")) {
                throw CallException(Err.LOAD_FAILED, "Evaluasi awal skrip gagal: ${env.optString("code")}: ${env.optString("message")}")
            }
            val meta = JSONObject(JsNative.nativeGetMeta(h))
            if (!meta.optBoolean("registered")) return null
            val anyFn = listOf("has_getMainPage", "has_search", "has_load", "has_loadLinks").any { meta.optBoolean(it) }
            if (!anyFn) return null
            return meta
        } finally {
            JsNative.nativeDestroy(h)
        }
    }

    fun listProviders(): JSONArray {
        ensureRestored()
        val out = JSONArray()
        for (p in providers.values) out.put(JSONObject()
            .put("id", p.id).put("kind", "js").put("name", p.meta.optString("name", p.id))
            .put("mainUrl", p.meta.optString("mainUrl", "")).put("lang", p.meta.optString("lang", ""))
            .put("supportedTypes", p.meta.optJSONArray("supportedTypes") ?: JSONArray())
            .put("license", p.manifest.optString("license", "unverified"))
            .put("sha256", p.sha256))
        return out
    }

    fun info(): JSONObject = JSONObject()
        .put("engine", ENGINE).put("engineVersion", ENGINE_VERSION)
        .put("bridgeApi", Keys.JS_BRIDGE_API_VERSION).put("enabled", Keys.JS_BRIDGE_ENABLED)
        .put("nativeAvailable", JsNative.available).put("pid", android.os.Process.myPid())

    /** Audit permukaan global pada konteks segar. */
    fun globalsAudit(): JSONObject {
        if (!Keys.JS_BRIDGE_ENABLED) throw CallException(Err.JS_BRIDGE_DISABLED, "Bridge JS nonaktif di build ini")
        if (!JsNative.available) throw CallException(Err.LOAD_FAILED, "libmoviojs.so tidak tersedia")
        val h = JsNative.nativeCreate(bridge)
        try {
            return JSONObject().put("globals", JSONArray(JsNative.nativeGlobals(h)))
        } finally {
            JsNative.nativeDestroy(h)
        }
    }

    // ------------------------------------------------------------- dispatch
    fun call(providerId: String, method: String, args: JSONObject): JSONObject {
        if (!Keys.JS_BRIDGE_ENABLED) throw CallException(Err.JS_BRIDGE_DISABLED, "Bridge JS nonaktif di build ini (jsBridge=off)")
        if (!JsNative.available) throw CallException(Err.LOAD_FAILED, "libmoviojs.so tidak tersedia di build ini")
        ensureRestored()
        val entry = providers[providerId] ?: throw CallException(Err.PROVIDER_NOT_FOUND, "Provider JS tidak dikenal: $providerId")
        val argsArr = JSONArray()
        when (method) {
            "getMainPage" -> {
                val first = entry.meta.optJSONArray("mainPage")?.optJSONObject(0)
                val req = JSONObject()
                    .put("name", first?.optString("name") ?: "")
                    .put("data", first?.optString("data")?.ifEmpty { null } ?: first?.optString("url") ?: "")
                argsArr.put(args.optInt("page", 1)).put(req)
            }
            "search" -> argsArr.put(args.getString("query"))
            "load" -> argsArr.put(args.getString("url"))
            "loadLinks" -> argsArr.put(args.getString("data"))
            else -> throw CallException(Err.METHOD_NOT_SUPPORTED, "Metode tidak dikenal: $method")
        }
        val s = JsSession(entry)
        session = s
        val h = JsNative.nativeCreate(bridge)
        try {
            JsNative.nativeSetDeadline(h, CALL_DEADLINE_MS)
            val loadEnv = JSONObject(JsNative.nativeEvalBytecode(h, entry.bytecode))
            if (!loadEnv.optBoolean("ok")) throw envelopeException(loadEnv, s)
            JsNative.nativeSetDeadline(h, CALL_DEADLINE_MS)
            val callEnv = JSONObject(JsNative.nativeCall(h, method, argsArr.toString()))
            if (!callEnv.optBoolean("ok")) throw envelopeException(callEnv, s)
            val resultJson = callEnv.getString("resultJson")
            if (resultJson.length > MAX_RESULT_CHARS)
                throw CallException(Err.PLUGIN_EXCEPTION, "Hasil provider melebihi batas 2 MB (${resultJson.length} karakter)")
            val parsed: Any = try {
                when (method) {
                    "search" -> JSONArray(resultJson)
                    else -> if (resultJson == "null") JSONObject.NULL else JSONObject(resultJson)
                }
            } catch (e: Exception) {
                throw CallException(Err.PLUGIN_EXCEPTION, "Hasil provider bukan JSON sah untuk metode $method")
            }
            if (parsed != JSONObject.NULL) {
                if (depthOf(parsed) > MAX_RESULT_DEPTH)
                    throw CallException(Err.PLUGIN_EXCEPTION, "Hasil provider bersarang lebih dari $MAX_RESULT_DEPTH tingkat")
                validateSchema(method, parsed)
            }
            val out = JSONObject()
            out.put("result", parsed)
            out.put("logs", JSONArray(s.logs))
            out.put("logTruncated", s.logTruncated)
            out.put("hostRequests", s.requestCount)
            out.put("fixtureUsed", s.fixtureUsed)
            return out
        } finally {
            JsNative.nativeDestroy(h)
            session = null
        }
    }

    private fun envelopeException(env: JSONObject, s: JsSession? = null): CallException {
        val code = env.optString("code", Err.PLUGIN_EXCEPTION)
        val known = setOf(Err.JS_TIMEOUT, Err.JS_OOM, Err.NETWORK_BLOCKED, Err.PLUGIN_EXCEPTION, Err.METHOD_NOT_SUPPORTED, Err.JS_QUOTA, Err.STORAGE_QUOTA, Err.RESPONSE_TOO_LARGE, Err.NETWORK_ERROR)
        // Log konsol yang tertangkap sebelum kegagalan ikut dibawa (dibatasi)
        // agar penolakan gerbang dsb. tetap punya jejak yang bisa diaudit.
        val logTail = s?.logs?.takeLast(5)?.joinToString(" | ")?.take(600)
        val suffix = if (!logTail.isNullOrEmpty()) " [logs: $logTail]" else ""
        return CallException(if (code in known) code else Err.PLUGIN_EXCEPTION, "${env.optString("name")}: ${env.optString("message")}$suffix")
    }

    private fun depthOf(v: Any?): Int = when (v) {
        is JSONObject -> { var m = 0; val keys = v.keys(); while (keys.hasNext()) { m = maxOf(m, depthOf(v.get(keys.next()))) }; m + 1 }
        is JSONArray -> { var m = 0; for (i in 0 until v.length()) m = maxOf(m, depthOf(v.get(i))); m + 1 }
        else -> 0
    }

    /** Validasi skema ringan per metode: pelanggaran -> PLUGIN_EXCEPTION. */
    private fun validateSchema(method: String, parsed: Any) {
        fun bad(why: String): Nothing = throw CallException(Err.PLUGIN_EXCEPTION, "Skema hasil tidak sah ($method): $why")
        when (method) {
            "getMainPage" -> {
                val o = parsed as? JSONObject ?: bad("bukan objek")
                val lists = o.optJSONArray("lists") ?: o.optJSONArray("sections") ?: bad("tidak ada lists/sections")
                for (i in 0 until lists.length()) {
                    val item = lists.optJSONObject(i) ?: bad("entri seksi $i bukan objek")
                    if (item.optJSONArray("list") == null && item.optJSONArray("items") == null) bad("seksi $i tanpa list/items")
                }
            }
            "search" -> {
                val a = parsed as? JSONArray ?: bad("bukan array")
                for (i in 0 until a.length()) if (a.optJSONObject(i) == null) bad("hasil $i bukan objek")
            }
            "load" -> { parsed as? JSONObject ?: bad("bukan objek") }
            "loadLinks" -> {
                val o = parsed as? JSONObject ?: bad("bukan objek")
                if (o.optJSONArray("links") == null) bad("tidak ada links")
            }
        }
    }

    // ------------------------------------------------- kapabilitas host (JNI)
    /** Satu-satunya pintu kapabilitas. Dipanggil dari C di thread :js yang sama. */
    fun hostCall(name: String, argsJson: String): String {
        val s = session ?: return hostErr(Err.INTERNAL, "Tidak ada sesi panggilan aktif")
        return try {
            val args = JSONArray(argsJson)
            val value: Any? = when (name) {
                "http.get" -> doHttp(s, "GET", args)
                "http.post" -> doHttp(s, "POST", args)
                "html.parse" -> doHtmlParse(s, args)
                "html.select" -> doHtmlSelect(s, args)
                "storage.get" -> doStorageGet(s, args)
                "storage.set" -> doStorageSet(s, args)
                "unpackPacked" -> com.lagradost.cloudstream3.utils.JsUnpacker(args.optString(0)).unpack() ?: JSONObject.NULL
                "crypto.md5" -> digest("MD5", args.optString(0))
                "crypto.sha1" -> digest("SHA-1", args.optString(0))
                "crypto.sha256" -> digest("SHA-256", args.optString(0))
                "console.log" -> { doLog(s, args); JSONObject.NULL }
                else -> throw CallException(Err.METHOD_NOT_SUPPORTED, "Kapabilitas tidak dikenal: $name")
            }
            JSONObject().put("ok", true).put("value", value ?: JSONObject.NULL).toString()
        } catch (e: CallException) {
            hostErr(e.code, e.message ?: e.code)
        } catch (e: Exception) {
            hostErr(Err.PLUGIN_EXCEPTION, "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun hostErr(code: String, msg: String): String =
        JSONObject().put("ok", false).put("code", code).put("message", msg).toString()

    private fun digest(algo: String, text: String): String =
        MessageDigest.getInstance(algo).digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun doLog(s: JsSession, args: JSONArray) {
        val parts = args.optJSONArray(0) ?: JSONArray()
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            if (i > 0) sb.append(' ')
            val v = parts.opt(i)
            sb.append(if (v is String) v else v.toString())
        }
        val line = sb.toString()
        Log.i("JsBridge", "[${s.entry.id}] $line")
        if (s.logLines >= MAX_LOG_LINES || s.logBytes + line.length > MAX_LOG_BYTES) { s.logTruncated = true; return }
        s.logLines++; s.logBytes += line.length
        s.logs.add(line)
    }

    // ------------------------------------------------------------- storage
    private fun storageFile(providerId: String): File {
        val dir = File(ctx.filesDir, "js-storage").apply { mkdirs() }
        return File(dir, providerId.replace(Regex("[^A-Za-z0-9_.-]"), "_") + ".json")
    }

    @Synchronized
    private fun doStorageGet(s: JsSession, args: JSONArray): Any? {
        val f = storageFile(s.entry.id)
        if (!f.exists()) return JSONObject.NULL
        val store = JSONObject(f.readText())
        val v = store.opt(args.getString(0))
        return v ?: JSONObject.NULL
    }

    @Synchronized
    private fun doStorageSet(s: JsSession, args: JSONArray): Any? {
        val key = args.getString(0)
        val value = args.opt(1) ?: JSONObject.NULL
        val valueStr = if (value is String) value else value.toString()
        if (valueStr.length > MAX_STORAGE_VALUE_CHARS)
            throw CallException(Err.STORAGE_QUOTA, "Nilai storage melebihi ${MAX_STORAGE_VALUE_CHARS} karakter")
        val f = storageFile(s.entry.id)
        val store = if (f.exists()) JSONObject(f.readText()) else JSONObject()
        store.put(key, value)
        val total = store.toString()
        if (total.length > MAX_STORAGE_TOTAL_CHARS)
            throw CallException(Err.STORAGE_QUOTA, "Total storage provider melebihi ${MAX_STORAGE_TOTAL_CHARS} karakter")
        f.writeText(total)
        return true
    }

    // ---------------------------------------------------------------- html
    private fun doHtmlParse(s: JsSession, args: JSONArray): Any {
        val doc = Jsoup.parse(args.getString(0))
        val id = "doc${++s.docSeq}"
        s.docs[id] = doc
        return JSONObject().put("docId", id)
    }

    private fun doHtmlSelect(s: JsSession, args: JSONArray): Any {
        val doc = s.docs[args.getString(0)] ?: throw CallException(Err.PLUGIN_EXCEPTION, "Dokumen tidak dikenal / sudah ditutup")
        val selector = args.getString(1)
        val future = selectorPool.submit(Callable {
            val out = JSONArray()
            for (el in doc.select(selector)) {
                val attrs = JSONObject()
                for (attr in el.attributes()) attrs.put(attr.key, attr.value)
                out.put(JSONObject().put("text", el.text()).put("html", el.html()).put("attrs", attrs))
            }
            out
        })
        return try {
            future.get(3, TimeUnit.SECONDS)
        } catch (e: java.util.concurrent.TimeoutException) {
            future.cancel(true)
            throw CallException(Err.PLUGIN_EXCEPTION, "Selektor CSS melewati batas waktu host-side (A8)")
        }
    }

    // ------------------------------------------------------------- jaringan
    /** Rewriter fixture: pola sama dengan ExtManager — URL http/https ke host
     *  mana pun (selain host fixture) dipetakan ke <base>/<scope><path><query>. */
    private fun fixtureRewrite(s: JsSession, url: String): String? {
        if (s.entry.fixtureBase.isEmpty()) return null
        return try {
            val u = URI(url)
            val scheme = u.scheme?.lowercase()
            if ((scheme == "http" || scheme == "https") && u.host != null && !u.host.equals(FIXTURE_HOST, true)) {
                val path = u.rawPath ?: ""
                val q = if (u.rawQuery != null) "?${u.rawQuery}" else ""
                s.fixtureUsed = true
                "${s.entry.fixtureBase}/${s.entry.fixtureScope}$path$q"
            } else null
        } catch (e: Exception) { null }
    }

    private fun isAllowed(s: JsSession, host: String): Boolean =
        s.entry.networkAllowlist.any { it.equals(host, true) || host.endsWith(".$it", true) }

    /** Penolakan target privat/loopback/link-local (anti-SSRF per hop).
     *  Pengecualian: FIXTURE_HOST (alias emulator ke mesin host uji sendiri). */
    private fun requirePublicTarget(host: String) {
        if (host.equals(FIXTURE_HOST, true)) return
        val addrs = try { InetAddress.getAllByName(host).toList() } catch (e: Exception) {
            throw CallException(Err.NETWORK_ERROR, "Resolusi DNS gagal untuk $host")
        }
        for (a in addrs) {
            if (a.isLoopbackAddress || a.isLinkLocalAddress || a.isSiteLocalAddress || a.isMulticastAddress)
                throw CallException(Err.NETWORK_BLOCKED, "Target jaringan privat/loopback ditolak (anti-SSRF): $host -> ${a.hostAddress}")
        }
    }

    private fun doHttp(s: JsSession, method: String, args: JSONArray): Any {
        var url = args.getString(0)
        var bodyStr: String? = if (method == "POST") (if (args.isNull(1)) null else args.optString(1)) else null
        val opts = if (method == "POST") args.optJSONObject(2) else args.optJSONObject(1)
        val scriptHeaders = mutableMapOf<String, String>()
        opts?.optJSONObject("headers")?.let { h ->
            val keys = h.keys()
            while (keys.hasNext()) { val k = keys.next(); scriptHeaders[k] = h.optString(k) }
        }
        var curMethod = method
        var redirects = 0
        while (true) {
            s.requestCount++
            if (s.requestCount > MAX_REQUESTS_PER_CALL)
                throw CallException(Err.JS_QUOTA, "Batas $MAX_REQUESTS_PER_CALL permintaan per panggilan terlampaui")
            val rewritten = fixtureRewrite(s, url)
            val target: String
            if (rewritten != null) {
                target = rewritten
            } else {
                val u = try { URI(url) } catch (e: Exception) { throw CallException(Err.NETWORK_BLOCKED, "URL tidak sah: $url") }
                val scheme = u.scheme?.lowercase()
                if (scheme != "http" && scheme != "https")
                    throw CallException(Err.NETWORK_BLOCKED, "Skema ditolak (hanya http/https): $url")
                val host = u.host ?: throw CallException(Err.NETWORK_BLOCKED, "URL tanpa host: $url")
                if (!isAllowed(s, host))
                    throw CallException(Err.NETWORK_BLOCKED, "Host tidak ada di allowlist provider ${s.entry.id}: $host")
                requirePublicTarget(host)
                target = url
            }
            val targetHost = try { URI(target).host ?: "" } catch (e: Exception) { "" }
            val reqBuilder = Request.Builder().url(target)
            var hasUA = false
            for ((k, v) in scriptHeaders) {
                val lk = k.lowercase()
                if (lk == "host" || lk == "content-length" || lk == "connection" || lk == "transfer-encoding") continue
                if (lk == "user-agent") hasUA = true
                reqBuilder.header(k, v)
            }
            if (!hasUA) reqBuilder.header("User-Agent", COMPANION_UA)
            synchronized(cookieJars) {
                val jar = cookieJars[s.entry.id]?.get(targetHost)
                if (!jar.isNullOrEmpty() && !scriptHeaders.keys.any { it.equals("Cookie", true) }) {
                    reqBuilder.header("Cookie", jar.entries.joinToString("; ") { "${it.key}=${it.value}" })
                }
            }
            if (curMethod == "POST") {
                val ct = scriptHeaders.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value
                    ?: "text/plain; charset=utf-8"
                reqBuilder.post((bodyStr ?: "").toRequestBody(ct.toMediaTypeOrNull()))
            }
            val resp = try {
                httpClient.newCall(reqBuilder.build()).execute()
            } catch (e: java.io.IOException) {
                throw CallException(Err.NETWORK_ERROR, "Jaringan gagal: ${e.javaClass.simpleName}: ${e.message}")
            }
            resp.use { r ->
                // Cookie: simpan per (provider, host target)
                val setCookies = r.headers("Set-Cookie")
                if (setCookies.isNotEmpty()) synchronized(cookieJars) {
                    val jar = cookieJars.getOrPut(s.entry.id) { mutableMapOf() }
                        .getOrPut(targetHost) { mutableMapOf() }
                    for (sc in setCookies) {
                        val pair = sc.substringBefore(';').split('=', limit = 2)
                        if (pair.size == 2) jar[pair[0].trim()] = pair[1].trim()
                    }
                }
                val location = r.header("Location")
                if (r.code in setOf(301, 302, 303, 307, 308) && location != null && redirects < 5) {
                    redirects++
                    url = try { URI(target).resolve(location).toString() } catch (e: Exception) { location }
                    if (r.code == 303 || ((r.code == 301 || r.code == 302) && curMethod == "POST")) { curMethod = "GET"; bodyStr = null }
                    return@use Unit // lanjut loop di bawah (ditangani flag)
                }
                val bytes = readCapped(r)
                val text = String(bytes, charsetFrom(r.header("Content-Type")))
                val headersJson = JSONObject()
                for (name in r.headers.names()) headersJson.put(name.lowercase(), r.headers(name).joinToString(","))
                val jsonParsed = try { if (text.trimStart().startsWith("{")) JSONObject(text) else if (text.trimStart().startsWith("[")) JSONArray(text) else JSONObject.NULL } catch (e: Exception) { JSONObject.NULL }
                return JSONObject().put("status", r.code).put("headers", headersJson).put("text", text).put("json", jsonParsed)
            }
            // sampai sini hanya bila redirect diikuti; loop berlanjut
        }
    }

    private fun readCapped(r: okhttp3.Response): ByteArray {
        val body = r.body ?: return ByteArray(0)
        val src = body.source()
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = src.read(buf)
            if (n < 0) break
            total += n
            if (total > MAX_RESPONSE_BYTES)
                throw CallException(Err.RESPONSE_TOO_LARGE, "Respons melebihi batas 5 MB")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun charsetFrom(contentType: String?): java.nio.charset.Charset {
        val cs = contentType?.split(';')?.map { it.trim() }?.firstOrNull { it.startsWith("charset=", true) }
            ?.substringAfter('=')?.trim('"')
        return try { if (cs != null) java.nio.charset.Charset.forName(cs) else Charsets.UTF_8 } catch (e: Exception) { Charsets.UTF_8 }
    }
}
