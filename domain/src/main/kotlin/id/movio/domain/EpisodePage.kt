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

    fun fromUrl(url: String): EpisodePageSignal? {
        val lower = url.trim().lowercase()
        if (lower.isEmpty()) return null
        if ("/tv/" in lower) return null

        val epsIndex = lower.indexOf("/eps/")
        if (epsIndex >= 0) {
            val afterEps = lower.substring(epsIndex + "/eps/".length)
            EpisodeMarkerParser.signalFromUrl(afterEps, allowStandaloneEpisode = true)?.let { return it }
        }

        return EpisodeMarkerParser.signalFromUrl(lower)
    }

    fun fromSearchItem(item: SourceTitle): EpisodePageSignal? {
        fromUrl(item.url)?.let { return it }
        val parsed = EpisodeMarkerParser.parse(item.name)
        val episode = parsed.episodeNumber ?: return null
        return EpisodePageSignal(season = parsed.seasonNumber, episode = episode)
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
        val bareYear = if (detail.year == null) {
            HomeTitleNormalizer.extractTrailingBareYear(detail.name)
        } else {
            null
        }
        val baseDetail = if (bareYear != null) {
            detail.copy(name = bareYear.title, year = bareYear.year)
        } else {
            detail
        }

        if (baseDetail.kind != TitleKind.MOVIE) return baseDetail
        if (baseDetail.episodes.isNotEmpty()) return baseDetail
        val dataUrl = baseDetail.dataUrl?.takeIf { it.isNotBlank() } ?: return baseDetail

        val signal = EpisodePageDetector.fromUrl(baseDetail.url)
            ?: EpisodePageDetector.fromUrl(dataUrl)
            ?: return baseDetail

        val parsedTitle = HomeTitleNormalizer.parse(baseDetail.name).cleanTitle
        val normalizedName = if (parsedTitle.isNotEmpty() && parsedTitle != baseDetail.name) {
            parsedTitle
        } else {
            baseDetail.name
        }

        return baseDetail.copy(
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
        val nextTypeRaw = if (
            item.kind == TitleKind.MOVIE &&
            EpisodePageDetector.fromSearchItem(item) != null
        ) {
            WIRE_TYPE_SERIES
        } else {
            item.typeRaw
        }

        val bareYear = if (item.year == null) {
            HomeTitleNormalizer.extractTrailingBareYear(item.name, item.providerLang)
        } else {
            null
        }

        val nextName = if (bareYear != null) {
            val parsed = HomeTitleNormalizer.parse(item.name, item.providerLang)
            if (parsed.episodeBadge == null && !parsed.isSub && !parsed.isDub) {
                bareYear.title
            } else {
                HomeTitleNormalizer.stripYearTokenPreservingMarkers(item.name, bareYear.year)
            }
        } else {
            item.name
        }
        val nextYear = bareYear?.year ?: item.year

        if (nextTypeRaw == item.typeRaw && nextName == item.name && nextYear == item.year) {
            return item
        }
        return item.copy(
            name = nextName,
            year = nextYear,
            typeRaw = nextTypeRaw,
        )
    }
}
