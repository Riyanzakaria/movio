package id.movio.app.data

import android.content.Context
import id.movio.app.player.StreamHttp
import id.movio.app.runtime.RuntimePrefs
import id.movio.companionclient.CompanionNotConnectedException
import id.movio.domain.EpisodeData
import id.movio.domain.EpisodePageCollapser
import id.movio.domain.EpisodePageNormalizer
import id.movio.domain.GenreNormalizer
import id.movio.domain.GroupedTitle
import id.movio.domain.LinkOrdering
import id.movio.domain.HomeRailData
import id.movio.domain.LoadDeadlines
import id.movio.domain.ResolvedStreams
import id.movio.domain.SourceTitle
import id.movio.domain.StreamLink
import id.movio.domain.SubtitleState
import id.movio.domain.SubtitleStateResolver
import id.movio.domain.SubtitleTrack
import id.movio.domain.TitleDetailData
import id.movio.domain.TitleGrouper
import id.movio.domain.TmdbCastMember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/** Kegagalan satu provider — katalog tetap jalan dari provider lain. */
data class ProviderFailure(val providerName: String, val reason: String)

data class HomeOutcome(
    val rails: List<HomeRailData>,
    val failures: List<ProviderFailure>,
    val noProviders: Boolean,
)

data class SearchOutcome(
    val groups: List<GroupedTitle>,
    val failures: List<ProviderFailure>,
    val noProviders: Boolean,
)

/** Hasil periksa subtitle satu episode/film lewat resolusi tautan sumbernya. */
data class SubtitleProbe(
    val state: SubtitleState,
    val linkCount: Int,
    val failed: Boolean,
)

/**
 * Rantai katalog aplikasi: UI -> repositori ini -> klien companion -> runtime
 * di dalam aplikasi. Hasil Beranda dan Cari terakhir disimpan di memori supaya
 * Detail bisa menemukan sumber lain dari judul yang sama.
 */
class CatalogRepository(
    private val client: HttpCompanionClient,
    /**
     * Id provider yang sedang dinonaktifkan pengguna (dari registry
     * permanen). Provider nonaktif tidak dilibatkan dalam katalog/pencarian
     * dan detailnya menolak dengan kalimat manusia — judulnya di Koleksi
     * tidak hilang, sumbernya saja yang berhenti melayani.
     */
    private val disabledProviderIds: () -> Set<String> = { emptySet() },
) {

    private fun requireEnabled(providerId: String) {
        if (providerId in disabledProviderIds()) {
            throw CompanionCallException(
                "PROVIDER_DISABLED",
                "Provider ini sedang nonaktif — judulnya tetap ada di Koleksimu. " +
                    "Aktifkan lagi dari tab Provider untuk membukanya.",
            )
        }
    }

    @Volatile private var lastHomeItems: List<SourceTitle> = emptyList()
    @Volatile private var lastSearchGroups: List<GroupedTitle> = emptyList()
    private val subtitleCache = mutableMapOf<String, SubtitleProbe>()
    private val resolveCache = mutableMapOf<String, ResolvedStreams>()
    private val warmScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /**
     * Muatan katalog dibatasi total oleh [LoadDeadlines]: tumpukan timeout
     * per panggilan di bawahnya bisa menjumlah sampai menit, dan pengguna
     * tidak boleh berhenti di keadaan memuat selama itu. Melewati batas =
     * kegagalan berkalimat manusia, bukan muatan yang menggantung.
     */
    private suspend fun <T> bounded(deadlineMs: Long, block: suspend () -> T): T =
        try {
            withTimeout(deadlineMs) { block() }
        } catch (e: TimeoutCancellationException) {
            throw CompanionCallException(
                "LOAD_TIMEOUT",
                "Sumber terlalu lama menjawab. Coba lagi sebentar lagi.",
            )
        }

    suspend fun loadHome(): HomeOutcome = bounded(LoadDeadlines.forHome()) { loadHomeInner() }

    private suspend fun loadHomeInner(): HomeOutcome = withContext(Dispatchers.IO) {
        val disabled = disabledProviderIds()
        val providers = client.providersInfo().filter { it.id !in disabled }
        if (providers.isEmpty()) return@withContext HomeOutcome(emptyList(), emptyList(), noProviders = true)
        val failures = mutableListOf<ProviderFailure>()
        val rails = mutableListOf<HomeRailData>()
        coroutineScope {
            providers.map { p ->
                async {
                    try {
                        val body = client.callJson(p.id, "getMainPage", emptyMap())
                        parseSections(p, body)
                    } catch (e: Exception) {
                        synchronized(failures) { failures += ProviderFailure(p.name, reasonOf(e)) }
                        emptyList()
                    }
                }
            }.awaitAll().forEach { rails += it }
        }
        lastHomeItems = rails.flatMap { it.items }
        val collapsedRails = EpisodePageCollapser.collapseRails(rails)
        HomeOutcome(collapsedRails, failures, noProviders = false)
    }

    suspend fun searchAll(query: String): SearchOutcome =
        bounded(LoadDeadlines.forSearch()) { searchAllInner(query) }

    private suspend fun searchAllInner(query: String): SearchOutcome = withContext(Dispatchers.IO) {
        val disabled = disabledProviderIds()
        val providers = client.providersInfo().filter { it.id !in disabled }
        if (providers.isEmpty()) return@withContext SearchOutcome(emptyList(), emptyList(), noProviders = true)
        val failures = mutableListOf<ProviderFailure>()
        val items = mutableListOf<SourceTitle>()
        coroutineScope {
            providers.map { p ->
                async {
                    try {
                        val body = client.callJson(p.id, "search", mapOf("query" to query))
                        parseItems(p, body.optJSONArray("results"))
                    } catch (e: Exception) {
                        synchronized(failures) { failures += ProviderFailure(p.name, reasonOf(e)) }
                        emptyList()
                    }
                }
            }.awaitAll().forEach { items += it }
        }
        // Halaman episode dari provider yang menjawab pencarian dengan
        // episode lepas dilipat dulu menjadi satu kartu seri per
        // provider, supaya kisi hasil tidak kebanjiran kartu episode.
        val groups = TitleGrouper.group(EpisodePageCollapser.collapse(items))
        lastSearchGroups = groups
        SearchOutcome(groups, failures, noProviders = false)
    }

    suspend fun loadDetail(providerId: String, url: String): TitleDetailData =
        bounded(LoadDeadlines.forDetail()) { loadDetailInner(providerId, url) }

    private suspend fun loadDetailInner(providerId: String, url: String): TitleDetailData = withContext(Dispatchers.IO) {
        requireEnabled(providerId)
        val body = client.callJson(providerId, "load", mapOf("url" to url))
        val d = body.optJSONObject("detail")
            ?: throw CompanionCallException("EMPTY_DETAIL", "Sumber tidak mengembalikan detail judul ini.")
        // Pertahanan lapis kedua keluarga HP-4: halaman chrome situs
        // (mis. tembok login) yang ter-parse jadi "detail" bukan judul
        // tontonan dan tidak boleh dibuka sebagai Detail.
        if (ContentFilter.isRejectedTitle(d.optString("name"))) {
            throw CompanionCallException("NON_CONTENT", "Halaman ini bukan judul tontonan, jadi tidak bisa dibuka.")
        }
        val episodes = mutableListOf<EpisodeData>()
        d.optJSONArray("episodes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val e = arr.optJSONObject(i) ?: continue
                episodes += EpisodeData(
                    data = e.optString("data"),
                    name = if (e.isNull("name")) null else e.optString("name"),
                    season = if (e.isNull("season")) null else e.optInt("season"),
                    episode = if (e.isNull("episode")) null else e.optInt("episode"),
                    posterUrl = if (e.isNull("posterUrl")) null else e.optString("posterUrl"),
                )
            }
        }
        val rawGenres = mutableListOf<String>()
        d.optJSONArray("genres")?.let { arr ->
            for (i in 0 until arr.length()) {
                val g = arr.optString(i)
                if (g.isNotBlank()) rawGenres += g
            }
        }
        val cast = mutableListOf<TmdbCastMember>()
        d.optJSONArray("actors")?.let { arr ->
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                val n = a.optString("name").trim()
                if (n.isNotEmpty()) {
                    cast += TmdbCastMember(
                        name = n,
                        character = if (a.isNull("role")) null else a.optString("role").takeIf { it.isNotBlank() },
                        profileUrl = if (a.isNull("image")) null else a.optString("image").takeIf { it.isNotBlank() },
                    )
                }
            }
        }
        EpisodePageNormalizer.normalizeDetail(
            TitleDetailData(
                providerId = providerId,
                name = d.optString("name"),
                url = d.optString("url", url),
                typeRaw = if (d.isNull("type")) null else d.optString("type"),
                plot = if (d.isNull("plot")) null else d.optString("plot"),
                year = if (d.isNull("year")) null else d.optInt("year"),
                dataUrl = if (d.isNull("dataUrl")) null else d.optString("dataUrl"),
                episodes = episodes,
                showStatus = if (d.isNull("showStatus")) null else d.optString("showStatus"),
                genres = GenreNormalizer.normalizeList(rawGenres),
                posterUrl = if (d.isNull("posterUrl")) null else d.optString("posterUrl"),
                backgroundPosterUrl = if (d.isNull("backgroundPosterUrl")) null else d.optString("backgroundPosterUrl"),
                score = if (d.isNull("score")) null else d.optDouble("score").takeIf { it > 0.0 },
                cast = cast,
            ),
        )
    }

    /**
     * Keadaan subtitle dibuktikan dari resolusi tautan (loadLinks) satu
     * episode/film — data yang sama yang dipakai pemutar, bukan tebakan.
     */
    suspend fun probeSubtitles(providerId: String, data: String): SubtitleProbe {
        val key = "$providerId|$data"
        subtitleCache[key]?.let { return it }
        val probe = try {
            val resolved = resolvePlayback(providerId, data)
            SubtitleProbe(
                SubtitleStateResolver.fromLanguages(resolved.subtitles.map { it.lang }),
                resolved.links.size,
                failed = false,
            )
        } catch (e: Exception) {
            SubtitleProbe(SubtitleState.Unknown, linkCount = 0, failed = true)
        }
        subtitleCache[key] = probe
        return probe
    }

    /**
     * Resolusi putar satu episode/film: tautan + subtitle dari loadLinks,
     * lengkap dengan referer/header/tipe yang wajib diteruskan ke pemutar.
     * Hasil tersimpan per sesi — probe subtitle, pemutar, dan pra-ambil
     * episode berikutnya berbagi satu dispatch yang sama.
     */
    suspend fun resolvePlayback(providerId: String, data: String): ResolvedStreams {
        val key = "$providerId|$data"
        synchronized(resolveCache) { resolveCache[key] }?.let { return it }
        val resolved = withContext(Dispatchers.IO) {
            requireEnabled(providerId)
            val body = client.callJson(providerId, "loadLinks", mapOf("data" to data))
            val links = mutableListOf<StreamLink>()
            body.optJSONArray("links")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    links += StreamLink(
                        name = o.optString("name"),
                        source = o.optString("source"),
                        url = o.optString("url"),
                        referer = o.optString("referer"),
                        headers = jsonHeaders(o.optJSONObject("headers")),
                        quality = o.optInt("quality"),
                        type = o.optString("type").ifEmpty { StreamLink.TYPE_VIDEO },
                    )
                }
            }
            val subtitles = mutableListOf<SubtitleTrack>()
            body.optJSONArray("subtitles")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    subtitles += SubtitleTrack(
                        lang = o.optString("lang"),
                        url = o.optString("url"),
                        headers = jsonHeaders(o.optJSONObject("headers")),
                    )
                }
            }
            ResolvedStreams(links, subtitles, providerOk = body.optBoolean("ok"))
        }
        synchronized(resolveCache) { resolveCache[key] = resolved }
        // Resolusi berjalan saat Detail dibuka (lewat probe subtitle), jadi
        // koneksi ke host berkas kandidat teratas dipanaskan di sini juga —
        // pengguna yang menekan Putar tidak membayar DNS+TLS dari nol.
        StreamHttp.warmUp(LinkOrdering.playableInOrder(resolved.links), warmScope)
        return resolved
    }

    private fun jsonHeaders(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = mutableMapOf<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = obj.optString(k)
        }
        return out
    }

    /** Semua sumber yang dikenal untuk satu judul, dari hasil Beranda/Cari terakhir. */
    fun siblingsOf(providerId: String, url: String): List<SourceTitle> {
        val fromSearch = lastSearchGroups.firstOrNull { g -> g.sources.any { it.providerId == providerId && it.url == url } }
        if (fromSearch != null) return fromSearch.sources
        if (lastHomeItems.isNotEmpty()) {
            val groups = TitleGrouper.group(lastHomeItems)
            val fromHome = groups.firstOrNull { g -> g.sources.any { it.providerId == providerId && it.url == url } }
            if (fromHome != null) return fromHome.sources
        }
        return emptyList()
    }

    /** Grup judul berkunci identitas ini dari ingatan Beranda/Cari terakhir, bila ada. */
    fun groupFor(titleKey: String): GroupedTitle? {
        lastSearchGroups.firstOrNull { it.key == titleKey }?.let { return it }
        if (lastHomeItems.isNotEmpty()) {
            return TitleGrouper.group(lastHomeItems).firstOrNull { it.key == titleKey }
        }
        return null
    }

    /** Grup judul dengan nama ternormalisasi yang sama, dari ingatan Beranda/Cari terakhir. */
    fun groupByName(name: String): GroupedTitle? {
        val wanted = TitleGrouper.normalizeTitle(name)
        lastSearchGroups.firstOrNull { TitleGrouper.normalizeTitle(it.primary.name) == wanted }?.let { return it }
        if (lastHomeItems.isNotEmpty()) {
            return TitleGrouper.group(lastHomeItems)
                .firstOrNull { TitleGrouper.normalizeTitle(it.primary.name) == wanted }
        }
        return null
    }

    suspend fun providersInfo(): List<ProviderInfo> = withContext(Dispatchers.IO) { client.providersInfo() }

    private fun parseSections(p: ProviderInfo, body: JSONObject): List<HomeRailData> {
        val out = mutableListOf<HomeRailData>()
        val sections = body.optJSONArray("sections") ?: return out
        for (i in 0 until sections.length()) {
            val s = sections.optJSONObject(i) ?: continue
            val sectionName = s.optString("name")
            val sectionGenre = GenreNormalizer.fromSectionTitle(sectionName)
            val items = parseItems(p, s.optJSONArray("items"), sectionGenre)
            if (items.isNotEmpty()) {
                out += HomeRailData(p.id, p.name, sectionName, items)
            }
        }
        return out
    }

    private fun parseItems(
        p: ProviderInfo,
        arr: org.json.JSONArray?,
        sectionGenre: String? = null,
    ): List<SourceTitle> {
        if (arr == null) return emptyList()
        val out = mutableListOf<SourceTitle>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            // Gerbang gabungan keluarga HP-4: label navigasi situs yang
            // ter-parse jadi judul tidak pernah naik jadi kartu.
            if (!ContentFilter.isContentTitle(o.optString("name"), o.optString("url"), p.name)) continue
            val itemGenres = mutableListOf<String>()
            o.optJSONArray("genres")?.let { gArr ->
                for (gi in 0 until gArr.length()) {
                    val g = gArr.optString(gi)
                    if (g.isNotBlank()) itemGenres += g
                }
            }
            if (sectionGenre != null) itemGenres += sectionGenre
            out += EpisodePageNormalizer.normalizeSearchItem(
                SourceTitle(
                    providerId = p.id,
                    providerName = p.name,
                    providerLang = p.lang,
                    name = o.optString("name"),
                    url = o.optString("url"),
                    typeRaw = if (o.isNull("type")) null else o.optString("type"),
                    posterUrl = if (o.isNull("posterUrl")) null else o.optString("posterUrl"),
                    year = if (o.isNull("year")) null else o.optInt("year"),
                    quality = if (o.isNull("quality")) null else o.optString("quality"),
                    genres = GenreNormalizer.normalizeList(itemGenres),
                ),
            )
        }
        return out
    }

    private fun reasonOf(e: Exception): String =
        UserFacingError.message(e, "Sumber tidak menjawab. Coba lagi nanti.")
}

/** Pemegang repositori tunggal aplikasi, dibangun dari token runtime tersimpan. */
object CatalogRuntime {
    @Volatile private var repo: CatalogRepository? = null
    @Volatile private var repoToken: String? = null

    fun repository(context: Context): CatalogRepository {
        val token = context.getSharedPreferences(RuntimePrefs.FILE, Context.MODE_PRIVATE)
            .getString(RuntimePrefs.KEY_TOKEN, null)
            ?: throw CompanionNotConnectedException("Token runtime belum dibuat.")
        // Token adalah milik bersama yang bisa berubah di tengah sesi
        // (layanan runtime lahir kembali dan menyelesaikan token baru).
        // Klien yang dibangun dari token lama akan ditolak terus, jadi
        // repositori dibangun ulang setiap token tersimpan berubah.
        repo?.let { if (repoToken == token) return it }
        synchronized(this) {
            repo?.let { if (repoToken == token) return it }
            val appContext = context.applicationContext
            val created = CatalogRepository(
                HttpCompanionClient(token),
                disabledProviderIds = {
                    runCatching {
                        LibraryDatabase.registryStore(appContext).artifacts()
                            .filter { !it.enabled }
                            .map { it.providerId }
                            .toSet()
                    }.getOrDefault(emptySet())
                },
            )
            repo = created
            repoToken = token
            return created
        }
    }
}
