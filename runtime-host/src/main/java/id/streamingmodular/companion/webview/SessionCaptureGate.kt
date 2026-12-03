package id.streamingmodular.companion.webview

/** Penentu keputusan satu sesi WebView fallback: tangkapan ditahan sampai
 *  halaman terbukti bukan tantangan, dan tantangan yang terlihat kapan pun
 *  membatalkan seluruh sesi.
 *
 *  Dibuat untuk apa: tangkapan pertama bisa tiba jauh lebih cepat daripada
 *  penilaian tantangan pertama (cuplikan HTML butuh siklus evaluasi sendiri),
 *  jadi perlombaan "siapa cepat dia terbit" selalu bisa dimenangkan tangkapan
 *  dari halaman tantangan. Logikanya bagaimana: gerbang ini memisahkan tiga
 *  kejadian — tangkapan masuk, penilaian tantangan selesai, tantangan
 *  terdeteksi — dan hanya tangkapan yang sudah melewati satu penilaian bersih
 *  yang boleh terbit; jam keluar-dini berjalan dari tangkapan pertama yang
 *  lolos penilaian itu, bukan dari tangkapan mentah pertama. Hasil yang
 *  dilayaninya: halaman tantangan tidak pernah menghasilkan tautan, berapa pun
 *  cepatnya ia meminta aliran, sementara embed biasa hanya tertunda sampai
 *  penilaian pertamanya selesai.
 *
 *  Murni dan berjam suntik (nowMs diberikan pemanggil) supaya urutannya bisa
 *  diuji unit tanpa WebView. Semua metode aman dipanggil dari thread WebView
 *  (penawaran tangkapan) maupun thread utama (penilaian dan keputusan). */
class SessionCaptureGate(
    private val earlyExitAfterCaptureMs: Long = 1_500L,
) {
    private val collector = StreamCandidateCollector()
    private var firstCaptureAtMs = 0L
    private var firstCleanAssessmentAtMs = 0L
    private var challengeDetected = false

    /** Tawarkan URL permintaan halaman. true bila kandidat baru diterima.
     *  Sesudah tantangan terdeteksi tidak ada tangkapan baru yang diterima. */
    @Synchronized
    fun offer(url: String, nowMs: Long): Boolean {
        if (challengeDetected) return false
        if (!collector.offer(url)) return false
        if (firstCaptureAtMs == 0L) firstCaptureAtMs = nowMs
        return true
    }

    /** Catat hasil satu penilaian tantangan yang selesai. Penilaian bersih
     *  pertama membuka penahanan; penilaian tantangan menutup sesi untuk
     *  selamanya, kapan pun ia tiba sebelum sesi berakhir normal. */
    @Synchronized
    fun onAssessment(isChallenge: Boolean, nowMs: Long) {
        if (isChallenge) {
            challengeDetected = true
        } else if (firstCleanAssessmentAtMs == 0L) {
            firstCleanAssessmentAtMs = nowMs
        }
    }

    @Synchronized
    fun isChallengeDetected(): Boolean = challengeDetected

    /** true bila setidaknya satu penilaian tantangan sudah selesai bersih. */
    @Synchronized
    fun isCleared(): Boolean = firstCleanAssessmentAtMs != 0L

    @Synchronized
    fun isEmpty(): Boolean = collector.isEmpty()

    /** Jam keluar-dini: berjalan dari tangkapan pertama yang LOLOS penilaian
     *  bersih pertama — tangkapan yang datang sebelumnya dihitung dari saat
     *  penilaian itu selesai, tangkapan sesudahnya dari saat ia tiba. */
    @Synchronized
    fun earlyExitReady(nowMs: Long): Boolean {
        if (challengeDetected) return false
        if (firstCaptureAtMs == 0L || firstCleanAssessmentAtMs == 0L) return false
        val clearedCaptureAtMs = maxOf(firstCaptureAtMs, firstCleanAssessmentAtMs)
        return nowMs - clearedCaptureAtMs >= earlyExitAfterCaptureMs
    }

    /** Tangkapan yang boleh diterbitkan saat sesi berakhir: kosong bila
     *  tantangan terdeteksi atau belum ada penilaian bersih yang selesai —
     *  tangkapan yang belum terbukti bersih tidak pernah terbit. */
    @Synchronized
    fun publishable(): List<Pair<String, StreamUrlClassifier.Kind>> {
        if (challengeDetected || firstCleanAssessmentAtMs == 0L) return emptyList()
        return collector.candidates()
    }
}
