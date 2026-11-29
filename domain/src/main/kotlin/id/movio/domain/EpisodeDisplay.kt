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
 * Nama mentah di lapangan berantakan: mengulang nama seri penuh, mengulang
 * kata "Episode N", dan membawa sufiks seperti "Subtitle Indonesia"
 * (contoh nyata: "Black Clover Season 2 Episode 1 Subtitle Indonesia"
 * untuk seri "Black Clover Season 2"). Tampil apa adanya, daftar episode
 * menjadi bising dan memakan layar. Di sini nama itu diurai menjadi
 * nomor + sisa judul yang benar-benar baru; sufiks subtitle Indonesia
 * menjadi penanda boolean yang digambar UI sebagai lencana "Sub".
 */
object EpisodeNormalizer {
    private val subMarker = Regex(
        "(?i)\\b(subtitle indonesia|subtitles indonesia|sub indonesia|subtitle indo|sub indo)\\b",
    )
    private val episodeWord = Regex("(?i)\\bepisode\\s*(\\d+)\\b")
    private val seasonWord = Regex("(?i)\\bseason\\s*\\d+\\b")
    private val separators = Regex("^[\\s\\-—–:·|/]+|[\\s\\-—–:·|/]+$")

    fun display(seriesName: String, episode: EpisodeData, fallbackNumber: Int? = null): EpisodeDisplay {
        var name = episode.name?.trim().orEmpty()
        val indonesianSub = subMarker.containsMatchIn(name)
        if (indonesianSub) name = name.replace(subMarker, " ")

        var number = episode.episode
        episodeWord.find(name)?.let { match ->
            if (number == null) number = match.groupValues[1].toIntOrNull()
        }
        number = number ?: fallbackNumber

        val series = seriesName.trim()
        if (series.isNotEmpty()) {
            val at = name.lowercase().indexOf(series.lowercase())
            if (at >= 0) {
                name = name.substring(0, at) + " " + name.substring(at + series.length)
            }
        }

        name = name.replace(episodeWord, " ")
        name = name.replace(seasonWord, " ")
        name = name.replace(Regex("\\s+"), " ").replace(separators, "")

        return EpisodeDisplay(number = number, title = name, indonesianSub = indonesianSub)
    }
}
