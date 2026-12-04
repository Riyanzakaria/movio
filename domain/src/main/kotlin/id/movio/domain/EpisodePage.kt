package id.movio.domain

/**
 * Sinyal halaman episode tunggal yang terdeteksi dari URL atau item hasil cari/beranda.
 */
data class EpisodePageSignal(
    val season: Int?,
    val episode: Int,
)

/**
 * Detektor murni halaman episode dari URL atau item katalog yang oleh plugin
 * pihak ketiga dikembalikan sebagai respons film tunggal.
 */
object EpisodePageDetector {

    private val seasonEpisodeRegex = Regex(
        """(?<![a-z0-9])season[-_ ]?(\d{1,2})[-_ ]episode[-_ ]?(\d{1,4})(?!\d)""",
    )
    private val singleEpisodeRegex = Regex(
        """(?<![a-z0-9])episode[-_ ]?(\d{1,4})(?!\d)""",
    )
    private val compactRegex = Regex(
        """(?<![a-z0-9])s(\d{1,2})e(\d{1,4})(?![a-z0-9])""",
    )
    private val nameSeasonRegex = Regex("""(?i)\bseason\s*(\d{1,2})\b""")

    fun fromUrl(url: String): EpisodePageSignal? {
        val lower = url.trim().lowercase()
        if (lower.isEmpty()) return null
        if ("/tv/" in lower) return null

        val epsIndex = lower.indexOf("/eps/")
        if (epsIndex >= 0) {
            val afterEps = lower.substring(epsIndex + "/eps/".length)
            matchSeasonEpisode(afterEps)?.let { return it }
            singleEpisodeRegex.find(afterEps)?.let { match ->
                val ep = match.groupValues[1].toIntOrNull() ?: return null
                return EpisodePageSignal(season = null, episode = ep)
            }
        }

        matchSeasonEpisode(lower)?.let { return it }

        compactRegex.find(lower)?.let { match ->
            val season = match.groupValues[1].toIntOrNull() ?: return null
            val episode = match.groupValues[2].toIntOrNull() ?: return null
            return EpisodePageSignal(season = season, episode = episode)
        }

        return null
    }

    fun fromSearchItem(item: SourceTitle): EpisodePageSignal? {
        fromUrl(item.url)?.let { return it }
        val badge = HomeTitleNormalizer.parse(item.name, item.providerLang).episodeBadge ?: return null
        val episode = badge.removePrefix("Ep.").trim().toIntOrNull() ?: return null
        val season = nameSeasonRegex.find(item.name)?.groupValues?.get(1)?.toIntOrNull()
        return EpisodePageSignal(season = season, episode = episode)
    }

    private fun matchSeasonEpisode(text: String): EpisodePageSignal? {
        val match = seasonEpisodeRegex.find(text) ?: return null
        val season = match.groupValues[1].toIntOrNull() ?: return null
        val episode = match.groupValues[2].toIntOrNull() ?: return null
        return EpisodePageSignal(season = season, episode = episode)
    }
}

/**
 * Normalizer murni yang meluruskan entri halaman episode tunggal bermodus
 * film menjadi entri serial dengan tepat satu episode tanpa mengarang daftar
 * episode atau mengubah permukaan UI.
 */
object EpisodePageNormalizer {

    private const val WIRE_TYPE_SERIES = "TvSeries"

    fun normalizeDetail(detail: TitleDetailData): TitleDetailData {
        if (detail.kind != TitleKind.MOVIE) return detail
        if (detail.episodes.isNotEmpty()) return detail
        val dataUrl = detail.dataUrl?.takeIf { it.isNotBlank() } ?: return detail

        val signal = EpisodePageDetector.fromUrl(detail.url)
            ?: EpisodePageDetector.fromUrl(dataUrl)
            ?: return detail

        val parsedTitle = HomeTitleNormalizer.parse(detail.name).cleanTitle
        val normalizedName = if (parsedTitle.isNotEmpty() && parsedTitle != detail.name) {
            parsedTitle
        } else {
            detail.name
        }

        return detail.copy(
            name = normalizedName,
            typeRaw = WIRE_TYPE_SERIES,
            episodes = listOf(
                EpisodeData(
                    data = dataUrl,
                    name = null,
                    season = signal.season,
                    episode = signal.episode,
                    posterUrl = null,
                ),
            ),
            dataUrl = null,
        )
    }

    fun normalizeSearchItem(item: SourceTitle): SourceTitle {
        if (item.kind != TitleKind.MOVIE) return item
        if (EpisodePageDetector.fromSearchItem(item) == null) return item
        return item.copy(typeRaw = WIRE_TYPE_SERIES)
    }
}
