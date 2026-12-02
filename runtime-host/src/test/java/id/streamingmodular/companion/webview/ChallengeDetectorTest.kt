package id.streamingmodular.companion.webview

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChallengeDetectorTest {

    @Test
    fun `url tantangan cloudflare terdeteksi`() {
        assertTrue(
            ChallengeDetector.isChallenge(
                "https://challenges.cloudflare.com/cdn-cgi/challenge-platform/h/b/turnstile",
                null, null,
            )
        )
    }

    @Test
    fun `judul just a moment dengan jejak cloudflare terdeteksi`() {
        assertTrue(
            ChallengeDetector.isChallenge(
                "https://embed.example.com/e/xyz",
                "Just a moment...",
                "<html><body>Checking your browser before accessing the site. Cloudflare</body></html>",
            )
        )
    }

    @Test
    fun `penanda cf-chl di muatan terdeteksi`() {
        assertTrue(
            ChallengeDetector.isChallenge(
                "https://embed.example.com/e/xyz",
                "Embed",
                "<script src=\"/cdn-cgi/challenge-platform/scripts/cf-chl.js\"></script>",
            )
        )
    }

    @Test
    fun `attention required terdeteksi`() {
        assertTrue(
            ChallengeDetector.isChallenge(
                "https://embed.example.com/e/xyz",
                "Attention Required! | Cloudflare",
                null,
            )
        )
    }

    @Test
    fun `halaman biasa berjudul mirip tidak tertuduh`() {
        // Judul "Just a Moment" juga judul film/episode yang sah; tanpa
        // jejak Cloudflare ia tidak boleh diklasifikasikan tantangan.
        assertFalse(
            ChallengeDetector.isChallenge(
                "https://embed.example.com/e/xyz",
                "Just a Moment (2024) — Watch Online",
                "<html><body><video id=\"player\"></video><script src=\"/assets/script.min.js\"></script></body></html>",
            )
        )
    }

    @Test
    fun `halaman pemutar biasa tidak tertuduh`() {
        assertFalse(
            ChallengeDetector.isChallenge(
                "https://videonode.de/e/abc123",
                "VideoNode Player",
                "<html><body><div id=\"vplayer\"></div></body></html>",
            )
        )
        assertFalse(ChallengeDetector.isChallenge(null, null, null))
    }
}
