package id.movio.domain

/**
 * Aritmetika bilah seek pemutar: fraksi selalu di dalam [0, 1] dan tidak
 * pernah NaN, apa pun yang dilaporkan mesin putar (durasi belum dikenal
 * = 0 atau negatif; posisi bisa sesaat melewati durasi saat berganti
 * kandidat). UI menggambar persis dari angka ini — fraksi yang bocor
 * keluar rentang adalah batang yang menggambar keluar relnya.
 */
object SeekMath {

    fun fraction(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    /** Posisi tujuan dari fraksi scrub, dibulatkan ke milidetik terdekat. */
    fun positionFor(fraction: Float, durationMs: Long): Long {
        if (durationMs <= 0L) return 0L
        val clamped = fraction.coerceIn(0f, 1f)
        return (clamped * durationMs).toLong().coerceIn(0L, durationMs)
    }
}
