package id.movio.domain

import kotlin.math.abs
import kotlin.math.max

/** Jenis media di TMDB untuk memperketat kecocokan Film vs Serial/Anime. */
enum class TmdbMediaType {
    MOVIE,
    TV,
}

/** Kandidat hasil pencarian TMDB sebelum verifikasi skor ketat. */
data class TmdbCandidate(
    val tmdbId: Int,
    val mediaType: TmdbMediaType,
    val title: String,
    val originalTitle: String? = null,
    val releaseYear: Int? = null,
    val overview: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val voteAverage: Double? = null,
    val genres: List<String> = emptyList(),
)

data class TmdbCastMember(
    val name: String,
    val character: String? = null,
    val profileUrl: String? = null,
)

data class TmdbEpisodeInfo(
    val season: Int,
    val episode: Int,
    val name: String? = null,
    val overview: String? = null,
    val stillUrl: String? = null,
)

/** Data tampilan saja dari TMDB — sumber tontonan tetap berasal dari provider. */
data class TmdbEnrichment(
    val tmdbId: Int,
    val mediaType: TmdbMediaType,
    val title: String,
    val releaseYear: Int? = null,
    val backdropUrl: String? = null,
    val posterUrl: String? = null,
    val overview: String? = null,
    val voteAverage: Double? = null,
    val genres: List<String> = emptyList(),
    val youtubeTrailerKey: String? = null,
    val youtubeTrailerUrl: String? = null,
    val cast: List<TmdbCastMember> = emptyList(),
    val seasonCount: Int? = null,
    val episodesBySeason: Map<Int, List<TmdbEpisodeInfo>> = emptyMap(),
)

/**
 * Pencocok judul Movio ke kandidat TMDB secara konservatif agar tampilan tidak salah tempel.
 * Mengutamakan jenis media yang selaras, kesamaan judul setelah normalisasi musim, dan jarak tahun.
 */
object TmdbMatcher {

    private val seasonMarker = Regex(
        """(?i)\b(season\s*\d+|s\d{1,2}|\d+(?:st|nd|rd|th)\s+season|part\s*\d+|cour\s*\d+)\b""",
    )
    private val nonAlphaNum = Regex("[^a-z0-9\\s]+")
    private val multiSpace = Regex("\\s+")

    /** Bersihkan judul untuk perbandingan pencocokan lintas bahasa / musim. */
    fun comparableTitle(raw: String): String {
        val cleaned = TitleNameCleaner.clean(raw).name
            .replace(seasonMarker, " ")
            .lowercase()
            .replace(nonAlphaNum, " ")
            .replace(multiSpace, " ")
            .trim()
        return cleaned
    }

    /** Pilih satu kandidat terbaik atau null bila tidak ada yang lolos ambang konservatif. */
    fun bestMatch(
        queryName: String,
        queryYear: Int?,
        kind: TitleKind,
        candidates: List<TmdbCandidate>,
    ): TmdbCandidate? {
        if (candidates.isEmpty()) return null
        val qNorm = comparableTitle(queryName)
        if (qNorm.isBlank()) return null
        val qHasSeason = seasonMarker.containsMatchIn(queryName)

        var bestCandidate: TmdbCandidate? = null
        var bestScore = Double.NEGATIVE_INFINITY

        for (candidate in candidates) {
            if (!kindCompatible(kind, candidate.mediaType)) continue

            val titleScore = max(
                similarity(qNorm, comparableTitle(candidate.title)),
                candidate.originalTitle?.let { similarity(qNorm, comparableTitle(it)) } ?: 0.0,
            )
            if (titleScore < 0.72) continue

            if (queryYear != null && candidate.releaseYear != null) {
                val gap = abs(queryYear - candidate.releaseYear)
                // Seri anime musiman sering menulis tahun musim ke-2/ke-3 yang jauh dari musim ke-1.
                if (gap > 1 && !(qHasSeason && candidate.mediaType == TmdbMediaType.TV && titleScore >= 0.95)) {
                    continue
                }
            }

            var total = titleScore * 100.0
            if (preferredMediaType(kind) == candidate.mediaType) total += 12.0
            if (queryYear != null && candidate.releaseYear != null) {
                val gap = abs(queryYear - candidate.releaseYear)
                total += when (gap) {
                    0 -> 15.0
                    1 -> 8.0
                    else -> -5.0
                }
            }
            if (!candidate.backdropUrl.isNullOrBlank()) total += 3.0
            if ((candidate.voteAverage ?: 0.0) > 0.0) total += 1.0

            if (total > bestScore) {
                bestScore = total
                bestCandidate = candidate
            }
        }
        return bestCandidate
    }

    private fun preferredMediaType(kind: TitleKind): TmdbMediaType? = when (kind) {
        TitleKind.MOVIE -> TmdbMediaType.MOVIE
        TitleKind.SERIES, TitleKind.ANIME, TitleKind.ASIAN_DRAMA, TitleKind.CARTOON -> TmdbMediaType.TV
        TitleKind.LIVE, TitleKind.TORRENT, TitleKind.ADULT, TitleKind.OTHER -> null
    }

    private fun kindCompatible(kind: TitleKind, type: TmdbMediaType): Boolean = when (kind) {
        TitleKind.MOVIE -> type == TmdbMediaType.MOVIE
        TitleKind.SERIES, TitleKind.ASIAN_DRAMA -> type == TmdbMediaType.TV
        // Anime/Kartun bisa berupa film lepas di halaman tren/genre.
        TitleKind.ANIME, TitleKind.CARTOON -> true
        TitleKind.OTHER -> true
        TitleKind.LIVE, TitleKind.TORRENT, TitleKind.ADULT -> false
    }

    internal fun similarity(a: String, b: String): Double {
        if (a.isBlank() || b.isBlank()) return 0.0
        if (a == b) return 1.0
        val tokensA = a.split(' ').filter { it.isNotEmpty() }.toSet()
        val tokensB = b.split(' ').filter { it.isNotEmpty() }.toSet()
        val tokenScore = if (tokensA.isEmpty() || tokensB.isEmpty()) {
            0.0
        } else {
            val inter = tokensA.intersect(tokensB).size.toDouble()
            val union = tokensA.union(tokensB).size.toDouble()
            inter / union
        }
        val dist = levenshtein(a, b)
        val editScore = 1.0 - dist.toDouble() / max(a.length, b.length).toDouble()
        val containsBoost = if (
            minLengthRatio(a, b) >= 0.72 && (a.contains(b) || b.contains(a))
        ) {
            0.82
        } else {
            0.0
        }
        return max(editScore, max(tokenScore * 0.95, containsBoost))
    }

    private fun minLengthRatio(a: String, b: String): Double =
        minOf(a.length, b.length).toDouble() / max(a.length, b.length).toDouble()

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in a.indices) {
            curr[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                curr[j + 1] = minOf(
                    curr[j] + 1,
                    prev[j + 1] + 1,
                    prev[j] + cost,
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}

/** Ekstrak nomor musim dan cari episode TMDB yang cocok untuk pemetaan sampul. */
object TmdbSeasonExtractor {

    private val seasonRegexes = listOf(
        Regex("""(?i)\bseason\s*(\d{1,2})\b"""),
        Regex("""(?i)\bs(\d{1,2})\b"""),
        Regex("""(?i)\b(\d{1,2})(?:st|nd|rd|th)\s+season\b"""),
    )

    fun seasonNumber(seriesTitle: String, episode: EpisodeData): Int {
        episode.season?.takeIf { it > 0 }?.let { return it }
        for (regex in seasonRegexes) {
            val match = regex.find(seriesTitle)
            if (match != null) {
                match.groupValues[1].toIntOrNull()?.takeIf { it > 0 }?.let { return it }
            }
        }
        return 1
    }

    fun findEpisodeInfo(
        enrichment: TmdbEnrichment?,
        seriesTitle: String,
        episode: EpisodeData,
        resolvedEpisodeNumber: Int,
    ): TmdbEpisodeInfo? {
        if (enrichment == null || enrichment.episodesBySeason.isEmpty()) return null
        val targetSeason = seasonNumber(seriesTitle, episode)
        val primaryList = enrichment.episodesBySeason[targetSeason]
        primaryList?.firstOrNull { it.episode == resolvedEpisodeNumber }?.let { return it }
        // Cadangan bila seri dicatat provider sebagai musim lanjutan tapi penomoran episode absolut.
        if (targetSeason > 1) {
            var remaining = resolvedEpisodeNumber
            for (season in enrichment.episodesBySeason.keys.sorted()) {
                val list = enrichment.episodesBySeason[season].orEmpty()
                if (remaining <= list.size && list.isNotEmpty()) {
                    list.firstOrNull { it.episode == remaining }?.let { return it }
                }
                remaining -= list.size
            }
        }
        return null
    }
}

/** Rantai 5 lapis sampul episode sesuai dokumen riset sampul episode. */
enum class EpisodeCoverLayer {
    TMDB_STILL,
    LOCAL_FRAME,
    PROVIDER_EPISODE,
    SERIES_POSTER_16X9,
    POSTER_MACHINE,
}

data class EpisodeCoverChoice(
    val layer: EpisodeCoverLayer,
    val imageUrl: String?,
    val localFilePath: String?,
    val crop16x9: Boolean,
)

object EpisodeCoverChain {
    fun resolve(
        tmdbStillUrl: String?,
        localFramePath: String?,
        providerEpisodePosterUrl: String?,
        seriesPosterUrl: String?,
    ): EpisodeCoverChoice = when {
        !tmdbStillUrl.isNullOrBlank() -> EpisodeCoverChoice(
            layer = EpisodeCoverLayer.TMDB_STILL,
            imageUrl = tmdbStillUrl,
            localFilePath = null,
            crop16x9 = true,
        )
        !localFramePath.isNullOrBlank() -> EpisodeCoverChoice(
            layer = EpisodeCoverLayer.LOCAL_FRAME,
            imageUrl = null,
            localFilePath = localFramePath,
            crop16x9 = true,
        )
        !providerEpisodePosterUrl.isNullOrBlank() -> EpisodeCoverChoice(
            layer = EpisodeCoverLayer.PROVIDER_EPISODE,
            imageUrl = providerEpisodePosterUrl,
            localFilePath = null,
            crop16x9 = true,
        )
        !seriesPosterUrl.isNullOrBlank() -> EpisodeCoverChoice(
            layer = EpisodeCoverLayer.SERIES_POSTER_16X9,
            imageUrl = seriesPosterUrl,
            localFilePath = null,
            crop16x9 = true,
        )
        else -> EpisodeCoverChoice(
            layer = EpisodeCoverLayer.POSTER_MACHINE,
            imageUrl = null,
            localFilePath = null,
            crop16x9 = false,
        )
    }
}
