package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TitleNameCleanerTest {

    @Test
    fun `awalan pagar dari judul mentah provider dibuang`() {
        val cleaned = TitleNameCleaner.clean("#Zombie Sagashitemasu")
        assertEquals("Zombie Sagashitemasu", cleaned.name)
        assertNull(cleaned.quality)
    }

    @Test
    fun `kasus nyata temurun token resolusi di ekor dibuang jadi lencana`() {
        val cleaned = TitleNameCleaner.clean("Temurun (2024) 1080p")
        assertEquals("Temurun (2024)", cleaned.name)
        assertEquals("1080p", cleaned.quality)
    }

    @Test
    fun `token bertumpuk di ekor dibuang semua lencana dari yang terluar`() {
        val cleaned = TitleNameCleaner.clean("Film Hebat 720p WEB-DL")
        assertEquals("Film Hebat", cleaned.name)
        assertEquals("WEB-DL", cleaned.quality)
    }

    @Test
    fun `grup kurung ekor berisi kualitas saja dibuang`() {
        val cleaned = TitleNameCleaner.clean("Judul Film [1080p]")
        assertEquals("Judul Film", cleaned.name)
        assertEquals("1080p", cleaned.quality)
    }

    @Test
    fun `grup kurung tahun saja dipertahankan`() {
        val cleaned = TitleNameCleaner.clean("Kimi no Na wa (2016)")
        assertEquals("Kimi no Na wa (2016)", cleaned.name)
        assertNull(cleaned.quality)
    }

    @Test
    fun `judul sah mengandung angka tidak berubah`() {
        assertEquals("Apollo 13", TitleNameCleaner.clean("Apollo 13").name)
        assertEquals("Studio 666", TitleNameCleaner.clean("Studio 666").name)
        assertEquals("9 Songs", TitleNameCleaner.clean("9 Songs").name)
    }

    @Test
    fun `token kualitas di tengah judul tidak disentuh`() {
        val cleaned = TitleNameCleaner.clean("Anak HD Hebat")
        assertEquals("Anak HD Hebat", cleaned.name)
        assertNull(cleaned.quality)
    }

    @Test
    fun `token cam di ekor menjadi lencana CAM`() {
        val cleaned = TitleNameCleaner.clean("Film Baru CAM")
        assertEquals("Film Baru", cleaned.name)
        assertEquals("CAM", cleaned.quality)
    }

    @Test
    fun `token 4k di ekor menjadi lencana 4K`() {
        val cleaned = TitleNameCleaner.clean("Dokumenter Alam 4K")
        assertEquals("Dokumenter Alam", cleaned.name)
        assertEquals("4K", cleaned.quality)
    }

    @Test
    fun `nama yang seluruhnya token kualitas tampil apa adanya`() {
        val cleaned = TitleNameCleaner.clean("1080p")
        assertEquals("1080p", cleaned.name)
        assertNull(cleaned.quality)
    }

    @Test
    fun `nama bersih tanpa token tidak berubah`() {
        val cleaned = TitleNameCleaner.clean("  Hercules 1997  ")
        assertEquals("Hercules 1997", cleaned.name)
        assertNull(cleaned.quality)
    }

    @Test
    fun `grup kurung bahasa di ekor dibuang jadi bahasa tahun dipertahankan`() {
        val cleaned = TitleNameCleaner.clean("Scooby-Doo! and the Curse of the 13th Ghost (2019) [ Indonesia]")
        assertEquals("Scooby-Doo! and the Curse of the 13th Ghost (2019)", cleaned.name)
        assertEquals("Indonesia", cleaned.language)
        assertNull(cleaned.quality)
    }

    @Test
    fun `ekor subtitle indonesia dibuang dari nama seri`() {
        val cleaned = TitleNameCleaner.clean("Boruto: Naruto Next Generations Subtitle Indonesia")
        assertEquals("Boruto: Naruto Next Generations", cleaned.name)
        assertEquals("Indonesia", cleaned.language)
    }

    @Test
    fun `ekor sub indo dibuang dari nama seri`() {
        val cleaned = TitleNameCleaner.clean("Doumo, Suki na Hito ni Horegusuri wo Irai sareta Majo desu. Sub Indo")
        assertEquals("Doumo, Suki na Hito ni Horegusuri wo Irai sareta Majo desu.", cleaned.name)
        assertEquals("Indonesia", cleaned.language)
    }

    @Test
    fun `grup kurung kosong di ekor dibuang`() {
        val cleaned = TitleNameCleaner.clean("Ultraman Teo - Episode 18 []")
        assertEquals("Ultraman Teo - Episode 18", cleaned.name)
    }

    @Test
    fun `kata bahasa di tengah judul tidak disentuh`() {
        val cleaned = TitleNameCleaner.clean("Indonesia Raya The Movie")
        assertEquals("Indonesia Raya The Movie", cleaned.name)
        assertNull(cleaned.language)
    }
}

class LanguageNamesTest {

    @Test
    fun `kode und menjadi tidak diketahui bukan kode mentah`() {
        assertEquals("Tidak diketahui", LanguageNames.displayName("und"))
        assertEquals("Tidak diketahui", LanguageNames.displayName("UND"))
        assertEquals("Tidak diketahui", LanguageNames.displayName(null))
        assertEquals("Tidak diketahui", LanguageNames.displayName(""))
    }

    @Test
    fun `kode iso dikenal menjadi nama indonesia`() {
        assertEquals("Jepang", LanguageNames.displayName("jpn"))
        assertEquals("Inggris", LanguageNames.displayName("eng"))
        assertEquals("Indonesia", LanguageNames.displayName("id"))
        assertEquals("Korea", LanguageNames.displayName("kor"))
    }

    @Test
    fun `tag gabungan dari pemutar media tetap terbaca bahasanya`() {
        // Media3 melaporkan trek Indonesia sebagai "ms-ind"; trek dengan
        // akhiran wilayah tidak boleh jatuh ke "Tidak diketahui".
        assertEquals("Indonesia", LanguageNames.displayName("ms-ind"))
        assertEquals("Indonesia", LanguageNames.displayName("in"))
        assertEquals("Inggris", LanguageNames.displayName("en-US"))
        assertEquals("Indonesia", LanguageNames.displayName("id_ID"))
    }

    @Test
    fun `nama bebas dari provider dipetakan juga`() {
        assertEquals("Indonesia", LanguageNames.displayName("Indonesian"))
        assertEquals("Inggris", LanguageNames.displayName("English"))
    }

    @Test
    fun `kode asing yang tidak dikenal tidak tampil mentah`() {
        val name = LanguageNames.displayName("xyz")
        assertEquals("Tidak diketahui", name)
    }
}
