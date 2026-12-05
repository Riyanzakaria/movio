package id.movio.domain

/**
 * Bentuk tampil satu episode sesudah dinormalisasi: nomor terpisah,
 * judul pendek yang bersih, dan penanda subtitle Indonesia. UI menggambar
 * persis bentuk ini — tidak ada pemotongan atau pembersihan di lapisan UI.
 */
data class EpisodeDisplay(
    val number: Int?,
    val title: String,
    val indonesianSub: Boolean,
)

/**
 * Membersihkan nama episode mentah dari provider sebelum tampil.
 *
 * Nama mentah di lapangan berantakan: mengulang nama seri (sering dalam
 * bentuk panjangnya, sementara halaman detail hanya membawa nama
 * pendek), mengulang kata "Episode N", dan membawa sufiks seperti
 * "Subtitle Indonesia" (contoh nyata: "Black Clover Season 2 Episode 1
 * Subtitle Indonesia" untuk seri "Black Clover Season 2"). Tampil apa
 * adanya, daftar episode menjadi bising dan memakan layar. Di sini nama
 * itu diurai menjadi nomor + sisa judul yang benar-benar baru; sufiks
 * subtitle Indonesia menjadi penanda boolean yang digambar UI sebagai
 * lencana "Sub".
 *
 * Kunci penguraiannya: judul episode yang asli hampir selalu hidup
 * SESUDAH kata "Episode N" ("Episode 2 — Saksi Terakhir"); yang sebelum
 * kata itu adalah wilayah nama seri, berapa pun panjangnya. Jadi judul
 * diambil dari sufiks sesudah nomor, dan prefiks hanya dipakai sebagai
 * cadangan bila sufiks kosong. Entri batch membawa rentang sesudah
 * nomornya ("Episode 1 – 25 (Part 1)") — itu bukan judul, melainkan
 * keterangan rentang, dan dibentuk ulang menjadi "hingga 25 (Part 1)".
 */
object EpisodeNormalizer {
    private val subMarker = Regex(
        "(?i)\\b(subtitle indonesia|subtitles indonesia|sub indonesia|subtitle indo|sub indo)\\b",
    )
    private val episodeWord = Regex("(?i)\\bepisode\\s*(\\d+)\\b")
    private val seasonWord = Regex("(?i)\\bseason\\s*\\d+\\b")
    private val batchMarker = Regex("(?i)\\[batch\\]|\\(batch\\)")
    private val separators = Regex("^[\\s\\-—–:·|/]+|[\\s\\-—–:·|/]+$")
    private val rangeSuffix = Regex(
        """^[\s\-—–:·|/]*(\d{1,4})\s*(\(\s*part[^)]*\))?\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val trailingPart = Regex("""\s*\(\s*part[^)]*\)\s*$""", RegexOption.IGNORE_CASE)

    fun display(seriesName: String, episode: EpisodeData, fallbackNumber: Int? = null): EpisodeDisplay {
        var name = episode.name?.trim().orEmpty()
        val indonesianSub = subMarker.containsMatchIn(name)
        if (indonesianSub) name = name.replace(subMarker, " ")
        name = name.replace(batchMarker, " ")

        var number = episode.episode
        val episodeMatch = episodeWord.find(name)
        if (number == null && episodeMatch != null) {
            number = episodeMatch.groupValues[1].toIntOrNull()
        }
        number = number ?: fallbackNumber

        val title = if (episodeMatch != null) {
            val suffix = cleanSegment(name.substring(episodeMatch.range.last + 1))
            if (suffix.isNotBlank()) {
                suffix
            } else {
                cleanStandalone(name.substring(0, episodeMatch.range.first), seriesName)
            }
        } else {
            cleanStandalone(name, seriesName)
        }

        return EpisodeDisplay(number = number, title = title, indonesianSub = indonesianSub)
    }

    /** Buang kemunculan nama seri (persis) dari segmen nama episode. */
    private fun removeSeries(segment: String, seriesName: String): String {
        val series = seriesName.trim()
        var out = segment
        if (series.isNotEmpty()) {
            val at = out.lowercase().indexOf(series.lowercase())
            if (at >= 0) {
                out = out.substring(0, at) + " " + out.substring(at + series.length)
            }
        }
        return out
    }

    /**
     * Bersihkan segmen yang berdiri sendiri sebagai nama episode (bukan
     * sufiks sesudah nomor): buang nama seri, lalu buang sisa nama
     * panjang seri yang tertinggal sesudah nama pendeknya terpotong —
     * "Boruto: Naruto Next Generations" dengan seri "Boruto" menyisakan
     * ": Naruto Next Generations", dan seluruh sisa itu wilayah seri,
     * bukan judul. Sisa sesudah titik dua hanya dibuang bila bentuknya
     * nama panjang (tiga kata atau lebih); judul pendek yang sah tidak
     * disentuh.
     */
    private fun cleanStandalone(segment: String, seriesName: String): String {
        var seg = removeSeries(segment, seriesName)
        val lead = seg.trimStart()
        if (lead.startsWith(":")) {
            val after = lead.substring(1).trim()
            val words = after.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.size >= 3) seg = ""
        }
        return cleanSegment(seg)
    }

    /**
     * Bersihkan satu segmen menjadi judul tampil: kata musim dibuang,
     * rentang batch dibentuk ulang menjadi keterangan "hingga N", grup
     * "(Part N)" di ekor dibuang, dan pemisah di tepi dibuang.
     */
    private fun cleanSegment(raw: String): String {
        var name = raw.replace(seasonWord, " ")
        name = name.replace(Regex("\\s+"), " ").replace(separators, "")

        // Sufiks yang seluruhnya rentang batch: "25 (Part 1)" dari
        // "Episode 1 – 25 (Part 1)" — bentuk ulang sebagai keterangan.
        val range = rangeSuffix.find(name)
        if (range != null) {
            val end = range.groupValues[1]
            val part = range.groupValues[2].takeIf { it.isNotBlank() }
                ?.replace(Regex("\\s+"), " ")
            return listOfNotNull("hingga $end", part).joinToString(" ")
        }

        // Grup "(Part N)" yang menempel di ekor judul asli bukan judul.
        name = name.replace(trailingPart, "").replace(separators, "")
        return name
    }
}
