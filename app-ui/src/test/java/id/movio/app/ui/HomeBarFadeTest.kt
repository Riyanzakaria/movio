package id.movio.app.ui

import id.movio.app.ui.components.HomeBarFade
import id.movio.app.ui.theme.MovioColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeBarFadeTest {

    private val threshold = 1080f // ±360dp pada kepadatan 3x

    @Test
    fun `di puncak daftar latar transparan penuh`() {
        assertEquals(0f, HomeBarFade.alpha(0, 0, threshold), 0.0001f)
    }

    @Test
    fun `seperempat gulir memberi seperempat alpha`() {
        assertEquals(0.25f, HomeBarFade.alpha(0, 270, threshold), 0.0001f)
    }

    @Test
    fun `setengah gulir memberi setengah alpha`() {
        assertEquals(0.5f, HomeBarFade.alpha(0, 540, threshold), 0.0001f)
    }

    @Test
    fun `tepat di ambang latar sudah padat utuh`() {
        assertEquals(1f, HomeBarFade.alpha(0, 1080, threshold), 0.0001f)
    }

    @Test
    fun `melewati ambang alpha tidak pernah lebih dari satu`() {
        assertEquals(1f, HomeBarFade.alpha(0, 5000, threshold), 0.0001f)
    }

    @Test
    fun `item pertama sudah lewat berarti bar selalu padat`() {
        assertEquals(1f, HomeBarFade.alpha(1, 0, threshold), 0.0001f)
        assertEquals(1f, HomeBarFade.alpha(3, 120, threshold), 0.0001f)
    }

    @Test
    fun `ambang tidak positif langsung padat tanpa membagi nol`() {
        assertEquals(1f, HomeBarFade.alpha(0, 0, 0f), 0.0001f)
        assertEquals(1f, HomeBarFade.alpha(0, 10, -5f), 0.0001f)
    }

    @Test
    fun `offset negatif diperlakukan sebagai puncak`() {
        assertEquals(0f, HomeBarFade.alpha(0, -40, threshold), 0.0001f)
    }

    @Test
    fun `garis pemisah hilang di puncak gulir`() {
        val barAlpha = HomeBarFade.alpha(0, 0, threshold)
        assertEquals(0f, HomeBarFade.dividerColor(MovioColors.Line, barAlpha).alpha, 0.0001f)
    }

    @Test
    fun `garis pemisah di tengah gulir separuh kekuatan token`() {
        val barAlpha = HomeBarFade.alpha(0, 540, threshold)
        val expected = MovioColors.Line.alpha * 0.5f
        assertEquals(expected, HomeBarFade.dividerColor(MovioColors.Line, barAlpha).alpha, 0.0001f)
    }

    @Test
    fun `garis pemisah saat bar padat tetap setipis token bukan putih solid`() {
        val barAlpha = HomeBarFade.alpha(0, 1080, threshold)
        val divider = HomeBarFade.dividerColor(MovioColors.Line, barAlpha)
        // Token Line sendiri ±8% (0x14 dari 0xFF); cacat lama membuat baris
        // ini 1f (putih solid) persis pada keadaan ini.
        assertEquals(MovioColors.Line.alpha, divider.alpha, 0.0001f)
        assertTrue(divider.alpha < 0.1f)
    }

    @Test
    fun `alpha garis pemisah tidak pernah melampaui alpha token garis`() {
        var barAlpha = 0f
        while (barAlpha <= 1.0001f) {
            val alpha = HomeBarFade.dividerColor(MovioColors.Line, barAlpha).alpha
            assertTrue(alpha <= MovioColors.Line.alpha + 0.0001f)
            barAlpha += 0.05f
        }
    }

    @Test
    fun `garis pemisah hanya mengubah alpha kanal warna utuh`() {
        val divider = HomeBarFade.dividerColor(MovioColors.Line, 1f)
        assertEquals(MovioColors.Line.red, divider.red, 0.0001f)
        assertEquals(MovioColors.Line.green, divider.green, 0.0001f)
        assertEquals(MovioColors.Line.blue, divider.blue, 0.0001f)
    }

    @Test
    fun `alpha naik monoton selama hero tergulir`() {
        var previous = -1f
        var offset = 0
        while (offset <= 2160) {
            val current = HomeBarFade.alpha(0, offset, threshold)
            assert(current >= previous) { "alpha turun di offset $offset" }
            previous = current
            offset += 60
        }
    }
}
