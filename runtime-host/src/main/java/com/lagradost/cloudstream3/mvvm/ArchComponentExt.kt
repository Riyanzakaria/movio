package com.lagradost.cloudstream3.mvvm

import com.lagradost.api.Log

/** Padanan mvvm.ArchComponentExt: pencatatan error plugin tanpa menjatuhkan host. */
fun logError(throwable: Throwable) {
    Log.e("PluginError", throwable.message ?: throwable.toString())
}

/** Menjalankan panggilan API plugin; kegagalan dicatat dan menjadi null (semantik resmi). */
suspend fun <T> safeApiCall(apiCall: suspend () -> T): T? =
    try {
        apiCall()
    } catch (t: Throwable) {
        logError(t)
        null
    }
