package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DispatchRaceTest {

    private fun link(name: String, url: String) =
        StreamLink(name = name, source = "S", url = url, quality = 0, type = StreamLink.TYPE_VIDEO)

    @Test
    fun `resolusi tautan mendapat anggaran kelas terpanjang`() {
        assertEquals(DispatchBudgets.LINKS_MS, DispatchBudgets.runtimeBudgetMs("loadLinks"))
        assertTrue(DispatchBudgets.runtimeBudgetMs("loadLinks") > DispatchBudgets.runtimeBudgetMs("load"))
        assertTrue(DispatchBudgets.runtimeBudgetMs("load") > DispatchBudgets.runtimeBudgetMs("search"))
    }

    @Test
    fun `panggilan katalog tetap pada anggaran pendek`() {
        assertEquals(DispatchBudgets.CATALOG_MS, DispatchBudgets.runtimeBudgetMs("getMainPage"))
        assertEquals(DispatchBudgets.CATALOG_MS, DispatchBudgets.runtimeBudgetMs("search"))
        assertEquals(DispatchBudgets.CATALOG_MS, DispatchBudgets.runtimeBudgetMs("metode-apa-pun"))
    }

    @Test
    fun `batas baca klien selalu di atas anggaran runtime kelasnya`() {
        for (m in listOf("loadLinks", "load", "getMainPage", "search")) {
            assertTrue(DispatchBudgets.clientReadTimeoutMs(m) > DispatchBudgets.runtimeBudgetMs(m))
        }
        assertEquals(
            DispatchBudgets.LINKS_MS + DispatchBudgets.CLIENT_MARGIN_MS,
            DispatchBudgets.clientReadTimeoutMs("loadLinks"),
        )
    }

    @Test
    fun `pemenang balapan pindah ke depan, urutan lain tidak berubah`() {
        val a = link("a", "https://x.test/a.mp4")
        val b = link("b", "https://x.test/b.mp4")
        val c = link("c", "https://x.test/c.mp4")
        val ordered = LinkRace.order(
            listOf(a, b, c),
            listOf(
                RaceOutcome(a.url, 900),
                RaceOutcome(b.url, 250),
                RaceOutcome(c.url, null),
            ),
        )
        assertEquals(listOf("b", "a", "c"), ordered.map { it.name })
    }

    @Test
    fun `semua peserta gagal membuat urutan asal bertahan`() {
        val a = link("a", "https://x.test/a.mp4")
        val b = link("b", "https://x.test/b.mp4")
        val ordered = LinkRace.order(
            listOf(a, b),
            listOf(RaceOutcome(a.url, null), RaceOutcome(b.url, null)),
        )
        assertEquals(listOf("a", "b"), ordered.map { it.name })
    }

    @Test
    fun `pemenang yang sudah di depan tidak mengubah urutan`() {
        val a = link("a", "https://x.test/a.mp4")
        val b = link("b", "https://x.test/b.mp4")
        val ordered = LinkRace.order(
            listOf(a, b),
            listOf(RaceOutcome(a.url, 100), RaceOutcome(b.url, 800)),
        )
        assertEquals(listOf("a", "b"), ordered.map { it.name })
    }
}
