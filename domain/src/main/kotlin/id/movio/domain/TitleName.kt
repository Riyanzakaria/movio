package id.movio.domain

/** Hasil pembersihan nama judul: nama tampil + token kualitas dan bahasa yang terambil. */
data class CleanedTitle(val name: String, val quality: String?, val language: String? = null)

/**
 * Membersihkan nama judul mentah dari provider sebelum tampil.
 *
 * Nama mentah di lapangan sering membawa token kualitas di ekornya —
 * contoh nyata dari katalog Dubbindo: "Temurun (2024) 1080p". Token itu
 * bukan bagian judul; menampilkannya membuat katalog terlihat seperti
 * daftar berkas. Di sini token kualitas di ekor judul (termasuk di dalam
 * grup kurung ekor yang isinya hanya token kualitas/tahun) dibuang dari
 * nama dan dikembalikan terpisah supaya UI bisa menggambarnya sebagai
 * lencana. Token di tengah judul tidak disentuh, dan judul sah yang
 * mengandung angka ("Apollo 13") tidak berubah karena yang dibuang
 * hanya token dari daftar kualitas yang dikenal, hanya di ekor.
 */
object TitleNameCleaner {
    private val qualityTokens = setOf(
        "2160p", "1440p", "1080p", "720p", "576p", "480p", "360p", "240p",
        "4k", "8k", "uhd", "fhd", "hd", "sd",
        "cam", "hdcam", "ts", "hdts", "telesync", "telecine",
        "web-dl", "webdl", "webrip", "web", "bluray", "bdrip", "brrip",
        "hdrip", "dvdrip", "dvd", "hdtv", "x264", "x265", "hevc", "remux",
    )

    private val trailingGroup = Regex("""\s*[\(\[]([^\(\)\[\]]*)[\)\]]\s*$""")
    private val trailingWord = Regex("""\s+([A-Za-z0-9][A-Za-z0-9\-]*)\s*$""")
    private val yearOnly = Regex("""\d{4}""")

    // Penanda subtitle/dubbing di ekor nama seri — kosakata yang sama
    // dengan penanda di nama episode. Contoh nyata: "Boruto: Naruto
    // Next Generations Subtitle Indonesia" (Otakudesu) dan "...Sub
    // Indo" (Samehadaku) adalah seri yang sama; ekor yang berbeda
    // membuat keduanya gagal dikenali sebagai satu judul.
    private val trailingSubMarker = Regex(
        """[\s\-—–:|·]*(subtitle indonesia|subtitles indonesia|sub indonesia|subtitle indo|sub indo)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    // Kata bahasa yang sah menjadi isi grup kurung ekor, mis.
    // "[ Indonesia]" pada katalog Dubbindo. Grup seperti itu metadata
    // bahasa, bukan bagian judul.
    private val languageWords = setOf(
        "indonesia", "indonesian", "english", "inggris", "melayu", "malay",
        "jepang", "japanese", "korea", "korean", "mandarin", "chinese",
        "arab", "arabic", "hindi", "thailand", "thai", "vietnam", "vietnamese",
        "spanyol", "spanish", "prancis", "french", "jerman", "german",
        "belanda", "dutch", "turki", "turkish", "rusia", "russian",
        "italia", "italian", "portugis", "portuguese",
    )

    fun clean(raw: String): CleanedTitle {
        var name = raw.trim().trimStart('#').trim().replace(Regex("\\s+"), " ")
        var quality: String? = null
        var language: String? = null

        // Ulangi: ekor bisa bertumpuk, mis. "Judul (2024) [1080p]" atau
        // "Judul 1080p WEB-DL". Berhenti begitu ekor bukan token kualitas.
        while (true) {
            val sub = trailingSubMarker.find(name)
            if (sub != null && sub.range.first > 0) {
                if (language == null) language = "Indonesia"
                name = name.removeRange(sub.range).trim()
                continue
            }
            val group = trailingGroup.find(name)
            if (group != null) {
                val inner = group.groupValues[1].trim()
                if (inner.isEmpty()) {
                    // Grup kurung kosong ("Judul []") tidak membawa arti.
                    name = name.removeRange(group.range).trim()
                    continue
                }
                val parts = inner.split(Regex("[\\s·|]+")).filter { it.isNotEmpty() }
                val qualityPart = parts.firstOrNull { it.lowercase() in qualityTokens }
                val languagePart = parts.firstOrNull { it.lowercase() in languageWords }
                val onlyMeta = parts.all {
                    it.lowercase() in qualityTokens || yearOnly.matches(it) ||
                        it.lowercase() in languageWords
                }
                if ((qualityPart != null || languagePart != null) && onlyMeta) {
                    if (quality == null && qualityPart != null) quality = displayToken(qualityPart)
                    if (language == null && languagePart != null) {
                        language = LanguageNames.displayName(languagePart)
                    }
                    name = name.removeRange(group.range).trim()
                    continue
                }
            }
            val word = trailingWord.find(name)
            if (word != null && word.groupValues[1].lowercase() in qualityTokens) {
                if (quality == null) quality = displayToken(word.groupValues[1])
                name = name.removeRange(word.range).trim()
                continue
            }
            break
        }

        // Jangan pernah mengosongkan nama: judul yang seluruhnya token
        // kualitas tampil apa adanya.
        if (name.isBlank()) return CleanedTitle(raw.trim(), null)
        return CleanedTitle(name, quality, language)
    }

    private fun displayToken(token: String): String = when (val lower = token.lowercase()) {
        "4k", "8k", "uhd", "fhd", "hd", "sd", "cam", "ts" -> lower.uppercase()
        "web-dl", "webdl" -> "WEB-DL"
        else -> token
    }
}

/**
 * Nama manusia untuk bahasa trek audio/subtitle.
 *
 * Lapisan putar menerima kode mentah dari berkas media ("und", "jpn")
 * dan lapisan katalog menerima nama bebas dari provider ("Indonesian",
 * "english"). Keduanya tidak layak tampil apa adanya — "UND" bukan
 * bahasa yang dikenal pengguna. Di sini keduanya dipetakan ke nama
 * bahasa dalam Bahasa Indonesia; yang tidak diketahui menjadi
 * "Tidak diketahui", bukan kode mentah.
 */
object LanguageNames {
    private val names = mapOf(
        "id" to "Indonesia", "ind" to "Indonesia", "in" to "Indonesia", "indonesian" to "Indonesia",
        "indonesia" to "Indonesia", "bahasa indonesia" to "Indonesia",
        "en" to "Inggris", "eng" to "Inggris", "english" to "Inggris",
        "ja" to "Jepang", "jpn" to "Jepang", "japanese" to "Jepang",
        "ko" to "Korea", "kor" to "Korea", "korean" to "Korea",
        "zh" to "Mandarin", "chi" to "Mandarin", "zho" to "Mandarin",
        "chinese" to "Mandarin", "mandarin" to "Mandarin",
        "es" to "Spanyol", "spa" to "Spanyol", "spanish" to "Spanyol",
        "fr" to "Prancis", "fra" to "Prancis", "fre" to "Prancis", "french" to "Prancis",
        "de" to "Jerman", "deu" to "Jerman", "ger" to "Jerman", "german" to "Jerman",
        "ar" to "Arab", "ara" to "Arab", "arabic" to "Arab",
        "ms" to "Melayu", "msa" to "Melayu", "may" to "Melayu", "malay" to "Melayu",
        "th" to "Thailand", "tha" to "Thailand", "thai" to "Thailand",
        "vi" to "Vietnam", "vie" to "Vietnam", "vietnamese" to "Vietnam",
        "pt" to "Portugis", "por" to "Portugis", "portuguese" to "Portugis",
        "it" to "Italia", "ita" to "Italia", "italian" to "Italia",
        "ru" to "Rusia", "rus" to "Rusia", "russian" to "Rusia",
        "hi" to "Hindi", "hin" to "Hindi", "hindi" to "Hindi",
        "nl" to "Belanda", "nld" to "Belanda", "dut" to "Belanda", "dutch" to "Belanda",
        "tr" to "Turki", "tur" to "Turki", "turkish" to "Turki",
    )

    fun displayName(raw: String?): String {
        val key = (raw?.trim()?.lowercase() ?: "").replace('_', '-')
        if (key.isEmpty() || key == "und" || key == "unknown") return "Tidak diketahui"
        names[key]?.let { return it }
        // Tag gabungan dari pemutar media (mis. "ms-ind" untuk trek
        // Indonesia, "en-us" untuk Inggris Amerika): bahasa penentunya
        // bisa di segmen terakhir atau pertama — coba keduanya sebelum
        // menyerah, supaya trek bernama wajar tidak tampil "Tidak
        // diketahui" hanya karena format tagnya gabungan.
        if ('-' in key) {
            val segments = key.split('-').filter { it.isNotEmpty() }
            for (candidate in listOf(segments.last(), segments.first())) {
                names[candidate]?.let { return it }
            }
        }
        // Kode ISO yang tidak ada di peta: coba nama tampil dari Locale,
        // tetapi hanya bila hasilnya bukan kode itu sendiri.
        val iso = key.substringBefore('-')
        if (iso.length in 2..3 && iso.all { it.isLetter() }) {
            val display = java.util.Locale(iso).getDisplayLanguage(java.util.Locale("id"))
            if (display.isNotBlank() && !display.equals(iso, ignoreCase = true)) {
                return display.replaceFirstChar { it.uppercase() }
            }
        }
        return "Tidak diketahui"
    }
}
