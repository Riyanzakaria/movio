package com.lagradost.cloudstream3.utils

/** Jarak Levenshtein + rasio kemiripan (dipakai Page.sort SyncAPI). */
object Levenshtein {
    fun distance(a: String, b: String): Int {
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev; prev = cur; cur = tmp
        }
        return prev[b.length]
    }

    /** Rasio kemiripan 0..100 (pendekatan substring parsial dari pustaka resmi). */
    fun partialRatio(a: String, b: String): Int {
        if (a.isEmpty() || b.isEmpty()) return 0
        val (shorter, longer) = if (a.length <= b.length) a to b else b to a
        var best = 0
        for (i in 0..(longer.length - shorter.length)) {
            val window = longer.substring(i, i + shorter.length)
            val d = distance(shorter, window)
            val ratio = ((1.0 - d.toDouble() / shorter.length) * 100).toInt()
            if (ratio > best) best = ratio
        }
        return best
    }
}
