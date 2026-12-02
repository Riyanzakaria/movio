package id.streamingmodular.companion.webview

/** Mengenali halaman tantangan anti-bot (Cloudflare dan sejenisnya).
 *
 *  Dibuat untuk apa: sebagian embed menjawab dengan halaman tantangan, bukan
 *  pemutar. Logikanya bagaimana: penanda kuat (domain/jejak teknis tantangan)
 *  cukup sendirian; penanda lemah seperti judul "Just a moment" hanya berarti
 *  bila disertai jejak Cloudflare, karena film dan episode yang sah juga bisa
 *  berjudul mirip. Hasil yang dilayaninya: sesi fallback berhenti jujur dengan
 *  klasifikasi tantangan — tantangan tidak pernah dilewati dan cookie-nya
 *  tidak pernah dipanen. */
object ChallengeDetector {

    // Penanda yang sendirian sudah cukup: jejak teknis halaman tantangan.
    private val strongMarkers = listOf(
        "challenges.cloudflare.com",
        "cf-chl",
        "challenge-platform",
        "/cdn-cgi/challenge",
        "checking your browser",
        "attention required",
        "cf-turnstile",
        "__cf_chl",
    )

    // Penanda lemah: hanya berarti bersama penanda konteks Cloudflare.
    private val weakMarkers = listOf("just a moment")
    private val contextMarkers = listOf("cloudflare", "cf-", "cdn-cgi")

    fun isChallenge(url: String?, title: String?, htmlSnippet: String?): Boolean {
        val u = url?.lowercase().orEmpty()
        val t = title?.lowercase().orEmpty()
        val h = htmlSnippet?.lowercase().orEmpty()
        if (strongMarkers.any { it in u || it in t || it in h }) return true
        val weakHit = weakMarkers.any { it in t || it in h }
        if (!weakHit) return false
        return contextMarkers.any { it in u || it in t || it in h }
    }
}
