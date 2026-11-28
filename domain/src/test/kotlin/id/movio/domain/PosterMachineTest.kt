package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Nilai acuan dihitung dari implementasi asli design/identity/posters.js
 * (Node, 28 Nov 2026) — bukan dari porting ini. Bila satu angka berubah,
 * porting Kotlin menyimpang dari aset identitas.
 */
class PosterMachineTest {

    @Test
    fun kotaTanpaPagiMatchesJsReference() {
        val s = PosterMachine.spec("Kota Tanpa Pagi", "Misteri", 2026)
        assertEquals(513141135L, s.seed)
        assertEquals(3, s.corner)
        assertEquals(10, s.rotationDeg)
        assertEquals(listOf("KOTA TANPA", "PAGI"), s.titleLines)
        assertEquals(PosterMachine.Rgb(97, 108, 121), s.tint)
        assertEquals("#1D2D40", s.paletteTop)
        assertEquals("#0A0E15", s.paletteBottom)
        assertEquals("MISTERI · 2026", s.genreYearLabel)
    }

    @Test
    fun senjaDiPelabuhanMatchesJsReference() {
        val s = PosterMachine.spec("Senja di Pelabuhan", "Drama", 2025)
        assertEquals(438232425L, s.seed)
        assertEquals(1, s.corner)
        assertEquals(-20, s.rotationDeg)
        assertEquals(listOf("SENJA DI", "PELABUHAN"), s.titleLines)
        assertEquals(PosterMachine.Rgb(93, 114, 105), s.tint)
    }

    @Test
    fun robotTerakhirMatchesJsReference() {
        val s = PosterMachine.spec("Robot Terakhir", "Sci-Fi", 2026)
        assertEquals(1481800397L, s.seed)
        assertEquals(1, s.corner)
        assertEquals(-28, s.rotationDeg)
        assertEquals(listOf("ROBOT", "TERAKHIR"), s.titleLines)
        assertEquals(PosterMachine.Rgb(88, 110, 121), s.tint)
    }

    @Test
    fun deterministicAndTitleSensitive() {
        assertEquals(
            PosterMachine.spec("Kota Tanpa Pagi", "Misteri", 2026),
            PosterMachine.spec("Kota Tanpa Pagi", "Misteri", 2026),
        )
        assertNotEquals(
            PosterMachine.fnv1a("Kota Tanpa Pagi"),
            PosterMachine.fnv1a("Kota Tanpa Pagi!"),
        )
    }

    @Test
    fun unknownGenreFallsBackToDramaLikeJs() {
        val s = PosterMachine.spec("Apa Saja", "Dokumenter", 2024)
        assertEquals("#183629", s.paletteTop)
        assertEquals("#081009", s.paletteBottom)
    }
}
