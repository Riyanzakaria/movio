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
    val alternativeTitles: List<String> = emptyList(),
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
    val seasonCounts: Map<Int, Int> = emptyMap(),
)

/**
 * Pencocok judul Movio ke kandidat TMDB secara konservatif agar tampilan tidak salah tempel.
 * Mengutamakan jenis media yang selaras, kesamaan judul setelah normalisasi musim, dan jarak tahun.
 */
object TmdbMatcher {

    private val seasonMarker = Regex(
        """(?i)\b(season\s*(?:\d{1,2}|i{1,3}|iv|v)|musim\s*\d{1,2}|s0?\d{1,2}|\d{1,2}(?:st|nd|rd|th)\s+season|part\s*(?:\d{1,2}|i{1,3}|iv)|cour\s*\d{1,2})\b""",
    )
    private val nonAlphaNum = Regex("[^a-z0-9\\s]+")
    private val multiSpace = Regex("\\s+")
    private val trailingSeparators = Regex("""[\s\-—–:|/]+$""")

    /** Bersihkan judul untuk perbandingan pencocokan lintas bahasa / musim. */
    fun comparableTitle(raw: String): String {
        val base = HomeTitleNormalizer.parse(raw).cleanTitle
        val cleaned = base
            .replace(seasonMarker, " ")
            .lowercase()
            .replace(nonAlphaNum, " ")
            .replace(multiSpace, " ")
            .trim()
        return cleaned
    }

    /** Bentuk kueri pencarian TMDB dengan tanda hubung tetap utuh ("Sasaki to Pii-chan"). */
    fun searchQuery(raw: String): String {
        val base = HomeTitleNormalizer.parse(raw).cleanTitle
        val stripped = base
            .replace(seasonMarker, " ")
            .replace(multiSpace, " ")
            .replace(trailingSeparators, "")
            .trim('-', '—', '–', ':', '|', '/', ' ')
        return stripped.ifBlank { comparableTitle(raw) }
    }

    /** Pisahkan tahun telanjang di ekor kueri (mis. "Dexter 2006" -> "Dexter", 2006). */
    fun splitTrailingYearQuery(query: String): HomeTitleNormalizer.TrailingYearSplit? =
        HomeTitleNormalizer.extractTrailingBareYear(query)

    /** Daftar kueri cadangan terurut (tanpa tahun telanjang dan/atau tanpa subjudul) bila kueri penuh kosong. */
    fun fallbackQueries(query: String): List<String> = buildList {
        val withoutYear = splitTrailingYearQuery(query)?.title
            ?.takeIf { !it.equals(query, ignoreCase = true) }
        if (withoutYear != null) {
            add(withoutYear)
        }
        fallbackBaseQuery(query)?.let { add(it) }
        if (withoutYear != null) {
            fallbackBaseQuery(withoutYear)?.let { add(it) }
        }
    }.distinct()

    /** Kueri dasar sebelum subjudul (":" atau " - ") atau tanpa tahun telanjang di ekor bila kueri penuh tidak menemukan hasil. */
    fun fallbackBaseQuery(query: String): String? {
        val colonIdx = query.indexOf(':')
        val dashIdx = query.indexOf(" - ")
        val cut = listOf(colonIdx, dashIdx).filter { it > 2 }.minOrNull()
        if (cut != null) {
            val prefix = query.substring(0, cut).trim()
            if (prefix.length >= 3 && !prefix.equals(query, ignoreCase = true)) return prefix
        }
        val withoutYear = splitTrailingYearQuery(query)?.title
        return withoutYear?.takeIf { !it.equals(query, ignoreCase = true) }
    }

    /** Pilih satu kandidat terbaik atau null bila tidak ada yang lolos ambang konservatif. */
    fun bestMatch(
        queryName: String,
        queryYear: Int?,
        kind: TitleKind,
        candidates: List<TmdbCandidate>,
    ): TmdbCandidate? {
        if (candidates.isEmpty()) return null
        val qHasSeason = seasonMarker.containsMatchIn(queryName)
        findBestCandidateMatch(queryName, queryYear, kind, candidates, qHasSeason)?.let { return it }

        val trailingSplit = HomeTitleNormalizer.extractTrailingBareYear(queryName) ?: return null
        if (queryYear != null && queryYear != trailingSplit.year) return null
        return findBestCandidateMatch(
            queryName = trailingSplit.title,
            queryYear = queryYear ?: trailingSplit.year,
            kind = kind,
            candidates = candidates,
            qHasSeason = qHasSeason,
        )
    }

    private fun findBestCandidateMatch(
        queryName: String,
        queryYear: Int?,
        kind: TitleKind,
        candidates: List<TmdbCandidate>,
        qHasSeason: Boolean,
    ): TmdbCandidate? {
        val qNorm = comparableTitle(queryName)
        if (qNorm.isBlank()) return null

        var bestCandidate: TmdbCandidate? = null
        var bestScore = Double.NEGATIVE_INFINITY

        for (candidate in candidates) {
            if (!kindCompatible(kind, candidate.mediaType)) continue

            var titleScore = max(
                similarity(qNorm, comparableTitle(candidate.title)),
                candidate.originalTitle?.let { similarity(qNorm, comparableTitle(it)) } ?: 0.0,
            )
            for (alt in candidate.alternativeTitles) {
                val altNorm = comparableTitle(alt)
                if (altNorm.isNotEmpty()) {
                    titleScore = max(titleScore, similarity(qNorm, altNorm))
                }
            }
            if (titleScore < 0.72) continue

            if (queryYear != null && candidate.releaseYear != null) {
                val gap = abs(queryYear - candidate.releaseYear)
                // Seri anime musiman sering menulis tahun musim ke-2/ke-3 yang jauh dari musim ke-1.
                if (gap > 1 && !(qHasSeason && candidate.mediaType == TmdbMediaType.TV && titleScore >= 0.80)) {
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
        Regex("""(?i)\bmusim\s*(\d{1,2})\b"""),
        Regex("""(?i)\bs0?(\d{1,2})\b"""),
        Regex("""(?i)\b(\d{1,2})(?:st|nd|rd|th)\s+season\b"""),
    )
    private val romanSeasonRegex = Regex("""(?i)\bseason\s+(ii|iii|iv|v)\b""")

    fun seasonNumber(seriesTitle: String, episode: EpisodeData): Int {
        episode.season?.takeIf { it > 0 }?.let { return it }
        for (regex in seasonRegexes) {
            val match = regex.find(seriesTitle)
            if (match != null) {
                match.groupValues[1].toIntOrNull()?.takeIf { it > 0 }?.let { return it }
            }
        }
        romanSeasonRegex.find(seriesTitle)?.let { match ->
            return when (match.groupValues[1].uppercase()) {
                "II" -> 2
                "III" -> 3
                "IV" -> 4
                "V" -> 5
                else -> 1
            }
        }
        return 1
    }

    /** Kumpulkan semua nomor musim yang dirujuk daftar episode dan judul seri. */
    fun referencedSeasons(seriesTitle: String, episodes: List<EpisodeData>): Set<Int> {
        val out = linkedSetOf(1)
        val fromTitle = seasonRegexes.firstNotNullOfOrNull { it.find(seriesTitle)?.groupValues?.getOrNull(1)?.toIntOrNull() }
            ?: romanSeasonRegex.find(seriesTitle)?.let {
                when (it.groupValues[1].uppercase()) {
                    "II" -> 2
                    "III" -> 3
                    "IV" -> 4
                    "V" -> 5
                    else -> null
                }
            }
        if (fromTitle != null && fromTitle > 0) out += fromTitle
        for (ep in episodes) {
            ep.season?.takeIf { it > 0 }?.let { out += it }
        }
        return out
    }

    fun findEpisodeInfo(
        enrichment: TmdbEnrichment?,
        seriesTitle: String,
        episode: EpisodeData,
        resolvedEpisodeNumber: Int,
    ): TmdbEpisodeInfo? {
        if (enrichment == null || enrichment.episodesBySeason.isEmpty() || resolvedEpisodeNumber <= 0) return null
        val targetSeason = seasonNumber(seriesTitle, episode)
        val primaryList = enrichment.episodesBySeason[targetSeason]
        primaryList?.firstOrNull { it.episode == resolvedEpisodeNumber }?.let { return it }

        // Bila musim target ada dan memang punya episode tetapi nomor ini belum masuk/di luar batas,
        // cek apakah penomorannya absolut lintas musim TMDB.
        val maxSeason = maxOf(
            enrichment.seasonCount ?: 0,
            enrichment.episodesBySeason.keys.maxOrNull() ?: 0,
            enrichment.seasonCounts.keys.maxOrNull() ?: 0,
        )
        if (maxSeason <= 0) return null

        // Berjalan berurutan dari musim 1 selama hitungan episode tiap musim diketahui agar tidak melompati musim.
        var remaining = resolvedEpisodeNumber
        for (season in 1..maxSeason) {
            val list = enrichment.episodesBySeason[season]
            val count = list?.size ?: enrichment.seasonCounts[season] ?: break
            if (count <= 0) continue
            if (remaining <= count) {
                return list?.firstOrNull { it.episode == remaining }
            }
            remaining -= count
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
