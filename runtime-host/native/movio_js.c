/* movio_js.c — Binding JNI tipis QuickJS (quickjs-ng 0.18.0, amalgam) untuk
 * bridge JS companion Movio (desain: docs/30; implementasi: docs/33).
 *
 * Prinsip (deny-by-default): konteks QuickJS polos TIDAK membawa modul
 * std/os (quickjs-libc tidak pernah diinisialisasi di sini). Satu-satunya
 * global yang ditambahkan host adalah daftar kapabilitas dok. 30 §2.2:
 *   registerProvider, http.get/post, html.parse (+doc.select),
 *   storage.get/set, unpackPacked, crypto.md5/sha1/sha256,
 *   console.log, btoa, atob.
 * Semua fungsi host adalah trampolin ke satu callback Kotlin
 * (JsHostBridge.hostCall(name, argsJson) -> resultJson) yang menegakkan
 * gerbang (NetworkGate, kuota, storage, jsoup host-side). Argumen & hasil
 * menyeberang sebagai salinan data polos (JSON) — tidak ada handle objek
 * hidup yang diserahkan ke Java, dan sebaliknya.
 *
 * Budget: JS_SetMemoryLimit 64 MB; interrupt handler menegakkan deadline
 * wall-clock (sticky: setelah lewat deadline semua eksekusi terus diaborsi)
 * + plafon hitungan interrupt sebagai budget instruksi kasar.
 */
#include <jni.h>
#include <string.h>
#include <stdlib.h>
#include <time.h>
#include "quickjs.h"

#define MEM_LIMIT_BYTES (64u * 1024u * 1024u)
/* Batas tumpukan C yang boleh dipakai rekursi JS. Tanpa batas ini,
 * rekursi JS yang dalam menghabiskan tumpukan utas Android sampai
 * proses mati (SIGSEGV) alih-alih melempar RangeError yang bisa
 * ditangkap. 256 KB jauh di bawah tumpukan utas terkecil Android,
 * tetapi masih memberi ruang ribuan frame JS yang sah. */
#define STACK_LIMIT_BYTES (256u * 1024u)
#define INTERRUPT_BUDGET 60000000L /* ~50 jt skala upstream JsInterpreter */

typedef struct {
    JSRuntime *rt;
    JSContext *ctx;
    JSValue provider;      /* objek hasil registerProvider (JS_DupValue) */
    int has_provider;
    volatile int64_t deadline_ms; /* 0 = nonaktif */
    volatile int timed_out;
    volatile long interrupt_count;
    JNIEnv *env;           /* valid selama panggilan JNI luar berlangsung */
    jobject bridge;        /* global ref ke JsHostBridge Kotlin */
    jmethodID host_call;   /* String hostCall(String, String) */
} JsCtx;

static int64_t now_ms(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (int64_t)ts.tv_sec * 1000 + ts.tv_nsec / 1000000;
}

static int interrupt_cb(JSContext *ctx, void *opaque) {
    (void)ctx;
    JsCtx *c = (JsCtx *)opaque;
    if (c->timed_out) return 1;
    if (++c->interrupt_count > INTERRUPT_BUDGET) { c->timed_out = 1; return 1; }
    if (c->deadline_ms > 0 && now_ms() > c->deadline_ms) { c->timed_out = 1; return 1; }
    return 0;
}

/* ---------- util JSON string escaping (untuk amplop hasil ke Kotlin) ------ */
typedef struct { char *buf; size_t len, cap; } StrBuf;
static void sb_put(StrBuf *s, const char *t) {
    size_t n = strlen(t);
    if (s->len + n + 1 > s->cap) {
        s->cap = (s->len + n + 1) * 2 + 64;
        s->buf = realloc(s->buf, s->cap);
    }
    memcpy(s->buf + s->len, t, n); s->len += n; s->buf[s->len] = 0;
}
static void sb_put_escaped(StrBuf *s, const char *t) {
    sb_put(s, "\"");
    for (const char *p = t; *p; p++) {
        unsigned char ch = (unsigned char)*p;
        char tmp[8];
        switch (ch) {
            case '"': sb_put(s, "\\\""); break;
            case '\\': sb_put(s, "\\\\"); break;
            case '\n': sb_put(s, "\\n"); break;
            case '\r': sb_put(s, "\\r"); break;
            case '\t': sb_put(s, "\\t"); break;
            default:
                if (ch < 0x20) { snprintf(tmp, sizeof tmp, "\\u%04x", ch); sb_put(s, tmp); }
                else { tmp[0] = (char)ch; tmp[1] = 0; sb_put(s, tmp); }
        }
    }
    sb_put(s, "\"");
}

/* Amplop error: {"ok":false,"code":..,"message":..,"name":..} dari nilai exception JS. */
static char *error_envelope(JsCtx *c, JSValue exc) {
    const char *msg = "", *name = "", *code = NULL;
    const char *m = NULL, *n = NULL, *cd = NULL;
    if (JS_IsObject(exc)) {
        JSValue v;
        v = JS_GetPropertyStr(c->ctx, exc, "message");
        if (JS_IsString(v)) m = JS_ToCString(c->ctx, v);
        JS_FreeValue(c->ctx, v);
        v = JS_GetPropertyStr(c->ctx, exc, "name");
        if (JS_IsString(v)) n = JS_ToCString(c->ctx, v);
        JS_FreeValue(c->ctx, v);
        v = JS_GetPropertyStr(c->ctx, exc, "code");
        if (JS_IsString(v)) cd = JS_ToCString(c->ctx, v);
        JS_FreeValue(c->ctx, v);
    } else {
        m = JS_ToCString(c->ctx, exc);
    }
    if (m) msg = m;
    if (n) name = n;
    code = cd;
    const char *final_code;
    if (c->timed_out) final_code = "JS_TIMEOUT";
    else if (strstr(msg, "out of memory") != NULL || strstr(msg, "string too long") != NULL) final_code = "JS_OOM";
    else if (code && *code) final_code = code;
    else final_code = "PLUGIN_EXCEPTION";
    StrBuf s = {0};
    sb_put(&s, "{\"ok\":false,\"code\":");
    sb_put_escaped(&s, final_code);
    sb_put(&s, ",\"message\":");
    sb_put_escaped(&s, msg);
    sb_put(&s, ",\"name\":");
    sb_put_escaped(&s, name);
    sb_put(&s, "}");
    if (m) JS_FreeCString(c->ctx, m);
    if (n) JS_FreeCString(c->ctx, n);
    if (cd) JS_FreeCString(c->ctx, cd);
    return s.buf;
}

static char *exception_envelope(JsCtx *c) {
    JSValue exc = JS_GetException(c->ctx);
    char *out = error_envelope(c, exc);
    JS_FreeValue(c->ctx, exc);
    return out;
}

/* ---------- callback host (Kotlin) --------------------------------------- */
/* Memanggil JsHostBridge.hostCall(name, argsJson). Hasil Java:
 * {"ok":true,"value":<json>} | {"ok":false,"code":..,"message":..}.
 * Mengembalikan JSValue hasil, atau JS_EXCEPTION dengan properti code. */
static JSValue call_host(JsCtx *c, const char *name, const char *args_json) {
    JNIEnv *env = c->env;
    jstring jname = (*env)->NewStringUTF(env, name);
    jstring jargs = (*env)->NewStringUTF(env, args_json);
    jstring jres = (jstring)(*env)->CallObjectMethod(env, c->bridge, c->host_call, jname, jargs);
    (*env)->DeleteLocalRef(env, jname);
    (*env)->DeleteLocalRef(env, jargs);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        return JS_ThrowInternalError(c->ctx, "host bridge error: %s", name);
    }
    if (!jres) return JS_ThrowInternalError(c->ctx, "host bridge null: %s", name);
    const char *res = (*env)->GetStringUTFChars(env, jres, NULL);
    JSValue parsed = JS_ParseJSON(c->ctx, res, strlen(res), "<host>");
    (*env)->ReleaseStringUTFChars(env, jres, res);
    (*env)->DeleteLocalRef(env, jres);
    if (JS_IsException(parsed)) return parsed;
    JSValue okv = JS_GetPropertyStr(c->ctx, parsed, "ok");
    int ok = JS_ToBool(c->ctx, okv);
    JS_FreeValue(c->ctx, okv);
    if (ok) {
        JSValue v = JS_GetPropertyStr(c->ctx, parsed, "value");
        JS_FreeValue(c->ctx, parsed);
        return v;
    }
    JSValue mv = JS_GetPropertyStr(c->ctx, parsed, "message");
    JSValue cv = JS_GetPropertyStr(c->ctx, parsed, "code");
    const char *ms = JS_IsString(mv) ? JS_ToCString(c->ctx, mv) : "host error";
    const char *cs = JS_IsString(cv) ? JS_ToCString(c->ctx, cv) : "PLUGIN_EXCEPTION";
    JSValue err = JS_NewError(c->ctx);
    JS_DefinePropertyValueStr(c->ctx, err, "message", JS_NewString(c->ctx, ms ? ms : "host error"), JS_PROP_C_W_E);
    JS_DefinePropertyValueStr(c->ctx, err, "code", JS_NewString(c->ctx, cs ? cs : "PLUGIN_EXCEPTION"), JS_PROP_C_W_E);
    if (ms) JS_FreeCString(c->ctx, ms);
    if (cs) JS_FreeCString(c->ctx, cs);
    JS_FreeValue(c->ctx, mv);
    JS_FreeValue(c->ctx, cv);
    JS_FreeValue(c->ctx, parsed);
    return JS_Throw(c->ctx, err);
}

/* Stringify sebuah JSValue ke JSON (dipakai mengubah argumen fungsi host). */
static char *stringify(JsCtx *c, JSValue v) {
    JSValue s = JS_JSONStringify(c->ctx, v, JS_UNDEFINED, JS_UNDEFINED);
    if (JS_IsException(s)) return NULL;
    if (JS_IsUndefined(s)) { JS_FreeValue(c->ctx, s); return strdup("null"); }
    const char *cs = JS_ToCString(c->ctx, s);
    char *out = cs ? strdup(cs) : NULL;
    if (cs) JS_FreeCString(c->ctx, cs);
    JS_FreeValue(c->ctx, s);
    return out;
}

/* Trampolin umum: rakit args JSON dari argv lalu panggil host. */
static JSValue host_trampoline(JsCtx *c, const char *host_name, int argc, JSValueConst *argv, int skip) {
    JSValue arr = JS_NewArray(c->ctx);
    for (int i = skip; i < argc; i++) {
        JS_SetPropertyUint32(c->ctx, arr, (uint32_t)(i - skip), JS_DupValue(c->ctx, argv[i]));
    }
    char *args = stringify(c, arr);
    JS_FreeValue(c->ctx, arr);
    if (!args) return JS_EXCEPTION;
    JSValue r = call_host(c, host_name, args);
    free(args);
    return r;
}

enum {
    M_REGISTER = 1, M_HTTP_GET, M_HTTP_POST, M_HTML_PARSE, M_HTML_SELECT,
    M_STORAGE_GET, M_STORAGE_SET, M_UNPACK, M_MD5, M_SHA1, M_SHA256,
    M_LOG, M_BTOA, M_ATOB
};

static JSValue js_host_fn(JSContext *ctx, JSValueConst this_val, int argc, JSValueConst *argv, int magic) {
    JsCtx *c = (JsCtx *)JS_GetContextOpaque(ctx);
    switch (magic) {
        case M_REGISTER: {
            if (argc < 1 || !JS_IsObject(argv[0])) return JS_ThrowTypeError(ctx, "registerProvider(objek) wajib");
            if (c->has_provider) JS_FreeValue(ctx, c->provider);
            c->provider = JS_DupValue(ctx, argv[0]);
            c->has_provider = 1;
            return JS_UNDEFINED;
        }
        case M_HTTP_GET:  return host_trampoline(c, "http.get", argc, argv, 0);
        case M_HTTP_POST: return host_trampoline(c, "http.post", argc, argv, 0);
        case M_HTML_PARSE: {
            JSValue r = host_trampoline(c, "html.parse", argc, argv, 0);
            if (JS_IsException(r)) return r;
            /* r = {"docId": "..."} -> bangun objek doc dengan metode select */
            JSValue idv = JS_GetPropertyStr(ctx, r, "docId");
            JS_FreeValue(ctx, r);
            JSValue doc = JS_NewObject(ctx);
            JS_DefinePropertyValueStr(ctx, doc, "__docId", idv, JS_PROP_WRITABLE | JS_PROP_CONFIGURABLE);
            JSValue sel = JS_NewCFunctionMagic(ctx, js_host_fn, "select", 1, JS_CFUNC_generic_magic, M_HTML_SELECT);
            JS_DefinePropertyValueStr(ctx, doc, "select", sel, JS_PROP_C_W_E);
            return doc;
        }
        case M_HTML_SELECT: {
            JSValue idv = JS_GetPropertyStr(ctx, this_val, "__docId");
            JSValue arr = JS_NewArray(ctx);
            JS_SetPropertyUint32(ctx, arr, 0, idv);
            for (int i = 0; i < argc; i++) JS_SetPropertyUint32(ctx, arr, (uint32_t)(i + 1), JS_DupValue(ctx, argv[i]));
            char *args = stringify(c, arr);
            JS_FreeValue(ctx, arr);
            if (!args) return JS_EXCEPTION;
            JSValue r = call_host(c, "html.select", args);
            free(args);
            return r;
        }
        case M_STORAGE_GET: return host_trampoline(c, "storage.get", argc, argv, 0);
        case M_STORAGE_SET: return host_trampoline(c, "storage.set", argc, argv, 0);
        case M_UNPACK:      return host_trampoline(c, "unpackPacked", argc, argv, 0);
        case M_MD5:         return host_trampoline(c, "crypto.md5", argc, argv, 0);
        case M_SHA1:        return host_trampoline(c, "crypto.sha1", argc, argv, 0);
        case M_SHA256:      return host_trampoline(c, "crypto.sha256", argc, argv, 0);
        case M_LOG: {
            /* gabung argumen menjadi satu baris; kuota ditegakkan sisi Kotlin */
            StrBuf s = {0};
            sb_put(&s, "[");
            for (int i = 0; i < argc; i++) {
                if (i) sb_put(&s, ",");
                if (JS_IsString(argv[i])) {
                    const char *cs = JS_ToCString(ctx, argv[i]);
                    sb_put_escaped(&s, cs ? cs : "");
                    if (cs) JS_FreeCString(ctx, cs);
                } else {
                    char *j = stringify(c, argv[i]);
                    sb_put(&s, j ? j : "null");
                    free(j);
                }
            }
            sb_put(&s, "]");
            JSValue r = call_host(c, "console.log", s.buf);
            free(s.buf);
            if (JS_IsException(r)) return r;
            JS_FreeValue(ctx, r);
            return JS_UNDEFINED;
        }
        case M_BTOA: case M_ATOB: {
            if (argc < 1) return JS_ThrowTypeError(ctx, "btoa/atob butuh string");
            const char *in = JS_ToCString(ctx, argv[0]);
            if (!in) return JS_EXCEPTION;
            JSValue r;
            if (magic == M_BTOA) {
                static const char *B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
                size_t n = strlen(in);
                StrBuf s = {0};
                for (size_t i = 0; i < n; i += 3) {
                    unsigned a = (unsigned char)in[i];
                    unsigned b = i + 1 < n ? (unsigned char)in[i + 1] : 0;
                    unsigned d = i + 2 < n ? (unsigned char)in[i + 2] : 0;
                    char tmp[5] = { B64[a >> 2], B64[((a & 3) << 4) | (b >> 4)],
                                    i + 1 < n ? B64[((b & 15) << 2) | (d >> 6)] : '=',
                                    i + 2 < n ? B64[d & 63] : '=', 0 };
                    sb_put(&s, tmp);
                }
                r = JS_NewString(ctx, s.buf ? s.buf : "");
                free(s.buf);
            } else {
                /* atob longgar: lewati non-alfabet b64 */
                StrBuf s = {0};
                int val = 0, bits = 0;
                for (const char *p = in; *p; p++) {
                    char ch = *p;
                    int d;
                    if (ch >= 'A' && ch <= 'Z') d = ch - 'A';
                    else if (ch >= 'a' && ch <= 'z') d = ch - 'a' + 26;
                    else if (ch >= '0' && ch <= '9') d = ch - '0' + 52;
                    else if (ch == '+') d = 62;
                    else if (ch == '/') d = 63;
                    else if (ch == '=') break;
                    else continue;
                    val = (val << 6) | d; bits += 6;
                    if (bits >= 8) { bits -= 8; char tmp[2] = { (char)((val >> bits) & 0xFF), 0 }; sb_put(&s, tmp); }
                }
                r = JS_NewStringLen(ctx, s.buf ? s.buf : "", s.len);
                free(s.buf);
            }
            JS_FreeCString(ctx, in);
            return r;
        }
    }
    return JS_ThrowInternalError(ctx, "fungsi host tidak dikenal: %d", magic);
}

static void set_fn(JSContext *ctx, JSValue obj, const char *name, int magic, int len) {
    JSValue f = JS_NewCFunctionMagic(ctx, js_host_fn, name, len, JS_CFUNC_generic_magic, magic);
    JS_DefinePropertyValueStr(ctx, obj, name, f, JS_PROP_C_W_E);
}

/* ============================ JNI ======================================== */
static jstring make_jstring(JNIEnv *env, char *owned) {
    jstring s = (*env)->NewStringUTF(env, owned ? owned : "");
    free(owned);
    return s;
}

JNIEXPORT jlong JNICALL Java_id_streamingmodular_companion_JsNative_nativeCreate(JNIEnv *env, jobject thiz, jobject bridge) {
    (void)thiz;
    JsCtx *c = (JsCtx *)calloc(1, sizeof(JsCtx));
    c->rt = JS_NewRuntime();
    JS_SetMemoryLimit(c->rt, MEM_LIMIT_BYTES);
    JS_SetMaxStackSize(c->rt, STACK_LIMIT_BYTES);
    JS_SetInterruptHandler(c->rt, interrupt_cb, c);
    c->ctx = JS_NewContext(c->rt);
    JS_SetContextOpaque(c->ctx, c);
    c->env = env;
    c->bridge = (*env)->NewGlobalRef(env, bridge);
    jclass bc = (*env)->GetObjectClass(env, bridge);
    c->host_call = (*env)->GetMethodID(env, bc, "hostCall", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;");
    (*env)->DeleteLocalRef(env, bc);

    JSValue g = JS_GetGlobalObject(c->ctx);
    set_fn(c->ctx, g, "registerProvider", M_REGISTER, 1);
    JSValue http = JS_NewObject(c->ctx);
    set_fn(c->ctx, http, "get", M_HTTP_GET, 2);
    set_fn(c->ctx, http, "post", M_HTTP_POST, 3);
    JS_DefinePropertyValueStr(c->ctx, g, "http", http, JS_PROP_C_W_E);
    JSValue html = JS_NewObject(c->ctx);
    set_fn(c->ctx, html, "parse", M_HTML_PARSE, 1);
    JS_DefinePropertyValueStr(c->ctx, g, "html", html, JS_PROP_C_W_E);
    JSValue storage = JS_NewObject(c->ctx);
    set_fn(c->ctx, storage, "get", M_STORAGE_GET, 1);
    set_fn(c->ctx, storage, "set", M_STORAGE_SET, 2);
    JS_DefinePropertyValueStr(c->ctx, g, "storage", storage, JS_PROP_C_W_E);
    JSValue crypto = JS_NewObject(c->ctx);
    set_fn(c->ctx, crypto, "md5", M_MD5, 1);
    set_fn(c->ctx, crypto, "sha1", M_SHA1, 1);
    set_fn(c->ctx, crypto, "sha256", M_SHA256, 1);
    JS_DefinePropertyValueStr(c->ctx, g, "crypto", crypto, JS_PROP_C_W_E);
    JSValue console = JS_NewObject(c->ctx);
    set_fn(c->ctx, console, "log", M_LOG, 1);
    JS_DefinePropertyValueStr(c->ctx, g, "console", console, JS_PROP_C_W_E);
    set_fn(c->ctx, g, "unpackPacked", M_UNPACK, 1);
    set_fn(c->ctx, g, "btoa", M_BTOA, 1);
    set_fn(c->ctx, g, "atob", M_ATOB, 1);
    /* eval bebas sengaja dicabut (dok. 30 §1.3: bukan kapabilitas v1). */
    JSAtom eval_atom = JS_NewAtom(c->ctx, "eval");
    JS_DeleteProperty(c->ctx, g, eval_atom, 0);
    JS_FreeAtom(c->ctx, eval_atom);
    JS_FreeValue(c->ctx, g);
    return (jlong)(intptr_t)c;
}

JNIEXPORT void JNICALL Java_id_streamingmodular_companion_JsNative_nativeDestroy(JNIEnv *env, jobject thiz, jlong h) {
    (void)thiz;
    JsCtx *c = (JsCtx *)(intptr_t)h;
    if (!c) return;
    if (c->has_provider) JS_FreeValue(c->ctx, c->provider);
    JS_FreeContext(c->ctx);
    JS_FreeRuntime(c->rt);
    if (c->bridge) (*env)->DeleteGlobalRef(env, c->bridge);
    free(c);
}

JNIEXPORT void JNICALL Java_id_streamingmodular_companion_JsNative_nativeSetDeadline(JNIEnv *env, jobject thiz, jlong h, jlong ms_from_now) {
    (void)env; (void)thiz;
    JsCtx *c = (JsCtx *)(intptr_t)h;
    c->interrupt_count = 0;
    c->timed_out = 0;
    c->deadline_ms = ms_from_now > 0 ? now_ms() + ms_from_now : 0;
}

static char *eval_envelope(JsCtx *c, JSValue res) {
    if (JS_IsException(res)) {
        JS_FreeValue(c->ctx, res);
        return exception_envelope(c);
    }
    StrBuf s = {0};
    sb_put(&s, "{\"ok\":true,\"string\":");
    if (JS_IsString(res)) {
        const char *cs = JS_ToCString(c->ctx, res);
        sb_put_escaped(&s, cs ? cs : "");
        if (cs) JS_FreeCString(c->ctx, cs);
    } else sb_put(&s, "null");
    sb_put(&s, "}");
    JS_FreeValue(c->ctx, res);
    return s.buf;
}

JNIEXPORT jstring JNICALL Java_id_streamingmodular_companion_JsNative_nativeEval(JNIEnv *env, jobject thiz, jlong h, jstring code) {
    (void)thiz;
    JsCtx *c = (JsCtx *)(intptr_t)h;
    c->env = env;
    JS_UpdateStackTop(c->rt);
    const char *src = (*env)->GetStringUTFChars(env, code, NULL);
    JSValue res = JS_Eval(c->ctx, src, strlen(src), "<eval>", JS_EVAL_TYPE_GLOBAL);
    (*env)->ReleaseStringUTFChars(env, code, src);
    return make_jstring(env, eval_envelope(c, res));
}

JNIEXPORT jstring JNICALL Java_id_streamingmodular_companion_JsNative_nativeEvalBytecode(JNIEnv *env, jobject thiz, jlong h, jbyteArray bc) {
    (void)thiz;
    JsCtx *c = (JsCtx *)(intptr_t)h;
    c->env = env;
    JS_UpdateStackTop(c->rt);
    jsize n = (*env)->GetArrayLength(env, bc);
    jbyte *bytes = (*env)->GetByteArrayElements(env, bc, NULL);
    JSValue obj = JS_ReadObject(c->ctx, (const uint8_t *)bytes, (size_t)n, JS_READ_OBJ_BYTECODE);
    (*env)->ReleaseByteArrayElements(env, bc, bytes, JNI_ABORT);
    if (JS_IsException(obj)) return make_jstring(env, exception_envelope(c));
    JSValue res = JS_EvalFunction(c->ctx, obj);
    return make_jstring(env, eval_envelope(c, res));
}

static char g_compile_error[512];
JNIEXPORT jbyteArray JNICALL Java_id_streamingmodular_companion_JsNative_nativeCompile(JNIEnv *env, jobject thiz, jstring code) {
    (void)thiz;
    g_compile_error[0] = 0;
    JSRuntime *rt = JS_NewRuntime();
    JS_SetMemoryLimit(rt, MEM_LIMIT_BYTES);
    JS_SetMaxStackSize(rt, STACK_LIMIT_BYTES);
    JS_UpdateStackTop(rt);
    JSContext *ctx = JS_NewContext(rt);
    const char *src = (*env)->GetStringUTFChars(env, code, NULL);
    JSValue fun = JS_Eval(ctx, src, strlen(src), "<provider>", JS_EVAL_TYPE_GLOBAL | JS_EVAL_FLAG_COMPILE_ONLY);
    (*env)->ReleaseStringUTFChars(env, code, src);
    if (JS_IsException(fun)) {
        JSValue exc = JS_GetException(ctx);
        JSValue mv = JS_GetPropertyStr(ctx, exc, "message");
        const char *m = JS_IsString(mv) ? JS_ToCString(ctx, mv) : "compile error";
        snprintf(g_compile_error, sizeof g_compile_error, "%s", m ? m : "compile error");
        if (m) JS_FreeCString(ctx, m);
        JS_FreeValue(ctx, mv);
        JS_FreeValue(ctx, exc);
        JS_FreeValue(ctx, fun);
        JS_FreeContext(ctx);
        JS_FreeRuntime(rt);
        return NULL;
    }
    size_t size = 0;
    uint8_t *buf = JS_WriteObject(ctx, &size, fun, JS_WRITE_OBJ_BYTECODE);
    JS_FreeValue(ctx, fun);
    jbyteArray out = NULL;
    if (buf) {
        out = (*env)->NewByteArray(env, (jsize)size);
        (*env)->SetByteArrayRegion(env, out, 0, (jsize)size, (const jbyte *)buf);
        js_free(ctx, buf); /* buffer JS_WriteObject milik allocator QuickJS — JANGAN free() libc (abort Scudo di Android) */
    }
    JS_FreeContext(ctx);
    JS_FreeRuntime(rt);
    return out;
}

JNIEXPORT jstring JNICALL Java_id_streamingmodular_companion_JsNative_nativeCompileError(JNIEnv *env, jobject thiz) {
    (void)thiz;
    return (*env)->NewStringUTF(env, g_compile_error);
}

JNIEXPORT jstring JNICALL Java_id_streamingmodular_companion_JsNative_nativeGetMeta(JNIEnv *env, jobject thiz, jlong h) {
    (void)thiz;
    JsCtx *c = (JsCtx *)(intptr_t)h;
    c->env = env;
    JSValue g = JS_GetGlobalObject(c->ctx);
    if (!c->has_provider) {
        /* fallback: fungsi kontrak sebagai global + PROVIDER_META opsional */
        JSValue fn = JS_GetPropertyStr(c->ctx, g, "getMainPage");
        if (JS_IsFunction(c->ctx, fn)) {
            JSValue meta = JS_GetPropertyStr(c->ctx, g, "PROVIDER_META");
            if (JS_IsObject(meta)) { c->provider = meta; }
            else { c->provider = JS_DupValue(c->ctx, g); }
            c->has_provider = 1;
        }
        JS_FreeValue(c->ctx, fn);
    }
    if (!c->has_provider) {
        JS_FreeValue(c->ctx, g);
        return (*env)->NewStringUTF(env, "{\"registered\":false}");
    }
    JSValue p = c->provider;
    StrBuf s = {0};
    sb_put(&s, "{\"registered\":true");
    const char *fields[] = {"name", "mainUrl", "lang"};
    for (int i = 0; i < 3; i++) {
        JSValue v = JS_GetPropertyStr(c->ctx, p, fields[i]);
        sb_put(&s, ",");
        sb_put_escaped(&s, fields[i]);
        sb_put(&s, ":");
        if (JS_IsString(v)) { const char *cs = JS_ToCString(c->ctx, v); sb_put_escaped(&s, cs ? cs : ""); if (cs) JS_FreeCString(c->ctx, cs); }
        else sb_put(&s, "null");
        JS_FreeValue(c->ctx, v);
    }
    const char *fns[] = {"getMainPage", "search", "load", "loadLinks"};
    for (int i = 0; i < 4; i++) {
        JSValue v = JS_GetPropertyStr(c->ctx, p, fns[i]);
        sb_put(&s, ",\"has_");
        sb_put(&s, fns[i]);
        sb_put(&s, "\":");
        sb_put(&s, JS_IsFunction(c->ctx, v) ? "true" : "false");
        JS_FreeValue(c->ctx, v);
    }
    JSValue hb = JS_GetPropertyStr(c->ctx, p, "hasMainPage");
    sb_put(&s, ",\"hasMainPage\":");
    sb_put(&s, JS_ToBool(c->ctx, hb) ? "true" : "false");
    JS_FreeValue(c->ctx, hb);
    JSValue st = JS_GetPropertyStr(c->ctx, p, "supportedTypes");
    char *stj = JS_IsArray(st) ? stringify(c, st) : NULL;
    sb_put(&s, ",\"supportedTypes\":");
    sb_put(&s, stj ? stj : "[]");
    free(stj);
    JS_FreeValue(c->ctx, st);
    JSValue mp = JS_GetPropertyStr(c->ctx, p, "mainPage");
    char *mpj = (JS_IsArray(mp) || JS_IsObject(mp)) ? stringify(c, mp) : NULL;
    sb_put(&s, ",\"mainPage\":");
    sb_put(&s, mpj ? mpj : "null");
    free(mpj);
    JS_FreeValue(c->ctx, mp);
    sb_put(&s, "}");
    JS_FreeValue(c->ctx, g);
    return make_jstring(env, s.buf);
}

JNIEXPORT jstring JNICALL Java_id_streamingmodular_companion_JsNative_nativeCall(JNIEnv *env, jobject thiz, jlong h, jstring fn_name, jstring args_json) {
    (void)thiz;
    JsCtx *c = (JsCtx *)(intptr_t)h;
    c->env = env;
    JS_UpdateStackTop(c->rt);
    if (!c->has_provider) return (*env)->NewStringUTF(env, "{\"ok\":false,\"code\":\"NO_PROVIDER_REGISTERED\",\"message\":\"provider belum teregistrasi\"}");
    const char *fname = (*env)->GetStringUTFChars(env, fn_name, NULL);
    JSValue fn = JS_GetPropertyStr(c->ctx, c->provider, fname);
    (*env)->ReleaseStringUTFChars(env, fn_name, fname);
    if (!JS_IsFunction(c->ctx, fn)) {
        JS_FreeValue(c->ctx, fn);
        return (*env)->NewStringUTF(env, "{\"ok\":false,\"code\":\"METHOD_NOT_SUPPORTED\",\"message\":\"fungsi kontrak tidak ada\"}");
    }
    const char *aj = (*env)->GetStringUTFChars(env, args_json, NULL);
    JSValue arr = JS_ParseJSON(c->ctx, aj, strlen(aj), "<args>");
    (*env)->ReleaseStringUTFChars(env, args_json, aj);
    if (JS_IsException(arr)) { JS_FreeValue(c->ctx, fn); return make_jstring(env, exception_envelope(c)); }
    int64_t argc64 = 0;
    JSValue lv = JS_GetPropertyStr(c->ctx, arr, "length");
    JS_ToInt64(c->ctx, &argc64, lv);
    JS_FreeValue(c->ctx, lv);
    int argc = (int)argc64;
    JSValue *argv = (JSValue *)malloc(sizeof(JSValue) * (argc > 0 ? argc : 1));
    for (int i = 0; i < argc; i++) argv[i] = JS_GetPropertyUint32(c->ctx, arr, (uint32_t)i);
    JSValue res = JS_Call(c->ctx, fn, c->provider, argc, argv);
    for (int i = 0; i < argc; i++) JS_FreeValue(c->ctx, argv[i]);
    free(argv);
    JS_FreeValue(c->ctx, arr);
    JS_FreeValue(c->ctx, fn);
    if (JS_IsException(res)) return make_jstring(env, exception_envelope(c));
    /* Pompa antrean job bila hasil berupa Promise (fungsi async). */
    JSPromiseStateEnum st = JS_PromiseState(c->ctx, res);
    long guard = 0;
    while (st == JS_PROMISE_PENDING && guard++ < 200000) {
        JSContext *pctx = NULL;
        int r = JS_ExecutePendingJob(c->rt, &pctx);
        if (r < 0) {
            JS_FreeValue(c->ctx, res);
            return make_jstring(env, exception_envelope(c));
        }
        if (c->timed_out) break;
        st = JS_PromiseState(c->ctx, res);
    }
    if (st == JS_PROMISE_FULFILLED || st == JS_PROMISE_PENDING) {
        if (st == JS_PROMISE_PENDING) { JS_FreeValue(c->ctx, res); return (*env)->NewStringUTF(env, "{\"ok\":false,\"code\":\"JS_TIMEOUT\",\"message\":\"promise tidak selesai dalam budget\"}"); }
        JSValue v = JS_PromiseResult(c->ctx, res);
        JS_FreeValue(c->ctx, res);
        res = v;
    } else if (st == JS_PROMISE_REJECTED) {
        JSValue v = JS_PromiseResult(c->ctx, res);
        JS_FreeValue(c->ctx, res);
        char *out = error_envelope(c, v);
        JS_FreeValue(c->ctx, v);
        return make_jstring(env, out);
    }
    char *rj = stringify(c, res);
    JS_FreeValue(c->ctx, res);
    if (!rj) return make_jstring(env, exception_envelope(c));
    StrBuf s = {0};
    sb_put(&s, "{\"ok\":true,\"resultJson\":");
    sb_put_escaped(&s, rj);
    sb_put(&s, "}");
    free(rj);
    return make_jstring(env, s.buf);
}

JNIEXPORT jstring JNICALL Java_id_streamingmodular_companion_JsNative_nativeGlobals(JNIEnv *env, jobject thiz, jlong h) {
    (void)thiz;
    JsCtx *c = (JsCtx *)(intptr_t)h;
    c->env = env;
    JSValue g = JS_GetGlobalObject(c->ctx);
    JSPropertyEnum *props = NULL;
    uint32_t len = 0;
    StrBuf s = {0};
    sb_put(&s, "[");
    if (JS_GetOwnPropertyNames(c->ctx, &props, &len, g, JS_GPN_STRING_MASK) == 0) {
        for (uint32_t i = 0; i < len; i++) {
            const char *nm = JS_AtomToCString(c->ctx, props[i].atom);
            if (i) sb_put(&s, ",");
            sb_put_escaped(&s, nm ? nm : "");
            if (nm) JS_FreeCString(c->ctx, nm);
        }
        /* Bebaskan atom + array lewat API QuickJS — free() libc di sini
           memicu abort Scudo "misaligned pointer" (crash :js, tombstone_04). */
        JS_FreePropertyEnum(c->ctx, props, len);
    }
    sb_put(&s, "]");
    JS_FreeValue(c->ctx, g);
    return make_jstring(env, s.buf);
}
