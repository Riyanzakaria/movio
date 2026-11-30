package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeNormalizerTest {

    private fun ep(name: String?, episode: Int? = null, season: Int? = null) =
        EpisodeData(data = "d", name = name, season = season, episode = episode)

    @Test
    fun `nama mengulang seri penuh dan sufiks subtitle dibersihkan`() {
        val out = EpisodeNormalizer.display(
            "Black Clover Season 2",
            ep("Black Clover Season 2 Episode 1 Subtitle Indonesia"),
        )
        assertEquals(1, out.number)
        assertEquals("", out.title)
        assertTrue(out.indonesianSub)
    }

    @Test
    fun `judul episode asli yang baru dipertahankan`() {
        val out = EpisodeNormalizer.display(
            "Kota Tanpa Pagi",
            ep("Episode 2 — Saksi Terakhir"),
        )
        assertEquals(2, out.number)
        assertEquals("Saksi Terakhir", out.title)
        assertFalse(out.indonesianSub)
    }

    @Test
    fun `nomor dari kolom episode menang dan tidak dobel di judul`() {
        val out = EpisodeNormalizer.display(
            "Pedang Langit",
            ep("Pedang Langit Episode 12", episode = 12),
        )
        assertEquals(12, out.number)
        assertEquals("", out.title)
    }

    @Test
    fun `varian sufiks sub indo dikenali`() {
        val out = EpisodeNormalizer.display("Seri", ep("Episode 3 Sub Indo"))
        assertEquals(3, out.number)
        assertTrue(out.indonesianSub)
        assertEquals("", out.title)
    }

    @Test
    fun `nama kosong menghasilkan judul kosong dengan nomor cadangan`() {
        val out = EpisodeNormalizer.display("Seri", ep(null), fallbackNumber = 7)
        assertEquals(7, out.number)
        assertEquals("", out.title)
        assertFalse(out.indonesianSub)
    }

    @Test
    fun `nama seri kosong tidak menghapus apa pun selain pola episode`() {
        val out = EpisodeNormalizer.display("", ep("Episode 5: Pintu Gerbang"))
        assertEquals(5, out.number)
        assertEquals("Pintu Gerbang", out.title)
    }

    @Test
    fun `pengulangan seri di tengah nama ikut dibuang`() {
        val out = EpisodeNormalizer.display(
            "Warisan Keluarga",
            ep("Warisan Keluarga — Episode 4 — Rahasia Ibu"),
        )
        assertEquals(4, out.number)
        assertEquals("Rahasia Ibu", out.title)
    }

    @Test
    fun `nama tanpa nomor dan tanpa kolom memakai nomor cadangan`() {
        val out = EpisodeNormalizer.display("Seri", ep("Prolog"), fallbackNumber = 1)
        assertEquals(1, out.number)
        assertEquals("Prolog", out.title)
    }

    @Test
    fun `entri batch rentang menjadi keterangan hingga bukan sisa nama seri`() {
        // Nama nyata dari load() Boruto di Otakudesu; nama seri di
        // halaman detail hanya "Boruto".
        val out = EpisodeNormalizer.display(
            "Boruto",
            ep("Boruto: Naruto Next Generations Sub Indo : Episode 1 – 25 (Part 1)"),
        )
        assertEquals(1, out.number)
        assertEquals("hingga 25 (Part 1)", out.title)
        assertTrue(out.indonesianSub)
    }

    @Test
    fun `nama seri panjang tertinggal dari episode biasa dibuang`() {
        val out = EpisodeNormalizer.display(
            "Boruto",
            ep("Boruto: Naruto Next Generations Episode 292 Subtitle Indonesia"),
        )
        assertEquals(292, out.number)
        assertEquals("", out.title)
        assertTrue(out.indonesianSub)
    }

    @Test
    fun `entri batch tanpa nomor menghasilkan judul kosong`() {
        val out = EpisodeNormalizer.display(
            "Boruto",
            ep("Boruto: Naruto Next Generations [BATCH] Subtitle Indonesia"),
            fallbackNumber = 300,
        )
        assertEquals(300, out.number)
        assertEquals("", out.title)
        assertTrue(out.indonesianSub)
    }
}
