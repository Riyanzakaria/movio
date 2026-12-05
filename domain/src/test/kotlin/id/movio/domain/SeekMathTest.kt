package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekMathTest {

    @Test
    fun fractionNormal() {
        assertEquals(0.5, SeekMath.fraction(30_000, 60_000).toDouble(), 0.0001)
        assertEquals(0.0, SeekMath.fraction(0, 60_000).toDouble(), 0.0001)
        assertEquals(1.0, SeekMath.fraction(60_000, 60_000).toDouble(), 0.0001)
    }

    @Test
    fun fractionUnknownDurationIsZero() {
        assertEquals(0f, SeekMath.fraction(10_000, 0))
        assertEquals(0f, SeekMath.fraction(10_000, -5))
        assertEquals(0f, SeekMath.fraction(0, 0))
    }

    @Test
    fun fractionPositionBeyondDurationClamps() {
        // Mesin putar sesaat melaporkan posisi melewati durasi saat
        // berganti kandidat — bilah tidak boleh menggambar keluar rel.
        assertEquals(1f, SeekMath.fraction(61_000, 60_000))
        assertEquals(0f, SeekMath.fraction(-100, 60_000))
    }

    @Test
    fun positionForRoundTrip() {
        assertEquals(30_000L, SeekMath.positionFor(0.5f, 60_000))
        assertEquals(0L, SeekMath.positionFor(0f, 60_000))
        assertEquals(60_000L, SeekMath.positionFor(1f, 60_000))
    }

    @Test
    fun positionForClampsAndUnknownDuration() {
        assertEquals(60_000L, SeekMath.positionFor(1.4f, 60_000))
        assertEquals(0L, SeekMath.positionFor(-0.2f, 60_000))
        assertEquals(0L, SeekMath.positionFor(0.5f, 0))
    }

    @Test
    fun fractionNeverNaN() {
        val values = listOf(
            SeekMath.fraction(0, 0),
            SeekMath.fraction(1, 0),
            SeekMath.fraction(Long.MAX_VALUE, Long.MAX_VALUE),
        )
        assertTrue(values.none { it.isNaN() })
    }
}
