package id.movio.domain

/**
 * Normalisasi genre dan tag dari provider serta TMDB ke bahasa Indonesia yang konsisten.
 * Token teknis (mis. "Sub Indo", "HD", "Ongoing", nama tahun/tipe media) dibuang agar hanya
 * label genre bermakna yang tampil di Beranda, Detail, dan Cari.
 */
object GenreNormalizer {

    private val tmdbGenreMap: Map<Int, String> = mapOf(
        28 to "Aksi",
        12 to "Petualangan",
        16 to "Animasi",
        35 to "Komedi",
        80 to "Kejahatan",
        99 to "Dokumenter",
        18 to "Drama",
        10751 to "Keluarga",
        14 to "Fantasi",
        36 to "Sejarah",
        27 to "Horor",
        10402 to "Musik",
        9648 to "Misteri",
        10749 to "Romansa",
        878 to "Fiksi Ilmiah",
        10770 to "Film TV",
        53 to "Thriller",
        10752 to "Perang",
        37 to "Barat",
        10759 to "Aksi & Petualangan",
        10762 to "Anak",
        10763 to "Berita",
        10764 to "Realitas",
        10765 to "Sci-Fi & Fantasi",
        10766 to "Sinetron",
        10767 to "Bincang-bincang",
        10768 to "Perang & Politik",
    )

    private val exactAliases: Map<String, String> = mapOf(
        "action" to "Aksi",
        "aksi" to "Aksi",
        "action & adventure" to "Aksi & Petualangan",
        "action and adventure" to "Aksi & Petualangan",
        "aksi & petualangan" to "Aksi & Petualangan",
        "adventure" to "Petualangan",
        "petualangan" to "Petualangan",
        "animation" to "Animasi",
        "animasi" to "Animasi",
        "comedy" to "Komedi",
        "komedi" to "Komedi",
        "crime" to "Kejahatan",
        "kejahatan" to "Kejahatan",
        "documentary" to "Dokumenter",
        "dokumenter" to "Dokumenter",
        "drama" to "Drama",
        "family" to "Keluarga",
        "keluarga" to "Keluarga",
        "fantasy" to "Fantasi",
        "fantasi" to "Fantasi",
        "history" to "Sejarah",
        "historical" to "Sejarah",
        "sejarah" to "Sejarah",
        "horror" to "Horor",
        "horor" to "Horor",
        "kids" to "Anak",
        "anak" to "Anak",
        "anak-anak" to "Anak",
        "music" to "Musik",
        "musik" to "Musik",
        "musical" to "Musikal",
        "mystery" to "Misteri",
        "misteri" to "Misteri",
        "news" to "Berita",
        "berita" to "Berita",
        "reality" to "Realitas",
        "romance" to "Romansa",
        "romantic" to "Romansa",
        "romansa" to "Romansa",
        "romantis" to "Romansa",
        "sci-fi" to "Sci-Fi",
        "scifi" to "Sci-Fi",
        "science fiction" to "Fiksi Ilmiah",
        "fiksi ilmiah" to "Fiksi Ilmiah",
        "sci-fi & fantasy" to "Sci-Fi & Fantasi",
        "sci fi & fantasy" to "Sci-Fi & Fantasi",
        "sci-fi & fantasi" to "Sci-Fi & Fantasi",
        "thriller" to "Thriller",
        "war" to "Perang",
        "perang" to "Perang",
        "war & politics" to "Perang & Politik",
        "western" to "Barat",
        "slice of life" to "Kehidupan",
        "kehidupan" to "Kehidupan",
        "kehidupan sehari-hari" to "Kehidupan",
        "supernatural" to "Supranatural",
        "supranatural" to "Supranatural",
        "psychological" to "Psikologis",
        "psikologis" to "Psikologis",
        "school" to "Sekolah",
        "sekolah" to "Sekolah",
        "sports" to "Olahraga",
        "sport" to "Olahraga",
        "olahraga" to "Olahraga",
        "martial arts" to "Bela Diri",
        "bela diri" to "Bela Diri",
        "seni bela diri" to "Bela Diri",
        "magic" to "Sihir",
        "sihir" to "Sihir",
        "military" to "Militer",
        "militer" to "Militer",
        "demons" to "Iblis",
        "vampire" to "Vampir",
        "space" to "Luar Angkasa",
        "game" to "Gim",
        "parody" to "Parodi",
        "police" to "Kepolisian",
        "reincarnation" to "Reinkarnasi",
        "reinkarnasi" to "Reinkarnasi",
        "cultivation" to "Kultivasi",
        "kultivasi" to "Kultivasi",
        "isekai" to "Isekai",
        "shounen" to "Shounen",
        "shonen" to "Shounen",
        "shoujo" to "Shoujo",
        "seinen" to "Seinen",
        "josei" to "Josei",
        "mecha" to "Mecha",
        "harem" to "Harem",
        "ecchi" to "Ecchi",
        "gore" to "Gore",
        "suspense" to "Ketegangan",
        "super power" to "Kekuatan Super",
        "award winning" to "Pemenang Penghargaan",
        "gourmet" to "Kuliner",
    )

    private val noiseTokens = setOf(
        "sub",
        "dub",
        "sub indo",
        "subtitle indonesia",
        "subtitles indonesia",
        "indo sub",
        "ongoing",
        "on-going",
        "completed",
        "complete",
        "tamat",
        "batch",
        "hd",
        "bd",
        "tv",
        "ona",
        "ova",
        "special",
        "movie",
        "film",
        "series",
        "tv series",
        "anime",
        "donghua",
        "drakor",
        "drama korea",
        "asian drama",
        "korea",
        "japan",
        "china",
        "indonesia",
    )

    private val multiSpace = Regex("\\s+")
    private val yearOnly = Regex("^(19|20)\\d{2}$")

    /**
     * Ubah satu string genre mentah ke bentuk kanonik Indonesia, atau null bila hanya noise teknis.
     */
    fun normalize(raw: String?): String? {
        val trimmed = raw?.trim()
            ?.replace(multiSpace, " ")
            ?.trim(',', ';', '|', '•', '/')
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val key = trimmed.lowercase()
        if (key in noiseTokens || yearOnly.matches(key) || trimmed.length > 36) return null
        exactAliases[key]?.let { return it }
        // Kapitalisasi judul yang rapi untuk istilah tak terdaftar seperti "Wuxia" / "Xianxia".
        return trimmed.split(' ').joinToString(" ") { word ->
            if (word.isEmpty()) word else word.replaceFirstChar { it.uppercaseChar() }
        }
    }

    /**
     * Normalisasi daftar genre dengan deduplikasi peka-huruf-kecil dan urutan stabil.
     */
    fun normalizeList(raws: Iterable<String>, maxCount: Int = Int.MAX_VALUE): List<String> {
        if (maxCount <= 0) return emptyList()
        val seen = LinkedHashMap<String, String>()
        for (raw in raws) {
            val clean = normalize(raw) ?: continue
            val key = clean.lowercase()
            if (key !in seen) {
                seen[key] = clean
                if (seen.size >= maxCount) break
            }
        }
        return seen.values.toList()
    }

    /** Terjemahkan judul seksi provider hanya jika tepat menamakan genre dikenal. */
    fun fromSectionTitle(raw: String?): String? {
        val clean = raw?.trim()?.replace(multiSpace, " ")?.takeIf { it.isNotEmpty() } ?: return null
        return exactAliases[clean.lowercase()]
    }

    /** Terjemahkan daftar ID genre TMDB menjadi nama genre Indonesia kanonik. */
    fun fromTmdbGenreIds(ids: Iterable<Int>): List<String> =
        normalizeList(ids.mapNotNull { tmdbGenreMap[it] })
}
