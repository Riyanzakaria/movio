package com.lagradost.api

/** Fasade log host (padanan com.lagradost.api.Log di CloudStream). Menulis ke logcat Android. */
object Log {
    fun d(tag: String, msg: String) { android.util.Log.d(tag, msg) }
    fun i(tag: String, msg: String) { android.util.Log.i(tag, msg) }
    fun w(tag: String, msg: String) { android.util.Log.w(tag, msg) }
    fun e(tag: String, msg: String) { android.util.Log.e(tag, msg) }
    fun d(tag: String, msg: String, tr: Throwable?) { android.util.Log.d(tag, msg, tr) }
    fun i(tag: String, msg: String, tr: Throwable?) { android.util.Log.i(tag, msg, tr) }
    fun w(tag: String, msg: String, tr: Throwable?) { android.util.Log.w(tag, msg, tr) }
    fun e(tag: String, msg: String, tr: Throwable?) { android.util.Log.e(tag, msg, tr) }
}
