package id.streamingmodular.companion

/** Binding JNI tipis ke QuickJS (quickjs-ng 0.18.0, libmoviojs.so).
 *  Semua fungsi eval/call mengembalikan amplop JSON string:
 *  {"ok":true,...} | {"ok":false,"code":..,"message":..}. */
object JsNative {
    @Volatile var available: Boolean = false
        private set

    init {
        available = try {
            System.loadLibrary("moviojs")
            true
        } catch (t: Throwable) {
            false
        }
    }

    external fun nativeCreate(bridge: JsHostBridge): Long
    external fun nativeDestroy(handle: Long)
    external fun nativeSetDeadline(handle: Long, msFromNow: Long)
    external fun nativeEval(handle: Long, code: String): String
    external fun nativeEvalBytecode(handle: Long, bytecode: ByteArray): String
    external fun nativeCompile(code: String): ByteArray?
    external fun nativeCompileError(): String
    external fun nativeGetMeta(handle: Long): String
    external fun nativeCall(handle: Long, fnName: String, argsJson: String): String
    external fun nativeGlobals(handle: Long): String
}

/** Target callback JNI dari C: satu-satunya pintu kapabilitas host untuk JS.
 *  Kontrak: hostCall(name, argsJson) -> {"ok":true,"value":<json>} |
 *  {"ok":false,"code":..,"message":..}. Diimplementasikan JsManager. */
class JsHostBridge(private val manager: JsManager) {
    fun hostCall(name: String, argsJson: String): String = manager.hostCall(name, argsJson)
}
