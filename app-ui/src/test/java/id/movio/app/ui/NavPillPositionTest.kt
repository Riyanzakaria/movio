package id.movio.app.ui

import id.movio.app.ui.components.NavPillPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavPillPositionTest {

    @Test
    fun `navigasi gestur inset kecil memberi jarak bawah kecil`() {
        // Perangkat gestur umumnya melaporkan inset ±16-24dp; pil duduk
        // tepat di atasnya dengan jarak tetap 6dp.
        assertEquals(22f, NavPillPosition.bottomPaddingDp(16f), 0.0001f)
        assertEquals(30f, NavPillPosition.bottomPaddingDp(24f), 0.0001f)
    }

    @Test
    fun `navigasi tiga tombol inset besar memberi jarak bawah besar`() {
        // Bilah 3 tombol umumnya ±48dp; pil tidak boleh menimpanya.
        assertEquals(54f, NavPillPosition.bottomPaddingDp(48f), 0.0001f)
    }

    @Test
    fun `inset nol tetap menyisakan jarak kecil tetap`() {
        assertEquals(6f, NavPillPosition.bottomPaddingDp(0f), 0.0001f)
    }

    @Test
    fun `inset negatif diperlakukan sebagai nol`() {
        assertEquals(6f, NavPillPosition.bottomPaddingDp(-20f), 0.0001f)
    }

    @Test
    fun `clearance daftar selalu di atas tepi atas pil`() {
        for (inset in listOf(0f, 16f, 24f, 48f, 60f)) {
            val pillTop = NavPillPosition.bottomPaddingDp(inset) + NavPillPosition.PILL_HEIGHT_DP
            val clearance = NavPillPosition.contentClearanceDp(inset, hasMiniPlayer = false)
            assertTrue("clearance $clearance harus > tepi atas pil $pillTop", clearance > pillTop)
            assertEquals(
                NavPillPosition.CONTENT_BREATHING_DP,
                clearance - pillTop,
                0.0001f,
            )
        }
    }

    @Test
    fun `clearance dengan mini player bertambah tepat sebesar tumpukan mini player`() {
        val without = NavPillPosition.contentClearanceDp(24f, hasMiniPlayer = false)
        val with = NavPillPosition.contentClearanceDp(24f, hasMiniPlayer = true)
        assertEquals(NavPillPosition.MINI_PLAYER_EXTRA_DP, with - without, 0.0001f)
    }

    @Test
    fun `tinggi pil memberi area ketuk di atas 48dp`() {
        assertTrue(NavPillPosition.PILL_HEIGHT_DP >= 48f)
    }
}
