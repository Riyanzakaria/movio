package com.lagradost.cloudstream3

import android.app.Activity
import android.content.Context
import com.lagradost.cloudstream3.syncproviders.SyncAPI
import com.lagradost.cloudstream3.utils.ExtractorLink
import kotlin.math.roundToInt
import okhttp3.Interceptor

/**
 * Host-API v2 (tahap 1) — permukaan biner meniru library resmi CloudStream
 * (recloudstream/cloudstream, modul `library`) sejauh yang dibutuhkan plugin nyata:
 * nama paket/kelas, urutan parameter konstruktor, dan tanda tangan metode dipertahankan;
 * badan fungsi disederhanakan (tanpa Jackson/serialization/UiText/NiceHttp).
 * Kontrak provider: getMainPage -> home, search -> pencarian, load -> detail,
 * loadLinks -> resolusi playback (pemetaan MainAPI dipertahankan).
 */

enum class TvType(val value: Int?) {
    Movie(1), AnimeMovie(2), TvSeries(3), Cartoon(4), Anime(5), OVA(6), Torrent(7),
    Documentary(8), AsianDrama(9), Live(10), NSFW(11), Others(12), Music(13),
    AudioBook(14), CustomMedia(15), Audio(16), Podcast(17), Video(18)
}

fun TvType.isMovieType(): Boolean = when (this) {
    TvType.AnimeMovie, TvType.Live, TvType.Movie, TvType.Torrent, TvType.Video -> true
    else -> false
}

enum class ProviderType { DirectProvider, MetaProvider, SyncProvider }
enum class VPNStatus { None, MightBeNeeded, VPN, Torrent }
enum class ShowStatus { Completed, Ongoing }
enum class DubStatus(val id: Int) { None(0), Dubbed(1), Subbed(2) }
enum class SyncIdName { IMDB, TMDB, MAL, AniList, Kitsu, Simkl, Trakt, Letterboxd, MyDramaList }

enum class SearchQuality(val value: Int?) {
    Cam(1), CamRip(2), HdCam(3), Telesync(4), WorkPrint(5), Telecine(6), HQ(7),
    HD(8), HDR(9), BlueRay(10), DVD(11), SD(12), FourK(13), UHD(14), SDR(15), WebRip(16)
}

fun getQualityFromString(string: String?): SearchQuality? {
    val check = (string ?: return null).trim().lowercase().replace(" ", "")
    return when (check) {
        "cam" -> SearchQuality.Cam
        "camrip", "rip" -> SearchQuality.CamRip
        "hdcam", "hdtc", "hdts" -> SearchQuality.HdCam
        "highquality", "hq" -> SearchQuality.HQ
        "highdefinition", "hdrip", "hd", "hdtv", "fhd" -> SearchQuality.HD
        "telecine", "tc" -> SearchQuality.Telecine
        "telesync", "ts" -> SearchQuality.Telesync
        "dvd", "dvdrip", "dvdscr" -> SearchQuality.DVD
        "blueray", "bluray", "blu", "br", "blue" -> SearchQuality.BlueRay
        "standard", "sd" -> SearchQuality.SD
        "4k" -> SearchQuality.FourK
        "uhd" -> SearchQuality.UHD
        "wp", "workprint" -> SearchQuality.WorkPrint
        "webrip", "webdl" -> SearchQuality.WebRip
        else -> null
    }
}

class ErrorLoadingException(message: String? = null) : Exception(message)

interface IDownloadableMinimum {
    val url: String
    val referer: String
    val headers: Map<String, String>
}

/** JsonMapper Jackson bersama (padanan com.lagradost.cloudstream3.mapper di library resmi). */
val mapper: com.fasterxml.jackson.databind.json.JsonMapper =
    com.fasterxml.jackson.databind.json.JsonMapper.builder()
        .addModule(com.fasterxml.jackson.module.kotlin.KotlinModule.Builder().build())
        .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
        .build()

/** kotlinx.serialization Json bersama (padanan com.lagradost.cloudstream3.json di library resmi). */
val json: kotlinx.serialization.json.Json = kotlinx.serialization.json.Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/** Skor sederhana (bentuk penuh Score CloudStream diringkas; plugin menetapkan via helper). */
class Score(val value: Float? = null, val votes: Int? = null) {
    /** Konversi skor skala 0..10 ke skala maksimum. */
    fun toInt(maximum: Int): Int = (((value ?: 0f) / 10f) * maximum).roundToInt()

    companion object {
        fun from10(value: Number?, votes: Int? = null): Score = Score(value?.toFloat(), votes)

        /** Overload persis seperti library resmi (plugin memanggil per-tipe). */
        fun from10(value: Double?): Score = Score(value?.toFloat())
        fun from10(value: Float?): Score = Score(value)
        fun from10(value: String?): Score = Score(value?.trim()?.toFloatOrNull())
        fun from100(value: Number?, votes: Int? = null): Score =
            Score(value?.toFloat()?.div(10f), votes)
    }
}

enum class ActorRole { Main, Supporting, Background }
data class Actor(val name: String, val image: String? = null)
data class ActorData(
    val actor: Actor,
    val role: ActorRole? = null,
    val roleString: String? = null,
    val voiceActor: Actor? = null
)

data class TrailerData(val url: String? = null, val referer: String? = null, val headers: Map<String, String>? = null)
data class NextAiring(val episode: Int? = null, val unixTime: Long? = null)
data class SeasonData(val season: Int, val name: String? = null, val displaySeason: Int? = null)

data class MainPageData(val name: String, val data: String, val horizontalImages: Boolean = false)
data class MainPageRequest(val name: String, val data: String, val horizontalImages: Boolean)

fun mainPage(url: String, name: String, horizontalImages: Boolean = false): MainPageData =
    MainPageData(name, url, horizontalImages)

fun mainPageOf(vararg elements: MainPageData): List<MainPageData> = elements.toList()
fun mainPageOf(vararg elements: Pair<String, String>): List<MainPageData> =
    elements.map { MainPageData(it.second, it.first, false) }

data class HomePageList(val name: String, var list: List<SearchResponse>, val isHorizontalImages: Boolean = false)
data class HomePageResponse(val items: List<HomePageList>, val hasNext: Boolean = false)
data class SearchResponseList(val items: List<SearchResponse>, val hasNext: Boolean = false)

fun newHomePageResponse(name: String, list: List<SearchResponse>, hasNext: Boolean? = null, horizontalImages: Boolean = false): HomePageResponse =
    HomePageResponse(listOf(HomePageList(name, list, horizontalImages)), hasNext ?: false)

fun newHomePageResponse(data: MainPageData, list: List<SearchResponse>, hasNext: Boolean? = null): HomePageResponse =
    HomePageResponse(listOf(HomePageList(data.name, list, data.horizontalImages)), hasNext ?: false)

fun newHomePageResponse(list: HomePageList, hasNext: Boolean? = null): HomePageResponse =
    HomePageResponse(listOf(list), hasNext ?: false)

fun newHomePageResponse(name: String, list: List<SearchResponse>, hasNext: Boolean? = null): HomePageResponse =
    HomePageResponse(listOf(HomePageList(name, list)), hasNext ?: false)

fun newHomePageResponse(list: List<HomePageList>, hasNext: Boolean? = null): HomePageResponse =
    HomePageResponse(list, hasNext ?: false)

fun newSearchResponseList(list: List<SearchResponse>, hasNext: Boolean? = null): SearchResponseList =
    SearchResponseList(list, hasNext ?: false)

fun List<SearchResponse>.toNewSearchResponseList(hasNext: Boolean? = null): SearchResponseList =
    SearchResponseList(this, hasNext ?: false)

// ---------- SearchResponse ----------
interface SearchResponse {
    val name: String
    val url: String
    val apiName: String
    var type: TvType?
    var posterUrl: String?
    var posterHeaders: Map<String, String>?
    var id: Int?
    var quality: SearchQuality?
    var score: Score?
}

data class MovieSearchResponse(
    override val name: String,
    override val url: String,
    override val apiName: String,
    override var type: TvType? = null,
    override var posterUrl: String? = null,
    var year: Int? = null,
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var score: Score? = null
) : SearchResponse

data class TvSeriesSearchResponse(
    override val name: String,
    override val url: String,
    override val apiName: String,
    override var type: TvType? = null,
    override var posterUrl: String? = null,
    var year: Int? = null,
    var episodes: Int? = null,
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var score: Score? = null
) : SearchResponse

data class AnimeSearchResponse(
    override val name: String,
    override val url: String,
    override val apiName: String,
    override var type: TvType? = null,
    override var posterUrl: String? = null,
    var year: Int? = null,
    var dubStatus: MutableSet<DubStatus>? = null,
    var otherName: String? = null,
    var episodes: MutableMap<DubStatus, Int> = mutableMapOf(),
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var score: Score? = null
) : SearchResponse

data class LiveSearchResponse(
    override val name: String,
    override val url: String,
    override val apiName: String,
    override var type: TvType? = null,
    override var posterUrl: String? = null,
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var score: Score? = null
) : SearchResponse

data class TorrentSearchResponse(
    override val name: String,
    override val url: String,
    override val apiName: String,
    override var type: TvType? = null,
    override var posterUrl: String? = null,
    var size: Long? = null,
    var seeders: Int? = null,
    var leechers: Int? = null,
    var magnet: String? = null,
    override var id: Int? = null,
    override var quality: SearchQuality? = null,
    override var posterHeaders: Map<String, String>? = null,
    override var score: Score? = null
) : SearchResponse

fun MainAPI.newMovieSearchResponse(
    name: String, url: String, type: TvType = TvType.Movie, fix: Boolean = true,
    initializer: MovieSearchResponse.() -> Unit = { }
): MovieSearchResponse {
    val builder = MovieSearchResponse(name, if (fix) fixUrl(url) else url, this.name, type)
    builder.initializer(); return builder
}

fun MainAPI.newTvSeriesSearchResponse(
    name: String, url: String, type: TvType = TvType.TvSeries, fix: Boolean = true,
    initializer: TvSeriesSearchResponse.() -> Unit = { }
): TvSeriesSearchResponse {
    val builder = TvSeriesSearchResponse(name, if (fix) fixUrl(url) else url, this.name, type)
    builder.initializer(); return builder
}

fun MainAPI.newAnimeSearchResponse(
    name: String, url: String, type: TvType = TvType.Anime, fix: Boolean = true,
    initializer: AnimeSearchResponse.() -> Unit = { }
): AnimeSearchResponse {
    val builder = AnimeSearchResponse(name, if (fix) fixUrl(url) else url, this.name, type)
    builder.initializer(); return builder
}

fun MainAPI.newLiveSearchResponse(
    name: String, url: String, type: TvType = TvType.Live, fix: Boolean = true,
    initializer: LiveSearchResponse.() -> Unit = { }
): LiveSearchResponse {
    val builder = LiveSearchResponse(name, if (fix) fixUrl(url) else url, this.name, type)
    builder.initializer(); return builder
}

fun SearchResponse.addQuality(quality: String) { this.quality = getQualityFromString(quality) }

// ---------- LoadResponse ----------
interface LoadResponse {
    var name: String
    var url: String
    var apiName: String
    var type: TvType
    var posterUrl: String?
    var year: Int?
    var plot: String?
    var score: Score?
    var tags: List<String>?
    var duration: Int?
    var trailers: MutableList<TrailerData>
    var recommendations: List<SearchResponse>?
    var actors: List<ActorData>?
    var comingSoon: Boolean
    var syncData: MutableMap<String, String>
    var posterHeaders: Map<String, String>?
    var backgroundPosterUrl: String?
    var logoUrl: String?
    var contentRating: String?
    var uniqueUrl: String

    companion object {
        /** Helper gaya library resmi: plugin memanggilnya sebagai ekstensi di companion. */
        fun LoadResponse.addActorNames(names: List<String>) {
            actors = names.map { ActorData(Actor(it)) }
        }

        fun LoadResponse.addActorsOnly(list: List<ActorData>) {
            actors = list
        }

        fun LoadResponse.addImdbId(id: String?) {
            if (id != null) syncData["imdb"] = id
        }

        fun LoadResponse.addTMDbId(id: String?) {
            if (id != null) syncData["tmdb"] = id
        }

        fun LoadResponse.addScore(score: String?, maxScore: Int = 10) {
            val v = score?.trim()?.toFloatOrNull() ?: return
            this.score = Score(if (maxScore == 10) v else v * 10f / maxScore)
        }

        suspend fun LoadResponse.addTrailer(url: String?, referer: String? = null, isYoutube: Boolean = false) {
            if (url != null) trailers.add(TrailerData(url, referer))
        }
    }
}

data class MovieLoadResponse(
    override var name: String,
    override var url: String,
    override var apiName: String,
    override var type: TvType,
    var dataUrl: String,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    override var plot: String? = null,
    override var score: Score? = null,
    override var tags: List<String>? = null,
    override var duration: Int? = null,
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var posterHeaders: Map<String, String>? = null,
    override var backgroundPosterUrl: String? = null,
    override var logoUrl: String? = null,
    override var contentRating: String? = null,
    override var uniqueUrl: String = url
) : LoadResponse

data class Episode(
    var data: String,
    var name: String? = null,
    var season: Int? = null,
    var episode: Int? = null,
    var posterUrl: String? = null,
    var score: Score? = null,
    var description: String? = null,
    var date: Long? = null,
    var runTime: Int? = null
)

data class TvSeriesLoadResponse(
    override var name: String,
    override var url: String,
    override var apiName: String,
    override var type: TvType,
    var episodes: List<Episode>,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    override var plot: String? = null,
    var showStatus: ShowStatus? = null,
    override var score: Score? = null,
    override var tags: List<String>? = null,
    override var duration: Int? = null,
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var posterHeaders: Map<String, String>? = null,
    var nextAiring: NextAiring? = null,
    var seasonNames: List<SeasonData>? = null,
    override var backgroundPosterUrl: String? = null,
    override var logoUrl: String? = null,
    override var contentRating: String? = null,
    override var uniqueUrl: String = url
) : LoadResponse

suspend fun MainAPI.newMovieLoadResponse(
    name: String, url: String, type: TvType, dataUrl: String,
    initializer: suspend MovieLoadResponse.() -> Unit = { }
): MovieLoadResponse {
    val builder = MovieLoadResponse(
        name = name, url = url, apiName = this.name, type = type,
        dataUrl = dataUrl, comingSoon = dataUrl.isBlank()
    )
    builder.initializer(); return builder
}

suspend fun MainAPI.newTvSeriesLoadResponse(
    name: String, url: String, type: TvType, episodes: List<Episode>,
    initializer: suspend TvSeriesLoadResponse.() -> Unit = { }
): TvSeriesLoadResponse {
    val builder = TvSeriesLoadResponse(
        name = name, url = url, apiName = this.name, type = type, episodes = episodes
    )
    builder.initializer(); return builder
}

fun MainAPI.newEpisode(
    data: String,
    initializer: Episode.() -> Unit = { }
): Episode {
    val builder = Episode(data); builder.initializer(); return builder
}

/** Varian data generik: plugin yang dikompilasi terhadap API
 * CloudStream lebih baru memanggil newEpisode(MainAPI, Object, Function1) —
 * data episode di ekosistem itu bertipe Any; di model host ini data adalah
 * String, jadi nilainya dirender dengan toString(). */
fun MainAPI.newEpisode(
    data: Any,
    initializer: Episode.() -> Unit = { }
): Episode {
    val builder = Episode(data.toString()); builder.initializer(); return builder
}

// ---------- Subtitle / Audio ----------
class SubtitleFile private constructor(
    var lang: String,
    var url: String,
    var headers: Map<String, String>?
) {
    constructor(lang: String, url: String) : this(lang, url, null)
    val langTag: String? get() = null
    fun copy(lang: String = this.lang, url: String = this.url): SubtitleFile =
        SubtitleFile(lang, url, this.headers)
}

suspend fun newSubtitleFile(
    lang: String, url: String,
    initializer: suspend SubtitleFile.() -> Unit = { }
): SubtitleFile {
    val builder = SubtitleFile(lang, url); builder.initializer(); return builder
}

data class AudioFile(var url: String, var headers: Map<String, String>? = null)

suspend fun newAudioFile(
    url: String,
    initializer: suspend AudioFile.() -> Unit = { }
): AudioFile {
    val builder = AudioFile(url); builder.initializer(); return builder
}

// ---------- MainAPI ----------
object APIHolder {
    // CopyOnWrite: registrasi (proses muat plugin) kini dapat berjalan bersamaan
    // dengan dispatch provider lain di proses :ext (konkurensi terbatas).
    val allProviders: MutableList<MainAPI> = java.util.concurrent.CopyOnWriteArrayList()
    val allSyncApis: MutableList<SyncAPI> = java.util.concurrent.CopyOnWriteArrayList()
    fun addPluginMapping(api: MainAPI) { /* host: pemetaan nama->provider dikelola companion */ }
}

abstract class MainAPI {
    open var name = "NONE"
    open var mainUrl = "NONE"
    open var storedCredentials: String? = null
    open var canBeOverridden: Boolean = true
    open var sequentialMainPage: Boolean = false
    open var sequentialMainPageDelay: Long = 0L
    open var sequentialMainPageScrollDelay: Long = 0L
    var lastHomepageRequest: Long = 0L
    open var lang = "en"
    open val instantLinkLoading = false
    open val hasChromecastSupport = true
    open val hasDownloadSupport = true
    open val usesWebView = false
    var sourcePlugin: String? = null
    open val hasMainPage = false
    open val hasQuickSearch = false
    open val loadLinksTimeoutMs: Long? = null
    open val getMainPageTimeoutMs: Long? = null
    open val searchTimeoutMs: Long? = null
    open val quickSearchTimeoutMs: Long? = null
    open val loadTimeoutMs: Long? = null
    open val supportedSyncNames = setOf<SyncIdName>()
    open val supportedTypes = setOf(
        TvType.Movie, TvType.TvSeries, TvType.Cartoon, TvType.Anime, TvType.OVA
    )
    open val vpnStatus = VPNStatus.None
    open val providerType = ProviderType.DirectProvider
    open val mainPage = listOf(MainPageData("", "", false))

    open suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse? {
        throw NotImplementedError()
    }

    open suspend fun search(query: String, page: Int): SearchResponseList? {
        val results = search(query) ?: return null
        return newSearchResponseList(results, false)
    }

    open suspend fun search(query: String): List<SearchResponse>? {
        throw NotImplementedError()
    }

    open suspend fun quickSearch(query: String): List<SearchResponse>? {
        throw NotImplementedError()
    }

    open suspend fun load(url: String): LoadResponse? {
        throw NotImplementedError()
    }

    open suspend fun extractorVerifierJob(extractorData: String?) {
        throw NotImplementedError()
    }

    open suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        throw NotImplementedError()
    }

    open suspend fun getLoadUrl(name: SyncIdName, id: String): String? = null

    open fun getVideoInterceptor(extractorLink: ExtractorLink): Interceptor? = null

    companion object {
        /** Setelan provider (jalur upstream MainAPI): companion belum memuat
         *  setelan tersimpan per provider, jadi selalu nilai bawaan SettingsJson. */
        fun getSettingsForProvider(): SettingsJson = SettingsJson()
    }
}

fun MainAPI.fixUrl(url: String): String {
    if (url.startsWith("http://") || url.startsWith("https://")) return url
    val base = mainUrl.trimEnd('/')
    return if (url.startsWith("/")) base + url else "$base/$url"
}

fun MainAPI.fixUrlNull(url: String?): String? = url?.let { fixUrl(it) }

/** Wadah konteks aplikasi untuk stub CloudStreamApp (diisi companion saat start). */
object HostContextHolder {
    @Volatile var appContext: Context? = null
}

class CloudStreamApp {
    companion object {
        fun getContext(): Context =
            HostContextHolder.appContext ?: throw IllegalStateException("Konteks host belum diisi companion")
    }
}

object CommonActivity {
    fun getActivity(): Activity? = null
}

// ---------- LoadResponse tahap 2: Anime / Live / Torrent ----------
data class AnimeLoadResponse(
    var engName: String? = null,
    var japName: String? = null,
    override var name: String,
    override var url: String,
    override var apiName: String,
    override var type: TvType,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    var episodes: MutableMap<DubStatus, List<Episode>> = mutableMapOf(),
    var showStatus: ShowStatus? = null,
    override var plot: String? = null,
    override var tags: List<String>? = null,
    var synonyms: List<String>? = null,
    override var score: Score? = null,
    override var duration: Int? = null,
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var posterHeaders: Map<String, String>? = null,
    var nextAiring: NextAiring? = null,
    var seasonNames: List<SeasonData>? = null,
    override var backgroundPosterUrl: String? = null,
    override var logoUrl: String? = null,
    override var contentRating: String? = null,
    override var uniqueUrl: String = url
) : LoadResponse

data class LiveStreamLoadResponse(
    override var name: String,
    override var url: String,
    override var apiName: String,
    var dataUrl: String,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    override var plot: String? = null,
    override var type: TvType = TvType.Live,
    override var score: Score? = null,
    override var tags: List<String>? = null,
    override var duration: Int? = null,
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var posterHeaders: Map<String, String>? = null,
    override var backgroundPosterUrl: String? = null,
    override var logoUrl: String? = null,
    override var contentRating: String? = null,
    override var uniqueUrl: String = url
) : LoadResponse

data class TorrentLoadResponse(
    override var name: String,
    override var url: String,
    override var apiName: String,
    var magnet: String? = null,
    var torrent: String? = null,
    override var plot: String? = null,
    override var type: TvType = TvType.Torrent,
    override var posterUrl: String? = null,
    override var year: Int? = null,
    override var score: Score? = null,
    override var tags: List<String>? = null,
    override var duration: Int? = null,
    override var trailers: MutableList<TrailerData> = mutableListOf(),
    override var recommendations: List<SearchResponse>? = null,
    override var actors: List<ActorData>? = null,
    override var comingSoon: Boolean = false,
    override var syncData: MutableMap<String, String> = mutableMapOf(),
    override var posterHeaders: Map<String, String>? = null,
    override var backgroundPosterUrl: String? = null,
    override var logoUrl: String? = null,
    override var contentRating: String? = null,
    override var uniqueUrl: String = url
) : LoadResponse

suspend fun MainAPI.newAnimeLoadResponse(
    name: String, url: String, type: TvType,
    mal: Boolean = false,
    initializer: suspend AnimeLoadResponse.() -> Unit = { }
): AnimeLoadResponse {
    val builder = AnimeLoadResponse(
        name = name, url = url, apiName = this.name, type = type
    )
    builder.initializer(); return builder
}

/** Bentuk host dengan peta episode langsung (dipakai plugin uji companion). */
suspend fun MainAPI.newAnimeLoadResponse(
    name: String, url: String, type: TvType,
    episodes: MutableMap<DubStatus, List<Episode>>,
    initializer: suspend AnimeLoadResponse.() -> Unit = { }
): AnimeLoadResponse {
    val builder = AnimeLoadResponse(
        name = name, url = url, apiName = this.name, type = type, episodes = episodes
    )
    builder.initializer(); return builder
}

suspend fun MainAPI.newLiveStreamLoadResponse(
    name: String, url: String, dataUrl: String,
    initializer: suspend LiveStreamLoadResponse.() -> Unit = { }
): LiveStreamLoadResponse {
    val builder = LiveStreamLoadResponse(name = name, url = url, apiName = this.name, dataUrl = dataUrl)
    builder.initializer(); return builder
}

suspend fun MainAPI.newTorrentLoadResponse(
    name: String, url: String, magnet: String? = null, torrent: String? = null, plot: String? = null,
    initializer: suspend TorrentLoadResponse.() -> Unit = { }
): TorrentLoadResponse {
    val builder = TorrentLoadResponse(
        name = name, url = url, apiName = this.name, magnet = magnet, torrent = torrent, plot = plot
    )
    builder.initializer(); return builder
}

// ---------- Helper kompatibilitas tambahan (dirujuk plugin pihak ketiga) ----------

/** Decode Base64 (standar/URL-safe, toleran padding) — padanan MainAPIKt.base64Decode. */
fun base64Decode(string: String): String {
    val cleaned = string.trim()
    val bytes = try {
        java.util.Base64.getDecoder().decode(cleaned)
    } catch (e: IllegalArgumentException) {
        java.util.Base64.getUrlDecoder().decode(cleaned)
    }
    return String(bytes, Charsets.UTF_8)
}

fun base64DecodeArray(string: String): ByteArray {
    val cleaned = string.trim()
    return try {
        java.util.Base64.getDecoder().decode(cleaned)
    } catch (e: IllegalArgumentException) {
        java.util.Base64.getUrlDecoder().decode(cleaned)
    }
}

/** Menetapkan tanggal tayang episode dari string tanggal (format bawaan yyyy-MM-dd). */
fun Episode.addDate(date: String?, format: String? = null) {
    if (date.isNullOrBlank()) return
    val parsed = runCatching {
        java.text.SimpleDateFormat(format ?: "yyyy-MM-dd", java.util.Locale.US).parse(date.trim())
    }.getOrNull()
    if (parsed != null) this.date = parsed.time
}

/** Menandai status dub/sub pada hasil pencarian anime (bentuk 2-argumen library resmi). */
fun AnimeSearchResponse.addDubStatus(isDub: Boolean, episodes: Int? = null) {
    val status = if (isDub) DubStatus.Dubbed else DubStatus.Subbed
    val cur = dubStatus ?: mutableSetOf()
    cur.add(status)
    dubStatus = cur
    if (episodes != null) this.episodes[status] = episodes
}

/** Bentuk 4-argumen library resmi: keberadaan dub/sub beserta jumlah episodenya. */
fun AnimeSearchResponse.addDubStatus(
    dubExist: Boolean, subExist: Boolean, dubEpisodes: Int? = null, subEpisodes: Int? = null
) {
    val cur = dubStatus ?: mutableSetOf()
    if (dubExist) {
        cur.add(DubStatus.Dubbed)
        if (dubEpisodes != null) episodes[DubStatus.Dubbed] = dubEpisodes
    }
    if (subExist) {
        cur.add(DubStatus.Subbed)
        if (subEpisodes != null) episodes[DubStatus.Subbed] = subEpisodes
    }
    dubStatus = cur
}

/** Menetapkan jumlah episode bersub pada hasil pencarian anime. */
fun AnimeSearchResponse.addSub(episodes: Int? = null) {
    val cur = dubStatus ?: mutableSetOf()
    cur.add(DubStatus.Subbed)
    dubStatus = cur
    if (episodes != null) this.episodes[DubStatus.Subbed] = episodes
}

/** Menggabungkan daftar episode ke muatan anime per status dub/sub. */
fun AnimeLoadResponse.addEpisodes(status: DubStatus, episodes: List<Episode>) {
    this.episodes[status] = ((this.episodes[status] ?: emptyList()) + episodes)
}
