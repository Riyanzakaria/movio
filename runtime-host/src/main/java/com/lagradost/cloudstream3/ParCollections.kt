package com.lagradost.cloudstream3

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking

/** Padanan ParCollections di library resmi: pemetaan koleksi secara konkuren (coroutines). */
@Throws(kotlin.coroutines.cancellation.CancellationException::class)
suspend fun <A, B> List<A>.amap(f: suspend (A) -> B): List<B> = coroutineScope {
    map { async { f(it) } }.awaitAll()
}

@Throws(kotlin.coroutines.cancellation.CancellationException::class)
suspend fun <A, B> List<A>.amapIndexed(f: suspend (Int, A) -> B): List<B> = coroutineScope {
    mapIndexed { idx, a -> async { f(idx, a) } }.awaitAll()
}

@Throws(kotlin.coroutines.cancellation.CancellationException::class)
suspend fun <K, V, R> Map<out K, V>.amap(f: suspend (Map.Entry<K, V>) -> R): List<R> = coroutineScope {
    map { async { f(it) } }.awaitAll()
}

@Throws(kotlin.coroutines.cancellation.CancellationException::class)
suspend fun <A, B> Collection<A>.cmap(f: suspend (A) -> B): List<B> = coroutineScope {
    map { async { f(it) } }.awaitAll()
}

@Throws(kotlin.coroutines.cancellation.CancellationException::class)
fun <A, B> List<A>.apmap(f: suspend (A) -> B): List<B> = runBlocking { amap(f) }

@Throws(kotlin.coroutines.cancellation.CancellationException::class)
suspend fun <R> runAllAsync(vararg jobs: suspend () -> R): List<R> = coroutineScope {
    jobs.map { async { it() } }.awaitAll()
}
