package id.streamingmodular.companion.webview

/** Mengenal alamat aliran dari sekadar melihat bentuk URL-nya.
 *
 *  Dibuat untuk apa: sesi WebView fallback mendengar ratusan permintaan
 *  jaringan dari satu halaman embed; hanya sedikit yang benar-benar alamat
 *  aliran. Logikanya bagaimana: ekstensi berkas pada path URL dicocokkan ke
 *  daftar format aliran yang dikenal, sementara ekstensi halaman/skrip/gaya/
 *  gambar ditolak tegas lebih dulu supaya berkas pendukung pemutar tidak
 *  pernah tertukar dengan alirannya. Hasil yang dilayaninya: daftar kandidat
 *  tautan yang bersih dan bebas duplikat untuk diubah menjadi ExtractorLink.
 *
 *  Sengaja konservatif: URL tanpa ekstensi aliran yang jelas ditolak, walau
 *  mungkin saja di baliknya ada aliran — lebih baik kehilangan satu kandidat
 *  daripada menyerahkan URL halaman sebagai tautan putar. */
object StreamUrlClassifier {

    enum class Kind { HLS, DASH, VIDEO }

    private val streamExtensions = mapOf(
        "m3u8" to Kind.HLS,
        "mpd" to Kind.DASH,
        "mp4" to Kind.VIDEO,
        "m4v" to Kind.VIDEO,
        "webm" to Kind.VIDEO,
        "mov" to Kind.VIDEO,
        "mkv" to Kind.VIDEO,
    )

    // Ekstensi yang pasti BUKAN aliran walau URL-nya mengandung pola lain.
    private val rejectedExtensions = setOf(
        "html", "htm", "xhtml", "php", "asp", "aspx", "jsp",
        "js", "mjs", "cjs", "css", "map", "json", "xml", "txt", "wasm",
        "png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "avif", "bmp",
        "woff", "woff2", "ttf", "otf", "eot", "vtt", "srt", "ass",
    )

    /** Jenis aliran dari URL ini, atau null bila bukan alamat aliran. */
    fun classify(url: String): Kind? {
        val pathExt = extensionOf(pathOf(url))
        if (pathExt != null) streamExtensions[pathExt]?.let { return it }
        // Path bukan aliran (mis. .php) masih bisa menyerahkan aliran lewat
        // parameter query; ekstensi non-aliran pada path tidak menutup itu.
        classifyFromQuery(url)?.let { return it }
        return null
    }

    fun isStreamUrl(url: String): Boolean = classify(url) != null

    // Sebagian pemutar menyerahkan aliran lewat parameter query
    // (mis. player.php?file=https://cdn/x/master.m3u8). Nilai parameter
    // diperiksa dengan aturan yang sama, bukan seluruh query mentah.
    private fun classifyFromQuery(url: String): Kind? {
        val q = url.substringAfter('?', "")
        if (q.isEmpty()) return null
        for (part in q.split('&')) {
            val value = part.substringAfter('=', "")
            if (value.isEmpty()) continue
            val decoded = runCatching { java.net.URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
            val ext = extensionOf(pathOf(decoded)) ?: continue
            if (ext in rejectedExtensions) continue
            streamExtensions[ext]?.let { return it }
        }
        return null
    }

    private fun pathOf(url: String): String {
        var s = url.trim()
        val frag = s.indexOf('#')
        if (frag >= 0) s = s.substring(0, frag)
        val q = s.indexOf('?')
        if (q >= 0) s = s.substring(0, q)
        return s
    }

    private fun extensionOf(path: String): String? {
        val last = path.substringAfterLast('/')
        val dot = last.lastIndexOf('.')
        if (dot <= 0 || dot == last.length - 1) return null
        return last.substring(dot + 1).lowercase()
    }

    /** Kunci dedupe: skema+host huruf kecil, path utuh, query utuh; fragmen dibuang.
     *  Query dipertahankan karena varian kualitas abyss-style justru berbeda di sana. */
    fun dedupeKey(url: String): String {
        val noFrag = url.substringBefore('#').trim()
        val schemeEnd = noFrag.indexOf("://")
        if (schemeEnd <= 0) return noFrag
        val authStart = schemeEnd + 3
        var authEnd = noFrag.length
        for (i in authStart until noFrag.length) {
            val c = noFrag[i]
            if (c == '/' || c == '?') { authEnd = i; break }
        }
        return noFrag.substring(0, authStart) +
            noFrag.substring(authStart, authEnd).lowercase() +
            noFrag.substring(authEnd)
    }
}

/** Pengumpul kandidat aliran selama satu sesi: urutan tangkapan pertama
 *  dipertahankan, URL yang sama (setelah normalisasi kunci) hanya masuk sekali. */
class StreamCandidateCollector {
    private val seen = LinkedHashMap<String, Pair<String, StreamUrlClassifier.Kind>>()

    /** true bila URL ini kandidat baru yang diterima. */
    @Synchronized
    fun offer(url: String): Boolean {
        val kind = StreamUrlClassifier.classify(url) ?: return false
        val key = StreamUrlClassifier.dedupeKey(url)
        if (seen.containsKey(key)) return false
        seen[key] = url to kind
        return true
    }

    @Synchronized
    fun candidates(): List<Pair<String, StreamUrlClassifier.Kind>> = seen.values.toList()

    @Synchronized
    fun isEmpty(): Boolean = seen.isEmpty()
}
