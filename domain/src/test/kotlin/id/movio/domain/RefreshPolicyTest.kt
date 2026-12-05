package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tingkat penyegaran: kembali ke layar yang sudah berisi tidak pernah
 * berarti memuat dari nol — segar berarti nol panggilan, basi berarti
 * segarkan di latar, dan muatan penuh hanya untuk layar tanpa isi atau
 * yang diminta tegas.
 */
class RefreshPolicyTest {

    @Test
    fun `layar tanpa isi selalu muat penuh saat ditampilkan lagi`() {
        assertEquals(RefreshTier.HARD, RefreshPolicy.onScreenReturn(hasContent = false, ageMs = 0))
        assertEquals(
            RefreshTier.HARD,
            RefreshPolicy.onScreenReturn(hasContent = false, ageMs = RefreshPolicy.FRESHNESS_WINDOW_MS * 4),
        )
    }

    @Test
    fun `isi segar ditampilkan apa adanya tanpa panggilan baru`() {
        assertEquals(RefreshTier.CACHE_ONLY, RefreshPolicy.onScreenReturn(hasContent = true, ageMs = 0))
        assertEquals(
            RefreshTier.CACHE_ONLY,
            RefreshPolicy.onScreenReturn(hasContent = true, ageMs = RefreshPolicy.FRESHNESS_WINDOW_MS),
        )
    }

    @Test
    fun `isi basi ditampilkan seketika lalu disegarkan di latar`() {
        assertEquals(
            RefreshTier.SOFT,
            RefreshPolicy.onScreenReturn(hasContent = true, ageMs = RefreshPolicy.FRESHNESS_WINDOW_MS + 1),
        )
    }

    @Test
    fun `umur negatif karena jam mundur diperlakukan sebagai segar`() {
        assertEquals(RefreshTier.CACHE_ONLY, RefreshPolicy.onScreenReturn(hasContent = true, ageMs = -5_000))
    }

    @Test
    fun `pemulihan runtime menyegarkan isi yang ada di latar dan memuat penuh yang kosong`() {
        assertEquals(RefreshTier.SOFT, RefreshPolicy.onRecovered(hasContent = true))
        assertEquals(RefreshTier.HARD, RefreshPolicy.onRecovered(hasContent = false))
    }

    @Test
    fun `jendela kesegaran berada di orde menit bukan detik atau jam`() {
        assertTrue(RefreshPolicy.FRESHNESS_WINDOW_MS in 60_000..30 * 60 * 1000L)
    }
}
