package id.streamingmodular.companion

/** Pengecualian berkode stabil — satu-satunya bentuk error yang menyeberangi proses :ext → utama → HTTP.
 *  Kode tidak berubah antar versi agar aplikasi utama bisa memetakan ke tampilan yang tepat. */
class CallException(val code: String, message: String) : Exception(message)

object Err {
    const val AUTH = "AUTH"
    const val BAD_REQUEST = "BAD_REQUEST"
    const val PAYLOAD_TOO_LARGE = "PAYLOAD_TOO_LARGE"
    const val SHA_MISMATCH = "SHA_MISMATCH"
    const val BAD_PACKAGE = "BAD_PACKAGE"
    const val SIGNATURE_INVALID = "SIGNATURE_INVALID"
    const val UNTRUSTED = "UNTRUSTED"
    const val DEPENDENCY_UNMET = "DEPENDENCY_UNMET"
    const val PERMISSION_DENIED = "PERMISSION_DENIED"
    const val LOAD_FAILED = "LOAD_FAILED"
    const val NO_PROVIDER = "NO_PROVIDER_REGISTERED"
    const val MISSING_API = "MISSING_API"
    const val PROVIDER_NOT_FOUND = "PROVIDER_NOT_FOUND"
    const val METHOD_NOT_SUPPORTED = "METHOD_NOT_SUPPORTED"
    const val PLUGIN_EXCEPTION = "PLUGIN_EXCEPTION"
    const val NETWORK_BLOCKED = "NETWORK_BLOCKED"
    const val NETWORK_ERROR = "NETWORK_ERROR"
    const val JS_TIMEOUT = "JS_TIMEOUT"
    const val JS_OOM = "JS_OOM"
    const val JS_QUARANTINED = "JS_QUARANTINED"
    const val JS_BRIDGE_DISABLED = "JS_BRIDGE_DISABLED"
    const val JS_QUOTA = "JS_QUOTA"
    const val STORAGE_QUOTA = "STORAGE_QUOTA"
    const val RESPONSE_TOO_LARGE = "RESPONSE_TOO_LARGE"
    const val REPO_KEY_UNKNOWN = "REPO_KEY_UNKNOWN"
    const val QUEUE_SATURATED = "QUEUE_SATURATED"
    const val EXT_TIMEOUT = "EXT_TIMEOUT"
    const val EXT_UNAVAILABLE = "EXT_UNAVAILABLE"
    const val INTERNAL = "INTERNAL"

    fun httpStatus(code: String): Int = when (code) {
        AUTH -> 401
        BAD_REQUEST, METHOD_NOT_SUPPORTED -> 400
        PAYLOAD_TOO_LARGE -> 413
        PROVIDER_NOT_FOUND -> 404
        NETWORK_BLOCKED, PERMISSION_DENIED, UNTRUSTED, JS_BRIDGE_DISABLED, JS_QUARANTINED, REPO_KEY_UNKNOWN -> 403
        QUEUE_SATURATED -> 429
        EXT_TIMEOUT, JS_TIMEOUT -> 504
        INTERNAL -> 500
        else -> 502
    }

    /** Akar pengecualian terdalam (penyebab sebenarnya di balik rantai bungkus coroutine/plugin). */
    fun root(t: Throwable): Throwable = generateSequence(t) { it.cause }.last()

    /** Klasifikasi pengecualian dari kode plugin menjadi kode stabil.
     *  Seluruh rantai sebab diperiksa (bukan hanya akar): mis. ConnectException (IOException)
     *  berakar ErrnoException — tetap harus terbaca NETWORK_ERROR. */
    fun classify(t: Throwable): CallException {
        if (t is CallException) return t
        val chain = generateSequence(t) { it.cause }.toList()
        val r = chain.last()
        val sec = chain.filterIsInstance<SecurityException>().firstOrNull { (it.message ?: "").contains("Jaringan ditolak") }
        if (sec != null) return CallException(NETWORK_BLOCKED, sec.message ?: "Jaringan ditolak allowlist")
        val missing = chain.firstOrNull {
            it is ClassNotFoundException || it is NoClassDefFoundError || it is NoSuchMethodError || it is NoSuchFieldError
        }
        if (missing != null) return CallException(MISSING_API, "Permukaan API host belum mencakup: ${missing.message}")
        val io = chain.filterIsInstance<java.io.IOException>().firstOrNull()
        if (io != null) return CallException(NETWORK_ERROR, "Jaringan gagal: ${io.javaClass.simpleName}: ${io.message}")
        if (r is org.json.JSONException) return CallException(BAD_REQUEST, "Argumen tidak valid: ${r.message}")
        return CallException(PLUGIN_EXCEPTION, "${r.javaClass.simpleName}: ${r.message}")
    }
}
