package id.movio.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gerbang gabungan keluarga HP-4: label navigasi situs yang ter-parse
 * plugin menjadi judul ("Kategori", "Login Diperlukan") tidak boleh
 * naik jadi kartu; judul konten asli tidak boleh ikut terbuang.
 */
class ContentFilterTest {

    @Test
    fun chromeLabelsAreRejected() {
        assertTrue(ContentFilter.isRejectedTitle("Kategori"))
        assertTrue(ContentFilter.isRejectedTitle("Login Diperlukan"))
        assertTrue(ContentFilter.isRejectedTitle("Beranda"))
        assertTrue(ContentFilter.isRejectedTitle("Daftar Isi"))
    }

    @Test
    fun rejectionSurvivesCaseAndWhitespaceDirt() {
        assertTrue(ContentFilter.isRejectedTitle("  KATEGORI  "))
        assertTrue(ContentFilter.isRejectedTitle("login   diperlukan"))
        assertTrue(ContentFilter.isRejectedTitle("Kategori:"))
    }

    @Test
    fun realTitlesPassEvenWhenTheyContainTheSameWords() {
        assertFalse(ContentFilter.isRejectedTitle("Kategori 5: Badai Terakhir"))
        assertFalse(ContentFilter.isRejectedTitle("Tiga Keranjang Ikan"))
        assertTrue(
            ContentFilter.isContentTitle(
                "Tiga Keranjang Ikan",
                "https://budi.kemendikdasmen.go.id/baca/video/tiga-keranjang-ikan",
                "BUDI",
            )
        )
    }

    @Test
    fun itemsWithoutTargetOrNamedAfterTheProviderAreNotContent() {
        assertFalse(ContentFilter.isContentTitle("Judul Asli", "", "BUDI"))
        assertFalse(ContentFilter.isContentTitle("", "https://contoh.id/judul", "BUDI"))
        assertFalse(ContentFilter.isContentTitle("BUDI", "https://contoh.id/", "BUDI"))
        assertFalse(ContentFilter.isContentTitle("Kategori", "https://contoh.id/kategori", "BUDI"))
    }
}
