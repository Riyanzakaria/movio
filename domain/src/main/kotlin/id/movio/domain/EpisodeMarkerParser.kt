package id.movio.domain

data class EpisodeMarkerParse(
    val cleanedTitle: String,
    val episodeNumber: Int? = null,
    val seasonNumber: Int? = null,
    val weakTrailingNumber: Int? = null,
    val markerText: String? = null,
    val seriesPrefix: String? = null,
)

data class WeakEpisodeSeriesName(
    val seriesName: String,
    val number: Int,
    val isPart: Boolean = false,
)

/**
 * Shared recognition and removal of episode, season, and release markers in
 * provider titles. A bare trailing number is reported but deliberately kept
 * in [EpisodeMarkerParse.cleanedTitle] until a group confirms it as an episode.
 */
object EpisodeMarkerParser {

    private const val RELEASE_TAG_PATTERN =
        """batch|tamat|end|ova|ona|raw|sub\s*indo|dub\s*indo|indonesia|bd|hd|uncensored"""

    private val seasonEpisode = Regex(
        """(?i)(?<![a-z0-9])season[-_ ]?(\d{1,2})[-_ ]episode[-_ ]?(\d{1,4})(?!\d)""",
    )
    private val compactSeasonEpisode = Regex(
        """(?i)(?<![a-z0-9])s(\d{1,2})\s*e(\d{1,4})(?![a-z0-9])""",
    )
    private val episodeWord = Regex(
        """(?i)(?<![a-z0-9])(?:episode|ep\.?)[-_ ]*(\d{1,4})(?!\d)""",
    )
    private val trailingEpisode = Regex(
        """(?i)\s*(?:[-—–:|/]\s*)?(?:\bepisode\b|\bep\.?)\s*(\d{1,4})(?:\s*(?:[-–~&,/]|sd|s\.d\.?)\s*\d{1,4})*(?:\s*(?:sub(?:title)?\s*indo(?:nesia)?|dub(?:bing)?\s*indo(?:nesia)?|indonesia|indo|tamat|end|ova|batch|raw|\[(?:$RELEASE_TAG_PATTERN)]))*\s*$""",
    )
    private val taggedTrailingEpisode = Regex(
        """(?i)\b(?:$RELEASE_TAG_PATTERN)\s*[-—–]\s*(\d{1,4})\s*$""",
    )
    private val bracketReleaseTag = Regex(
        """(?i)\[(?:$RELEASE_TAG_PATTERN)]""",
    )
    private val trailingSeason = Regex(
        """(?i)\s*(?:[-—–:|/]\s*)?(?:\b(?:season|musim)\s*(\d{1,2})\b|\bS0?(\d{1,2})\b)\s*$""",
    )
    private val weakTrailingNumber = Regex("""\s*[-—–]\s*(\d{1,4})\s*$""")
    private val trailingPart = Regex("""(?i)(?:[\s_-]+)part[\s_-]*(\d{1,2})\s*$""")
    private val multipleSpaces = Regex("""\s+""")

    fun parse(raw: String): EpisodeMarkerParse {
        val compactMatches = compactSeasonEpisode.findAll(raw).toList()
        val seasonEpisodeMatch = seasonEpisode.find(raw)
        val compact = compactMatches.firstOrNull()
        val tagged = taggedTrailingEpisode.find(raw)
        val trailingWord = trailingEpisode.find(raw)
        val inlineWord = episodeWord.find(raw)
        val selectedMarker = seasonEpisodeMatch ?: compact ?: tagged ?: trailingWord ?: inlineWord
        val hasEpisodeMarker = selectedMarker != null

        val episode = seasonEpisodeMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
            ?: compact?.groupValues?.getOrNull(2)?.toIntOrNull()
            ?: tagged?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: trailingWord?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: inlineWord?.groupValues?.getOrNull(1)?.toIntOrNull()
        val season = seasonEpisodeMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: compact?.groupValues?.getOrNull(1)?.toIntOrNull()
        val trailingSeasonMatch = trailingSeason.find(raw)
        val trailingSeasonNumber = trailingSeasonMatch?.groupValues
            ?.drop(1)
            ?.firstOrNull { it.isNotEmpty() }
            ?.toIntOrNull()

        var cleaned = raw
        if (seasonEpisodeMatch != null) cleaned = cleaned.replace(seasonEpisode, " ")
        if (compactMatches.isNotEmpty()) cleaned = cleaned.replace(compactSeasonEpisode, " ")
        when {
            tagged != null -> cleaned = cleaned.removeRange(tagged.range)
            trailingWord != null -> cleaned = cleaned.removeRange(trailingWord.range)
            inlineWord != null -> cleaned = cleaned.removeRange(inlineWord.range)
        }
        if (hasEpisodeMarker) {
            trailingPart.find(cleaned)?.let { cleaned = cleaned.removeRange(it.range) }
        }
        cleaned = cleaned
            .replace(bracketReleaseTag, " ")
            .replace(trailingSeason, " ")
            .replace(multipleSpaces, " ")
            .trim(' ', '-', '—', '–', ':', '|', '/')

        val markerText = when {
            seasonEpisodeMatch != null -> seasonEpisodeMatch.value
            compact != null -> compact.value
            tagged != null -> tagged.value
            trailingWord != null -> trailingWord.value
            inlineWord != null -> inlineWord.value
            else -> null
        }
        val seriesPrefix = selectedMarker?.let { match ->
            raw.substring(0, match.range.first)
                .trim()
                .trimEnd('-', '—', '–', ':', '|', '/')
                .takeIf { it.isNotBlank() }
        }
        val weakNumber = if (episode == null) {
            weakTrailingNumber.find(raw)?.groupValues?.get(1)?.toIntOrNull()
        } else {
            null
        }

        return EpisodeMarkerParse(
            cleanedTitle = cleaned,
            episodeNumber = episode,
            seasonNumber = season ?: trailingSeasonNumber,
            weakTrailingNumber = weakNumber,
            markerText = markerText,
            seriesPrefix = seriesPrefix,
        )
    }

    /** Recognize episode markers in URL text without interpreting bare numbers. */
    fun signalFromUrl(text: String, allowStandaloneEpisode: Boolean = false): EpisodePageSignal? {
        seasonEpisode.find(text)?.let { match ->
            return EpisodePageSignal(
                season = match.groupValues[1].toIntOrNull(),
                episode = match.groupValues[2].toIntOrNull() ?: return null,
            )
        }
        compactSeasonEpisode.find(text)?.let { match ->
            return EpisodePageSignal(
                season = match.groupValues[1].toIntOrNull(),
                episode = match.groupValues[2].toIntOrNull() ?: return null,
            )
        }
        if (allowStandaloneEpisode) {
            episodeWord.find(text)?.let { match ->
                return EpisodePageSignal(
                    season = null,
                    episode = match.groupValues[1].toIntOrNull() ?: return null,
                )
            }
        }
        return null
    }

    fun weakSeriesNameOf(raw: String): WeakEpisodeSeriesName? {
        val parsed = parse(raw)
        val part = trailingPart.find(raw)
        if (part != null && parsed.episodeNumber == null) {
            val name = raw.removeRange(part.range)
                .replace(multipleSpaces, " ")
                .trim(' ', '-', '—', '–', ':', '|', '/')
            val number = part.groupValues[1].toIntOrNull() ?: return null
            return name.takeIf { it.isNotBlank() }?.let {
                WeakEpisodeSeriesName(seriesName = it, number = number, isPart = true)
            }
        }
        val number = parsed.weakTrailingNumber ?: return null
        val name = weakTrailingNumber.replace(raw, "")
            .replace(multipleSpaces, " ")
            .trim(' ', '-', '—', '–', ':', '|', '/')
        return name.takeIf { it.isNotBlank() }?.let { WeakEpisodeSeriesName(it, number) }
    }
}
