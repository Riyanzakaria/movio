package id.movio.app.data

import android.content.Context
import id.movio.app.BuildConfig
import id.movio.domain.GenreNormalizer
import id.movio.domain.HomeTitleNormalizer
import id.movio.domain.SourceTitle
import id.movio.domain.TitleGrouper
import id.movio.domain.TitleKind
import id.movio.domain.TmdbCandidate
import id.movio.domain.TmdbCastMember
import id.movio.domain.TmdbEnrichment
import id.movio.domain.TmdbEpisodeInfo
import id.movio.domain.TmdbMatcher
import id.movio.domain.TmdbMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class CatalogTmdbHint(
    val genres: List<String> = emptyList(),
    val backdropUrl: String? = null,
    val voteAverage: Double? = null,
    val posterUrl: String? = null,
)

/**
 * Klien TMDB khusus tampilan (hero backdrop, genre terjemahan, pemeran,
 * still episode, trailer YouTube). Sumber putar tetap berasal dari provider.
 * Kunci API dibaca dari BuildConfig dan tidak pernah dicatat ke log atau UI.
 */
object TmdbRepository {

    private const val DIR_NAME = "tmdb_cache"
    private const val HINTS_FILE = "catalog_hints_v2.json"
    private const val DETAIL_TTL_MS = 72L * 3600_000L
    private const val HINT_TTL_MS = 24L * 3600_000L
    private const val NEGATIVE_HINT_TTL_MS = 6L * 3600_000L
    private const val TMDB_BACKDROP_BASE = "https://image.tmdb.org/t/p/original"
    private const val TMDB_POSTER_BASE = "https://image.tmdb.org/t/p/w500"
    private const val TMDB_STILL_BASE = "https://image.tmdb.org/t/p/w780"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val detailMemory = ConcurrentHashMap<String, TmdbEnrichment>()
    private val hintsLock = Any()

    fun isAvailable(): Boolean = BuildConfig.TMDB_API_KEY.isNotBlank()

    /** Kembalikan petunjuk genre/backdrop tersimpan secara instan dari memori/disk tanpa Jaringan. */
    fun cachedCatalogHints(context: Context): Map<String, CatalogTmdbHint> {
        synchronized(hintsLock) {
            return readHintsLocked(context).mapValues { (_, v) -> v.hint }
        }
    }

    /** Ambil URL backdrop tersimpan dari cache lokal tanpa panggilan jaringan. */
    fun cachedBackdropFor(context: Context, title: String, kind: TitleKind, year: Int?): String? {
        val clean = HomeTitleNormalizer.parse(title).cleanTitle
        val key = TitleGrouper.keyFor(clean, kind, year)
        val seriesKey = TitleGrouper.seriesKeyFor(clean, kind)
        synchronized(hintsLock) {
            val map = readHintsLocked(context)
            return map[key]?.hint?.backdropUrl ?: map[seriesKey]?.hint?.backdropUrl
        }
    }

    /** Catat genre yang dipelajari dari detail provider agar Beranda & Cari makin kaya tanpa mengunci lookup TMDB. */
    fun recordLearnedGenres(context: Context, titleKey: String, rawGenres: Iterable<String>) {
        val clean = GenreNormalizer.normalizeList(rawGenres)
        if (clean.isEmpty()) return
        synchronized(hintsLock) {
            val map = readHintsLocked(context).toMutableMap()
            val prev = map[titleKey]
            val prevHint = prev?.hint
            val mergedGenres = (clean + prevHint?.genres.orEmpty()).distinct()
            map[titleKey] = StoredHint(
                updatedAtMs = prev?.updatedAtMs ?: System.currentTimeMillis(),
                tmdbChecked = prev?.tmdbChecked ?: false,
                hint = CatalogTmdbHint(
                    genres = mergedGenres,
                    backdropUrl = prevHint?.backdropUrl,
                    voteAverage = prevHint?.voteAverage,
                    posterUrl = prevHint?.posterUrl,
                ),
            )
            writeHintsLocked(context, map)
        }
    }

    /** Simpan hasil pengayaan detail ke hints katalog agar hero Beranda langsung memakai backdrop TMDB. */
    fun recordEnrichedHint(
        context: Context,
        title: String,
        kind: TitleKind,
        year: Int?,
        enrichment: TmdbEnrichment,
    ) {
        val clean = HomeTitleNormalizer.parse(title).cleanTitle
        val key = TitleGrouper.keyFor(clean, kind, year)
        val seriesKey = TitleGrouper.seriesKeyFor(clean, kind)
        val now = System.currentTimeMillis()
        synchronized(hintsLock) {
            val map = readHintsLocked(context).toMutableMap()
            for (k in listOf(key, seriesKey)) {
                val prev = map[k]?.hint
                map[k] = StoredHint(
                    updatedAtMs = now,
                    tmdbChecked = true,
                    hint = CatalogTmdbHint(
                        genres = (enrichment.genres + prev?.genres.orEmpty()).distinct(),
                        backdropUrl = enrichment.backdropUrl ?: prev?.backdropUrl,
                        voteAverage = enrichment.voteAverage ?: prev?.voteAverage,
                        posterUrl = enrichment.posterUrl ?: prev?.posterUrl,
                    ),
                )
            }
            writeHintsLocked(context, map)
        }
    }

    /**
     * Perkaya batch kartu katalog dengan pencarian TMDB ringan untuk genre & backdrop hero.
     * Bila TMDB key belum tersedia, mengembalikan petunjuk tersimpan dari cache/detail tanpa galat.
     */
    suspend fun enrichCatalogBatch(
        context: Context,
        items: List<SourceTitle>,
        limit: Int = 32,
    ): Map<String, CatalogTmdbHint> = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val existing = synchronized(hintsLock) { readHintsLocked(app) }.toMutableMap()
        if (!isAvailable() || items.isEmpty()) {
            return@withContext existing.mapValues { it.value.hint }
        }

        val now = System.currentTimeMillis()
        val deduped = LinkedHashMap<String, SourceTitle>()
        for (item in items) {
            if (item.isAdult || item.kind == TitleKind.LIVE || item.kind == TitleKind.TORRENT) continue
            val clean = HomeTitleNormalizer.parse(item.name, item.providerLang).cleanTitle
            val key = TitleGrouper.keyFor(clean, item.kind, item.year)
            val cached = existing[key]
            val hasPositiveHint = cached?.hint?.backdropUrl != null || cached?.hint?.posterUrl != null
            val ttl = if (hasPositiveHint) HINT_TTL_MS else NEGATIVE_HINT_TTL_MS
            val fresh = cached != null && cached.tmdbChecked && (now - cached.updatedAtMs) < ttl
            if (!fresh && key !in deduped) {
                deduped[key] = item
                if (deduped.size >= limit) break
            }
        }

        if (deduped.isEmpty()) return@withContext existing.mapValues { it.value.hint }

        val sem = Semaphore(4)
        val results = coroutineScope {
            deduped.entries.map { (key, item) ->
                async {
                    sem.withPermit {
                        val candidate = findBestCandidate(item.name, item.year, item.kind)
                        val clean = HomeTitleNormalizer.parse(item.name, item.providerLang).cleanTitle
                        val seriesKey = TitleGrouper.seriesKeyFor(clean, item.kind)
                        Triple(key, seriesKey, candidate)
                    }
                }
            }.awaitAll()
        }

        synchronized(hintsLock) {
            val latest = readHintsLocked(app).toMutableMap()
            for ((k, sKey, candidate) in results) {
                if (candidate != null) {
                    for (targetKey in listOf(k, sKey)) {
                        val prev = latest[targetKey]?.hint
                        latest[targetKey] = StoredHint(
                            updatedAtMs = now,
                            tmdbChecked = true,
                            hint = CatalogTmdbHint(
                                genres = (candidate.genres + prev?.genres.orEmpty()).distinct(),
                                backdropUrl = candidate.backdropUrl ?: prev?.backdropUrl,
                                voteAverage = candidate.voteAverage ?: prev?.voteAverage,
                                posterUrl = candidate.posterUrl ?: prev?.posterUrl,
                            ),
                        )
                    }
                } else {
                    val prev = latest[k]?.hint
                    latest[k] = StoredHint(
                        updatedAtMs = now,
                        tmdbChecked = true,
                        hint = prev ?: CatalogTmdbHint(),
                    )
                }
            }
            writeHintsLocked(app, latest)
            return@withContext latest.mapValues { it.value.hint }
        }
    }

    /** Ambil data tampilan lengkap TMDB (backdrop HD, sinopsis, pemeran, trailer YouTube, still episode). */
    suspend fun enrichDetail(
        context: Context,
        title: String,
        year: Int?,
        kind: TitleKind,
        preferredSeason: Int = 1,
        preferredSeasons: Set<Int> = setOf(preferredSeason),
        maxEpisodeNumber: Int = 0,
    ): TmdbEnrichment? = withContext(Dispatchers.IO) {
        if (!isAvailable()) return@withContext null
        val clean = HomeTitleNormalizer.parse(title).cleanTitle
        val seasonsSorted = (preferredSeasons + preferredSeason + 1)
            .filter { it > 0 }
            .sorted()
        val cacheKey = "${TitleGrouper.keyFor(clean, kind, year)}|s${seasonsSorted.joinToString(",")}|m$maxEpisodeNumber"
        detailMemory[cacheKey]?.let { return@withContext it }

        val app = context.applicationContext
        readDetailCache(app, cacheKey)?.let {
            detailMemory[cacheKey] = it
            recordEnrichedHint(app, title, kind, year, it)
            return@withContext it
        }

        // Kirim judul mentah ke findBestCandidate agar penanda Season N terbaca TmdbMatcher.
        val best = findBestCandidate(title, year, kind) ?: return@withContext null
        val enriched = fetchFullDetail(best, seasonsSorted.toSet(), maxEpisodeNumber) ?: return@withContext null
        detailMemory[cacheKey] = enriched
        writeDetailCache(app, cacheKey, enriched)
        recordEnrichedHint(app, title, kind, year, enriched)
        enriched
    }

    fun cacheSizeBytes(context: Context): Long {
        val dir = File(context.applicationContext.cacheDir, DIR_NAME)
        if (!dir.exists()) return 0L
        return dir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun clearCache(context: Context) {
        detailMemory.clear()
        synchronized(hintsLock) {
            runCatching {
                val dir = File(context.applicationContext.cacheDir, DIR_NAME)
                if (dir.exists()) dir.deleteRecursively()
            }
        }
    }

    private fun findBestCandidate(rawName: String, year: Int?, kind: TitleKind): TmdbCandidate? {
        val primaryQuery = TmdbMatcher.searchQuery(rawName)
        if (primaryQuery.isBlank()) return null

        val searchTypes = when (kind) {
            TitleKind.MOVIE -> listOf(TmdbMediaType.MOVIE)
            TitleKind.SERIES, TitleKind.ASIAN_DRAMA -> listOf(TmdbMediaType.TV)
            TitleKind.ANIME, TitleKind.CARTOON, TitleKind.OTHER -> listOf(TmdbMediaType.TV, TmdbMediaType.MOVIE)
            TitleKind.LIVE, TitleKind.TORRENT, TitleKind.ADULT -> return null
        }

        val trailingSplit = TmdbMatcher.splitTrailingYearQuery(primaryQuery)
        val withoutYearQuery = trailingSplit?.title?.takeIf { !it.equals(primaryQuery, ignoreCase = true) }
        val queries = buildList {
            add(primaryQuery)
            addAll(TmdbMatcher.fallbackQueries(primaryQuery))
        }.distinct()

        val candidates = mutableListOf<TmdbCandidate>()
        val seenIds = mutableSetOf<Pair<TmdbMediaType, Int>>()
        var matchedQuery = primaryQuery
        for (query in queries) {
            matchedQuery = query
            for (mediaType in searchTypes) {
                val endpoint = if (mediaType == TmdbMediaType.MOVIE) "search/movie" else "search/tv"
                val json = getJson(endpoint, mapOf("query" to query, "language" to "id-ID", "include_adult" to "false")) ?: continue
                val results = json.optJSONArray("results") ?: continue
                for (i in 0 until minOf(results.length(), 8)) {
                    val o = results.optJSONObject(i) ?: continue
                    val id = o.optInt("id", -1).takeIf { it > 0 } ?: continue
                    if (!seenIds.add(mediaType to id)) continue
                    val t = if (mediaType == TmdbMediaType.MOVIE) o.optString("title") else o.optString("name")
                    val orig = if (mediaType == TmdbMediaType.MOVIE) o.optString("original_title") else o.optString("original_name")
                    val date = if (mediaType == TmdbMediaType.MOVIE) o.optString("release_date") else o.optString("first_air_date")
                    val yr = date.take(4).toIntOrNull()
                    val backdrop = o.optString("backdrop_path").takeIf { it.startsWith("/") }?.let { "$TMDB_BACKDROP_BASE$it" }
                    val poster = o.optString("poster_path").takeIf { it.startsWith("/") }?.let { "$TMDB_POSTER_BASE$it" }
                    val gIds = buildList {
                        val gArr = o.optJSONArray("genre_ids")
                        if (gArr != null) {
                            for (gi in 0 until gArr.length()) {
                                gArr.optInt(gi, -1).takeIf { it > 0 }?.let { add(it) }
                            }
                        }
                    }
                    candidates += TmdbCandidate(
                        tmdbId = id,
                        mediaType = mediaType,
                        title = t,
                        originalTitle = orig.takeIf { it.isNotBlank() },
                        releaseYear = yr,
                        overview = o.optString("overview").takeIf { it.isNotBlank() },
                        posterUrl = poster,
                        backdropUrl = backdrop,
                        voteAverage = o.optDouble("vote_average", 0.0).takeIf { it > 0.0 },
                        genres = GenreNormalizer.fromTmdbGenreIds(gIds),
                    )
                }
            }
            if (candidates.isNotEmpty()) break
        }

        val effectiveYear = if (matchedQuery != primaryQuery && withoutYearQuery != null) {
            year ?: trailingSplit?.year
        } else {
            year
        }

        TmdbMatcher.bestMatch(rawName, effectiveYear, kind, candidates)?.let { return it }

        // Banyak judul anime di provider memakai judul Romaji ("Sasaki to Pii-chan") sementara
        // hasil pencarian TMDB mengembalikan judul Inggris/Indonesia ("Sasaki and Peeps").
        // Ambil alternative_titles + translations untuk 3 kandidat teratas TMDB sebelum menyerah.
        if (candidates.isEmpty()) return null
        val enrichedCandidates = candidates.take(3).map { cand ->
            val altTitles = fetchAlternativeTitles(cand.mediaType, cand.tmdbId)
            if (altTitles.isEmpty()) cand else cand.copy(alternativeTitles = altTitles)
        }
        return TmdbMatcher.bestMatch(rawName, effectiveYear, kind, enrichedCandidates)
    }

    private fun fetchAlternativeTitles(mediaType: TmdbMediaType, tmdbId: Int): List<String> {
        val path = if (mediaType == TmdbMediaType.MOVIE) "movie/$tmdbId" else "tv/$tmdbId"
        val json = getJson(path, mapOf("append_to_response" to "alternative_titles,translations")) ?: return emptyList()
        val out = LinkedHashSet<String>()
        val altRoot = json.optJSONObject("alternative_titles")
        val altArr = altRoot?.optJSONArray("results") ?: altRoot?.optJSONArray("titles")
        if (altArr != null) {
            for (i in 0 until altArr.length()) {
                altArr.optJSONObject(i)?.optString("title")?.trim()?.takeIf { it.isNotEmpty() }?.let { out += it }
            }
        }
        val transArr = json.optJSONObject("translations")?.optJSONArray("translations")
        if (transArr != null) {
            for (i in 0 until transArr.length()) {
                val dataObj = transArr.optJSONObject(i)?.optJSONObject("data") ?: continue
                dataObj.optString("title").trim().takeIf { it.isNotEmpty() }?.let { out += it }
                dataObj.optString("name").trim().takeIf { it.isNotEmpty() }?.let { out += it }
            }
        }
        return out.toList()
    }

    private fun fetchFullDetail(
        candidate: TmdbCandidate,
        preferredSeasons: Set<Int>,
        maxEpisodeNumber: Int,
    ): TmdbEnrichment? {
        val path = if (candidate.mediaType == TmdbMediaType.MOVIE) {
            "movie/${candidate.tmdbId}"
        } else {
            "tv/${candidate.tmdbId}"
        }
        val idJson = getJson(
            path,
            mapOf(
                "language" to "id-ID",
                "append_to_response" to "videos,credits,images",
                "include_image_language" to "en,ja,id,null",
            ),
        ) ?: return null

        var overview = idJson.optString("overview").trim()
        var videos = idJson.optJSONObject("videos")?.optJSONArray("results")
        if (overview.isBlank() || videos == null || videos.length() == 0) {
            val enJson = getJson(
                path,
                mapOf("language" to "en-US", "append_to_response" to "videos"),
            )
            if (overview.isBlank()) {
                overview = enJson?.optString("overview")?.trim().orEmpty()
            }
            if (videos == null || videos.length() == 0) {
                videos = enJson?.optJSONObject("videos")?.optJSONArray("results")
            }
        }

        val genres = buildList {
            val arr = idJson.optJSONArray("genres")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val name = arr.optJSONObject(i)?.optString("name")
                    if (!name.isNullOrBlank()) add(name)
                }
            }
        }.let { GenreNormalizer.normalizeList(it) }.ifEmpty { candidate.genres }

        val trailerKey = pickYoutubeTrailerKey(videos)
        val cast = parseCast(idJson.optJSONObject("credits")?.optJSONArray("cast"))
        val backdropPath = pickBestBackdropUrl(idJson) ?: candidate.backdropUrl
        val posterPath = idJson.optString("poster_path").takeIf { it.startsWith("/") }
            ?.let { "$TMDB_POSTER_BASE$it" } ?: candidate.posterUrl
        val vote = idJson.optDouble("vote_average", 0.0).takeIf { it > 0.0 } ?: candidate.voteAverage
        val title = if (candidate.mediaType == TmdbMediaType.MOVIE) {
            idJson.optString("title").ifBlank { candidate.title }
        } else {
            idJson.optString("name").ifBlank { candidate.title }
        }

        val seasonCount = if (candidate.mediaType == TmdbMediaType.TV) {
            idJson.optInt("number_of_seasons", 1).coerceAtLeast(1)
        } else {
            null
        }
        val seasonCounts = linkedMapOf<Int, Int>()
        if (candidate.mediaType == TmdbMediaType.TV) {
            idJson.optJSONArray("seasons")?.let { sArr ->
                for (i in 0 until sArr.length()) {
                    val sObj = sArr.optJSONObject(i) ?: continue
                    val sNum = sObj.optInt("season_number", -1)
                    val epCount = sObj.optInt("episode_count", 0)
                    if (sNum > 0 && epCount >= 0) {
                        seasonCounts[sNum] = epCount
                    }
                }
            }
        }

        val episodesBySeason = linkedMapOf<Int, List<TmdbEpisodeInfo>>()
        if (candidate.mediaType == TmdbMediaType.TV) {
            val maxSeasonLimit = seasonCount ?: 1
            val seasonsToFetch = linkedSetOf<Int>()
            for (s in preferredSeasons) {
                if (s in 1..maxSeasonLimit) seasonsToFetch += s
            }
            if (1 in 1..maxSeasonLimit) seasonsToFetch += 1
            // Bila episode provider bernomor absolut melewati jumlah episode Musim 1 (atau musim TMDB berbeda),
            // muat musim berurutan hingga cakupan episode terpenuhi (maks 6 musim per permintaan).
            if (maxEpisodeNumber > 0) {
                var covered = 0
                for (s in 1..minOf(maxSeasonLimit, 6)) {
                    val cnt = seasonCounts[s] ?: 0
                    if (cnt > 0 || s == 1) seasonsToFetch += s
                    covered += cnt
                    if (covered >= maxEpisodeNumber) break
                }
            }
            for (season in seasonsToFetch.sorted()) {
                val expected = seasonCounts[season]
                if (expected != null && expected == 0) continue
                val epList = fetchSeasonEpisodes(candidate.tmdbId, season)
                if (epList.isNotEmpty()) episodesBySeason[season] = epList
            }
        }

        return TmdbEnrichment(
            tmdbId = candidate.tmdbId,
            mediaType = candidate.mediaType,
            title = title,
            releaseYear = candidate.releaseYear,
            backdropUrl = backdropPath,
            posterUrl = posterPath,
            overview = overview.ifBlank { null },
            voteAverage = vote,
            genres = genres,
            youtubeTrailerKey = trailerKey,
            youtubeTrailerUrl = trailerKey?.let { "https://www.youtube-nocookie.com/embed/$it?autoplay=1&rel=0" },
            cast = cast,
            seasonCount = seasonCount,
            episodesBySeason = episodesBySeason,
            seasonCounts = seasonCounts,
        )
    }

    private fun pickBestBackdropUrl(json: JSONObject): String? {
        val main = json.optString("backdrop_path").takeIf { it.startsWith("/") }
            ?.let { "$TMDB_BACKDROP_BASE$it" }
        val backdrops = json.optJSONObject("images")?.optJSONArray("backdrops")
        if (backdrops != null && backdrops.length() > 0) {
            var bestPath: String? = null
            var bestWidth = -1
            for (i in 0 until backdrops.length()) {
                val b = backdrops.optJSONObject(i) ?: continue
                val path = b.optString("file_path").takeIf { it.startsWith("/") } ?: continue
                val width = b.optInt("width", 0)
                if (width > bestWidth) {
                    bestWidth = width
                    bestPath = path
                }
            }
            if (bestPath != null && (main == null || bestWidth >= 1280)) {
                return "$TMDB_BACKDROP_BASE$bestPath"
            }
        }
        return main
    }

    private fun fetchSeasonEpisodes(tvId: Int, season: Int): List<TmdbEpisodeInfo> {
        val json = getJson("tv/$tvId/season/$season", mapOf("language" to "id-ID")) ?: return emptyList()
        val arr = json.optJSONArray("episodes") ?: return emptyList()
        val out = mutableListOf<TmdbEpisodeInfo>()
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            val epNum = e.optInt("episode_number", -1).takeIf { it > 0 } ?: continue
            val still = e.optString("still_path").takeIf { it.startsWith("/") }
                ?.let { "$TMDB_STILL_BASE$it" }
            out += TmdbEpisodeInfo(
                season = season,
                episode = epNum,
                name = e.optString("name").takeIf { it.isNotBlank() },
                overview = e.optString("overview").takeIf { it.isNotBlank() },
                stillUrl = still,
            )
        }
        return out
    }

    private fun pickYoutubeTrailerKey(videos: JSONArray?): String? {
        if (videos == null) return null
        val list = (0 until videos.length()).mapNotNull { videos.optJSONObject(it) }
            .filter {
                it.optString("site").equals("YouTube", ignoreCase = true) &&
                    it.optString("key").isNotBlank()
            }
        if (list.isEmpty()) return null
        val chosen = list.firstOrNull {
            it.optString("type").equals("Trailer", ignoreCase = true) && it.optBoolean("official", false)
        } ?: list.firstOrNull {
            it.optString("type").equals("Trailer", ignoreCase = true)
        } ?: list.firstOrNull {
            it.optString("type").equals("Teaser", ignoreCase = true)
        } ?: list.first()
        return chosen.optString("key").takeIf { it.matches(Regex("[A-Za-z0-9_-]{6,20}")) }
    }

    private fun parseCast(arr: JSONArray?): List<TmdbCastMember> {
        if (arr == null) return emptyList()
        val out = mutableListOf<TmdbCastMember>()
        for (i in 0 until minOf(arr.length(), 12)) {
            val c = arr.optJSONObject(i) ?: continue
            val name = c.optString("name").trim()
            if (name.isEmpty()) continue
            val profile = c.optString("profile_path").takeIf { it.startsWith("/") }
                ?.let { "https://image.tmdb.org/t/p/w185$it" }
            out += TmdbCastMember(
                name = name,
                character = c.optString("character").trim().takeIf { it.isNotEmpty() },
                profileUrl = profile,
            )
        }
        return out
    }

    private fun getJson(path: String, params: Map<String, String>): JSONObject? {
        val key = BuildConfig.TMDB_API_KEY.trim()
        if (key.isEmpty()) return null
        return runCatching {
            val urlBuilder = "https://api.themoviedb.org/3/$path".toHttpUrl().newBuilder()
                .addQueryParameter("api_key", key)
            for ((k, v) in params) {
                urlBuilder.addQueryParameter(k, v)
            }
            val req = Request.Builder()
                .url(urlBuilder.build())
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return null
                JSONObject(body)
            }
        }.getOrNull()
    }

    private data class StoredHint(
        val updatedAtMs: Long,
        val hint: CatalogTmdbHint,
        val tmdbChecked: Boolean = false,
    )

    private fun readHintsLocked(context: Context): Map<String, StoredHint> {
        val file = File(File(context.cacheDir, DIR_NAME), HINTS_FILE)
        if (!file.exists()) return emptyMap()
        return runCatching {
            val root = JSONObject(file.readText())
            val out = LinkedHashMap<String, StoredHint>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val obj = root.optJSONObject(k) ?: continue
                val gArr = obj.optJSONArray("genres")
                val genres = buildList {
                    if (gArr != null) {
                        for (i in 0 until gArr.length()) {
                            gArr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                }
                val backdrop = obj.optString("backdrop").takeIf { it.isNotBlank() }
                val poster = obj.optString("poster").takeIf { it.isNotBlank() && it != "null" }
                val checked = if (obj.has("tmdb")) obj.optBoolean("tmdb", false) else backdrop != null
                out[k] = StoredHint(
                    updatedAtMs = obj.optLong("ts", 0L),
                    tmdbChecked = checked,
                    hint = CatalogTmdbHint(
                        genres = genres,
                        backdropUrl = backdrop,
                        voteAverage = obj.optDouble("vote", 0.0).takeIf { it > 0.0 },
                        posterUrl = poster,
                    ),
                )
            }
            out
        }.getOrDefault(emptyMap())
    }

    private fun writeHintsLocked(context: Context, map: Map<String, StoredHint>) {
        runCatching {
            val dir = File(context.cacheDir, DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, HINTS_FILE)
            val root = JSONObject()
            for ((k, v) in map.entries.take(800)) {
                root.put(
                    k,
                    JSONObject()
                        .put("ts", v.updatedAtMs)
                        .put("tmdb", v.tmdbChecked)
                        .put("genres", JSONArray().apply { v.hint.genres.forEach { put(it) } })
                        .put("backdrop", v.hint.backdropUrl ?: JSONObject.NULL)
                        .put("poster", v.hint.posterUrl ?: JSONObject.NULL)
                        .put("vote", v.hint.voteAverage ?: JSONObject.NULL),
                )
            }
            val tmp = File.createTempFile("hints_", ".tmp", dir)
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun detailFile(context: Context, cacheKey: String): File {
        val dir = File(context.cacheDir, DIR_NAME)
        val digest = MessageDigest.getInstance("SHA-256").digest(cacheKey.toByteArray())
            .take(12).joinToString("") { "%02x".format(it) }
        return File(dir, "detail_v2_$digest.json")
    }

    private fun readDetailCache(context: Context, cacheKey: String): TmdbEnrichment? {
        val file = detailFile(context, cacheKey)
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val ts = root.optLong("ts", 0L)
            if (System.currentTimeMillis() - ts > DETAIL_TTL_MS) return null
            val mediaType = TmdbMediaType.valueOf(root.optString("mediaType", TmdbMediaType.TV.name))
            val genres = mutableListOf<String>()
            root.optJSONArray("genres")?.let { arr ->
                for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let { genres += it }
            }
            val cast = mutableListOf<TmdbCastMember>()
            root.optJSONArray("cast")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val c = arr.optJSONObject(i) ?: continue
                    cast += TmdbCastMember(
                        name = c.optString("name"),
                        character = c.optString("character").takeIf { it.isNotBlank() },
                        profileUrl = c.optString("profile").takeIf { it.isNotBlank() },
                    )
                }
            }
            val episodes = linkedMapOf<Int, List<TmdbEpisodeInfo>>()
            root.optJSONObject("seasons")?.let { sObj ->
                val keys = sObj.keys()
                while (keys.hasNext()) {
                    val sKey = keys.next()
                    val sNum = sKey.toIntOrNull() ?: continue
                    val arr = sObj.optJSONArray(sKey) ?: continue
                    val list = mutableListOf<TmdbEpisodeInfo>()
                    for (i in 0 until arr.length()) {
                        val ep = arr.optJSONObject(i) ?: continue
                        list += TmdbEpisodeInfo(
                            season = sNum,
                            episode = ep.optInt("ep"),
                            name = ep.optString("name").takeIf { it.isNotBlank() },
                            overview = ep.optString("overview").takeIf { it.isNotBlank() },
                            stillUrl = ep.optString("still").takeIf { it.isNotBlank() },
                        )
                    }
                    episodes[sNum] = list
                }
            }
            val seasonCounts = linkedMapOf<Int, Int>()
            root.optJSONObject("seasonCounts")?.let { scObj ->
                val keys = scObj.keys()
                while (keys.hasNext()) {
                    val sKey = keys.next()
                    val sNum = sKey.toIntOrNull() ?: continue
                    seasonCounts[sNum] = scObj.optInt(sKey, 0)
                }
            }
            TmdbEnrichment(
                tmdbId = root.optInt("id"),
                mediaType = mediaType,
                title = root.optString("title"),
                releaseYear = if (root.isNull("year")) null else root.optInt("year"),
                backdropUrl = root.optString("backdrop").takeIf { it.isNotBlank() },
                posterUrl = root.optString("poster").takeIf { it.isNotBlank() },
                overview = root.optString("overview").takeIf { it.isNotBlank() },
                voteAverage = if (root.isNull("vote")) null else root.optDouble("vote"),
                genres = genres,
                youtubeTrailerKey = root.optString("trailerKey").takeIf { it.isNotBlank() },
                youtubeTrailerUrl = root.optString("trailerUrl").takeIf { it.isNotBlank() },
                cast = cast,
                seasonCount = if (root.isNull("seasonCount")) null else root.optInt("seasonCount"),
                episodesBySeason = episodes,
                seasonCounts = seasonCounts,
            )
        }.getOrNull()
    }

    private fun writeDetailCache(context: Context, cacheKey: String, data: TmdbEnrichment) {
        runCatching {
            val file = detailFile(context, cacheKey)
            val dir = file.parentFile ?: return
            if (!dir.exists()) dir.mkdirs()
            val root = JSONObject()
                .put("ts", System.currentTimeMillis())
                .put("id", data.tmdbId)
                .put("mediaType", data.mediaType.name)
                .put("title", data.title)
                .put("year", data.releaseYear ?: JSONObject.NULL)
                .put("backdrop", data.backdropUrl ?: JSONObject.NULL)
                .put("poster", data.posterUrl ?: JSONObject.NULL)
                .put("overview", data.overview ?: JSONObject.NULL)
                .put("vote", data.voteAverage ?: JSONObject.NULL)
                .put("genres", JSONArray().apply { data.genres.forEach { put(it) } })
                .put("trailerKey", data.youtubeTrailerKey ?: JSONObject.NULL)
                .put("trailerUrl", data.youtubeTrailerUrl ?: JSONObject.NULL)
                .put("seasonCount", data.seasonCount ?: JSONObject.NULL)
                .put("seasonCounts", JSONObject().apply {
                    data.seasonCounts.forEach { (sNum, cnt) -> put(sNum.toString(), cnt) }
                })
                .put("cast", JSONArray().apply {
                    data.cast.forEach { c ->
                        put(
                            JSONObject()
                                .put("name", c.name)
                                .put("character", c.character ?: JSONObject.NULL)
                                .put("profile", c.profileUrl ?: JSONObject.NULL),
                        )
                    }
                })
                .put("seasons", JSONObject().apply {
                    data.episodesBySeason.forEach { (sNum, list) ->
                        put(
                            sNum.toString(),
                            JSONArray().apply {
                                list.forEach { ep ->
                                    put(
                                        JSONObject()
                                            .put("ep", ep.episode)
                                            .put("name", ep.name ?: JSONObject.NULL)
                                            .put("overview", ep.overview ?: JSONObject.NULL)
                                            .put("still", ep.stillUrl ?: JSONObject.NULL),
                                    )
                                }
                            },
                        )
                    }
                })
            val tmp = File.createTempFile("tmdb_", ".tmp", dir)
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }
}
