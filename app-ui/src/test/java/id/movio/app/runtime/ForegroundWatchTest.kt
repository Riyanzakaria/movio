package id.movio.app.runtime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Keputusan pemeriksaan kesehatan berkala saat aplikasi di depan:
 * keadaan rusak memicu pemulihan, keadaan sehat tidak, dan registri
 * kosong hanya rusak bila ada pengisi registri yang bisa mengisinya.
 */
class ForegroundWatchTest {

    @Test
    fun `runtime tidak tersambung selalu memicu pemulihan`() {
        assertTrue(foregroundWatchNeedsRecovery(RuntimeState.Unreachable("x"), seedAvailable = false))
        assertTrue(foregroundWatchNeedsRecovery(RuntimeState.Unreachable("x"), seedAvailable = true))
    }

    @Test
    fun `tersambung berisi tidak memicu apa pun`() {
        val s = RuntimeState.Connected(listOf("Satu"))
        assertFalse(foregroundWatchNeedsRecovery(s, seedAvailable = false))
        assertFalse(foregroundWatchNeedsRecovery(s, seedAvailable = true))
    }

    @Test
    fun `tersambung kosong memicu hanya bila ada pengisi registri`() {
        val s = RuntimeState.Connected(emptyList())
        assertTrue(foregroundWatchNeedsRecovery(s, seedAvailable = true))
        assertFalse(foregroundWatchNeedsRecovery(s, seedAvailable = false))
    }

    @Test
    fun `keadaan memuat tidak memicu`() {
        assertFalse(foregroundWatchNeedsRecovery(RuntimeState.Loading, seedAvailable = true))
    }
}
