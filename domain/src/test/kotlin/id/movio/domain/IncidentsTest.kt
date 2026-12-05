package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IncidentsTest {

    @Test
    fun encodeDecodeRoundTrip() {
        val entry = IncidentEntry(
            atMs = 1_700_000_000_000,
            kind = IncidentKind.CRASH,
            title = "Aplikasi berhenti mendadak",
            detail = "RuntimeException: uji\n\tbertab dan \\ miring",
        )
        assertEquals(entry, Incidents.decode(Incidents.encode(entry)))
    }

    @Test
    fun decodeRejectsMalformedLines() {
        assertNull(Incidents.decode(""))
        assertNull(Incidents.decode("bukan\tangka\tCRASH\tx"))
        assertNull(Incidents.decode("123\tJENIS_ASING\tjudul\trinci"))
        assertNull(Incidents.decode("123\tCRASH\thanya-tiga"))
    }

    @Test
    fun decodeAllSkipsBadLinesKeepsGoodOnes() {
        val good = IncidentEntry(5, IncidentKind.RUNTIME_FAILURE, "Judul", "Rinci")
        val text = "sampah tanpa tab\n" + Incidents.encode(good) + "\n\n"
        assertEquals(listOf(good), Incidents.decodeAll(text))
    }

    @Test
    fun trimKeepsNewestHundred() {
        val entries = (1..150).map { IncidentEntry(it.toLong(), IncidentKind.CRASH, "t$it", "") }
        val trimmed = Incidents.trim(entries)
        assertEquals(Incidents.MAX_ENTRIES, trimmed.size)
        assertEquals(51L, trimmed.first().atMs)
        assertEquals(150L, trimmed.last().atMs)
    }

    @Test
    fun capDetailTruncates() {
        val long = "x".repeat(Incidents.MAX_DETAIL_CHARS + 500)
        val capped = Incidents.capDetail(long)
        assertEquals(Incidents.MAX_DETAIL_CHARS + 1, capped.length)
        assertTrue(capped.endsWith("…"))
    }

    @Test
    fun exportTextNewestFirstAndEmpty() {
        val entries = listOf(
            IncidentEntry(100, IncidentKind.DATABASE_RECOVERY, "Lama", "r1"),
            IncidentEntry(200, IncidentKind.CRASH, "Baru", "r2"),
        )
        val text = Incidents.exportText(entries) { "T$it" }
        assertTrue(text.indexOf("Baru") < text.indexOf("Lama"))
        assertTrue(text.contains("Aplikasi berhenti"))
        assertTrue(Incidents.exportText(emptyList()) { "T$it" }.contains("belum ada insiden"))
    }

    @Test
    fun kindLabelsAreIndonesian() {
        for (kind in IncidentKind.entries) {
            assertTrue(Incidents.kindLabel(kind).isNotBlank())
        }
    }
}
