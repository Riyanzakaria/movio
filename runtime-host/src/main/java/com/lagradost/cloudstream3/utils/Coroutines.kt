package com.lagradost.cloudstream3.utils

import android.os.Handler
import android.os.Looper
import com.lagradost.cloudstream3.CallContext
import kotlinx.coroutines.*
import java.util.Collections

/** Compatibility layer: meniru utils.Coroutines upstream di atas kotlinx-coroutines + Handler UI Android.
 *  Sejak konkurensi :ext, konteks panggilan (sesi + fixture, thread-local) dibawa
 *  menyeberang setiap hop dispatcher lewat CallContext — tanpa itu, pekerjaan yang
 *  pindah thread kehilangan sesi providernya dan gerbang jaringan fail-closed. */
object Coroutines {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainDispatcher = object : CoroutineDispatcher() {
        override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) {
            if (Looper.myLooper() == Looper.getMainLooper()) block.run() else mainHandler.post(block)
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun <T> T.main(work: suspend ((T) -> Unit)): Job {
        val snap = CallContext.snapshot()
        return scope.launch(mainDispatcher) {
            CallContext.restore(snap)
            try { work(this@main) } finally { CallContext.clear() }
        }
    }

    fun <T> T.ioSafe(work: suspend CoroutineScope.(T) -> Unit): Job {
        val snap = CallContext.snapshot()
        return scope.launch(Dispatchers.Default) {
            CallContext.restore(snap)
            try { work(this@ioSafe) } finally { CallContext.clear() }
        }
    }

    suspend fun <T, V> V.ioWorkSafe(work: suspend CoroutineScope.(V) -> T): T? {
        val snap = CallContext.snapshot()
        return try {
            withContext(Dispatchers.Default) {
                CallContext.restore(snap)
                try { work(this@ioWorkSafe) } finally { CallContext.clear() }
            }
        } catch (e: Exception) { null }
    }

    suspend fun <T, V> V.ioWork(work: suspend CoroutineScope.(V) -> T): T {
        val snap = CallContext.snapshot()
        return withContext(Dispatchers.Default) {
            CallContext.restore(snap)
            try { work(this@ioWork) } finally { CallContext.clear() }
        }
    }

    suspend fun <T, V> V.mainWork(work: suspend CoroutineScope.(V) -> T): T {
        val snap = CallContext.snapshot()
        return withContext(mainDispatcher) {
            CallContext.restore(snap)
            try { work(this@mainWork) } finally { CallContext.clear() }
        }
    }

    fun runOnMainThread(work: (() -> Unit)) {
        if (Looper.myLooper() == Looper.getMainLooper()) work() else mainHandler.post(work)
    }

    fun <T> atomicListOf(vararg items: T): MutableList<T> =
        Collections.synchronizedList(mutableListOf(*items))

    fun <T> threadSafeListOf(vararg items: T): MutableList<T> = atomicListOf(*items)
}
