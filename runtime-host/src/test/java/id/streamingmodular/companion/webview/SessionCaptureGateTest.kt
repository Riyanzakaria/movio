package id.streamingmodular.companion.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Urutan gerbang sesi: tangkapan ditahan sampai penilaian tantangan pertama
 *  bersih, dan tantangan kapan pun membuang seluruh tangkapan sesi. Kasus
 *  pertama adalah reproduksi murni balapan halaman hostile: tangkapan tiba
 *  +84 ms, penilaian tantangan baru selesai ±2 detik kemudian. */
class SessionCaptureGateTest {

    private val stream = "https://cdn.example.net/hls/master.m3u8"

    @Test
    fun `capture before first assessment is held and cannot trigger early exit`() {
        val gate = SessionCaptureGate()
        assertTrue(gate.offer(stream, nowMs = 84))
        assertTrue(gate.publishable().isEmpty())
        assertFalse(gate.earlyExitReady(nowMs = 84 + 1_500))
        assertFalse(gate.earlyExitReady(nowMs = 60_000))
    }

    @Test
    fun `hostile race - challenge assessment after fast capture discards everything`() {
        val gate = SessionCaptureGate()
        assertTrue(gate.offer(stream, nowMs = 84))
        gate.onAssessment(isChallenge = true, nowMs = 2_000)
        assertTrue(gate.isChallengeDetected())
        assertTrue(gate.publishable().isEmpty())
        assertFalse(gate.earlyExitReady(nowMs = 2_100))
        // Tangkapan baru sesudah tantangan terdeteksi ditolak.
        assertFalse(gate.offer("https://cdn.example.net/hls/other.m3u8", nowMs = 2_200))
        assertTrue(gate.publishable().isEmpty())
    }

    @Test
    fun `clean assessment releases held capture and starts the early exit clock at clearance`() {
        val gate = SessionCaptureGate()
        assertTrue(gate.offer(stream, nowMs = 100))
        gate.onAssessment(isChallenge = false, nowMs = 900)
        assertEquals(listOf(stream), gate.publishable().map { it.first })
        // Jam berjalan dari lolosnya tangkapan (900), bukan dari tangkapan (100).
        assertFalse(gate.earlyExitReady(nowMs = 900 + 1_499))
        assertTrue(gate.earlyExitReady(nowMs = 900 + 1_500))
    }

    @Test
    fun `capture after clean assessment exits early from its own arrival`() {
        val gate = SessionCaptureGate()
        gate.onAssessment(isChallenge = false, nowMs = 300)
        assertTrue(gate.offer(stream, nowMs = 2_000))
        assertFalse(gate.earlyExitReady(nowMs = 2_000 + 1_499))
        assertTrue(gate.earlyExitReady(nowMs = 2_000 + 1_500))
    }

    @Test
    fun `challenge after a clean assessment still discards the whole session`() {
        val gate = SessionCaptureGate()
        gate.onAssessment(isChallenge = false, nowMs = 300)
        assertTrue(gate.offer(stream, nowMs = 400))
        gate.onAssessment(isChallenge = true, nowMs = 1_000)
        assertTrue(gate.publishable().isEmpty())
        assertFalse(gate.earlyExitReady(nowMs = 5_000))
    }

    @Test
    fun `no clean assessment means nothing is ever publishable`() {
        val gate = SessionCaptureGate()
        assertTrue(gate.offer(stream, nowMs = 100))
        assertFalse(gate.isCleared())
        assertTrue(gate.publishable().isEmpty())
    }

    @Test
    fun `duplicate captures still dedupe while held`() {
        val gate = SessionCaptureGate()
        assertTrue(gate.offer(stream, nowMs = 100))
        assertFalse(gate.offer(stream, nowMs = 200))
        gate.onAssessment(isChallenge = false, nowMs = 300)
        assertEquals(1, gate.publishable().size)
    }

    @Test
    fun `clean session without captures publishes nothing`() {
        val gate = SessionCaptureGate()
        gate.onAssessment(isChallenge = false, nowMs = 300)
        assertTrue(gate.isEmpty())
        assertTrue(gate.publishable().isEmpty())
        assertFalse(gate.earlyExitReady(nowMs = 10_000))
    }
}
