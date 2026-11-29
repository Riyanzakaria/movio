package com.streamingmodular.testprovider

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.utils.AppUtils.tryParseJson
import com.lagradost.cloudstream3.utils.ExtractorLink

data class UjiDto(val judul: String = "", val tahun: Int = 0)

/** Extension uji v2 buatan sendiri (MIT) — ditulis terhadap host-api v2 (BasePlugin + MainAPI suspend). */
@CloudstreamPlugin
class TestPlugin : BasePlugin() {
    override fun load() {
        registerMainAPI(TestProvider())
        registerMainAPI(TestProviderB())
        registerSyncAPI(TestSyncProvider())
        registerExtractorAPI(UjiExtractor)
    }
}

/** Provider kedua untuk uji isolasi cookie per provider. */
class TestProviderB : MainAPI() {
    override var name = "TestProviderB"
    override var mainUrl = "http://10.0.2.2:18080"
    override var lang = "id"
    override val supportedTypes = setOf(TvType.Movie)

    override suspend fun search(query: String): List<SearchResponse> {
        return when (query) {
            "cookieset" -> {
                app.get("http://10.0.2.2:18080/set-cookie?v=xyz789")
                val echo = app.get("http://10.0.2.2:18080/echo-cookie").text
                listOf(newMovieSearchResponse(echo, "/cookie-b", TvType.Movie) { year = 2026 })
            }
            "cookiecheck" -> {
                val echo = app.get("http://10.0.2.2:18080/echo-cookie").text
                listOf(newMovieSearchResponse(echo, "/cookie-b", TvType.Movie) { year = 2026 })
            }
            else -> emptyList()
        }
    }
}

/** SyncAPI uji (pelacak metadata ala AniList, tanpa akun nyata). */
class TestSyncProvider : com.lagradost.cloudstream3.syncproviders.SyncAPI() {
    override var name: String = "TestSync"
    override val syncIdName = SyncIdName.AniList

    override suspend fun search(
        auth: com.lagradost.cloudstream3.syncproviders.AuthData?,
        query: String
    ): List<SyncSearchResult> = listOf(
        SyncSearchResult(
            name = "Sync: $query", apiName = "TestSync", syncId = "sync-42",
            url = "https://example.invalid/sync/42", posterUrl = null, type = TvType.Anime
        )
    )

    override suspend fun load(
        auth: com.lagradost.cloudstream3.syncproviders.AuthData?,
        id: String
    ): SyncResult = SyncResult(
        id = id, title = "Judul Sync Uji", totalEpisodes = 12,
        synopsis = "Sinopsis sync uji", genres = listOf("Aksi", "Drama")
    )
}

/** Extractor uji: semua URL di bawah server lokal diperlakukan sebagai HLS. */
object UjiExtractor : com.lagradost.cloudstream3.utils.ExtractorApi() {
    override var name = "UjiExtractor"
    override var mainUrl = "http://10.0.2.2:18080"

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        com.lagradost.cloudstream3.utils.M3u8Helper.generateM3u8(name, url, referer ?: mainUrl).forEach(callback)
    }
}

class TestProvider : MainAPI() {
    override var name = "TestProvider"
    override var mainUrl = "https://example.invalid"
    override var lang = "id"
    override val hasMainPage = true
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries)
    override val mainPage = mainPageOf("home" to "Uji Pilihan")

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        return newHomePageResponse(
            request.name,
            listOf(
                newMovieSearchResponse("Film Uji Satu", "/film-satu", TvType.Movie) {
                    posterUrl = "https://example.invalid/p1.jpg"; year = 2024
                },
                newTvSeriesSearchResponse("Serial Uji Dua", "/serial-dua") { year = 2025 }
            )
        )
    }

    override suspend fun search(query: String): List<SearchResponse> {
        // Compatibility Suite: permukaan API upstream yang baru dicerminkan
        if (query.startsWith("suite:")) {
            // Kail konkurensi: "suite:delay:<ms>" menahan dispatch selama <ms>
            // untuk membuktikan provider lambat tidak memblokir provider lain.
            val q0 = query.removePrefix("suite:")
            if (q0.startsWith("delay:")) {
                Thread.sleep(q0.removePrefix("delay:").toLong())
                return listOf(newMovieSearchResponse("SUITE delay:OK", "/suite", TvType.Movie) { year = 2026 })
            }
            val hasil: String = when (query.removePrefix("suite:")) {
                "stringutils" -> with(com.lagradost.cloudstream3.utils.StringUtils) {
                    val enc = "film uji & senja".encodeUrl()
                    if (enc.decodeUrl() == "film uji & senja") "OK" else "FAIL:$enc"
                }
                "jsunpack" -> {
                    val packed = "eval(function(p,a,c,k,e,d){}('0 1',10,2,'hello|world'.split('|'),0,{}))"
                    val out = com.lagradost.cloudstream3.utils.JsUnpacker(packed).unpack()
                    if (out == "hello world") "OK" else "FAIL:$out"
                }
                "coroutines" -> {
                    val v = with(com.lagradost.cloudstream3.utils.Coroutines) { "uji".ioWork { 40 + 2 } }
                    if (v == 42) "OK" else "FAIL:$v"
                }
                "plugindata" -> {
                    // BasePlugin.saveData/loadData/removeData host: tulis -> baca -> hapus.
                    val ok = try {
                        val p = TestPlugin()
                        p.filename = "suite-data"
                        p.saveData("sapaan", "halo-suite")
                        val balik = p.loadData<String>("sapaan")
                        p.removeData("sapaan")
                        balik == "halo-suite" && p.loadData<String>("sapaan") == null
                    } catch (e: Exception) { false }
                    if (ok) "OK" else "FAIL"
                }
                "shortlink" -> {
                    val a = com.lagradost.cloudstream3.utils.ShortLink.isShortLink("https://bit.ly/xyz")
                    val b = com.lagradost.cloudstream3.utils.ShortLink.isShortLink("https://example.com/x")
                    if (a && !b) "OK" else "FAIL:$a/$b"
                }
                else -> "FAIL:tak dikenal"
            }
            return listOf(newMovieSearchResponse("SUITE ${query.removePrefix("suite:")}:$hasil", "/suite", TvType.Movie) { year = 2026 })
        }
        // Tahap 3: cabang uji error & jaringan
        when (query) {
            "boom" -> throw RuntimeException("ledakan uji")
            "netblock" -> {
                app.get("http://example.com/")
                error("tidak tercapai")
            }
            "nettest" -> {
                val title = app.get("http://10.0.2.2:18080/hello.html").document.title()
                return listOf(newMovieSearchResponse(title, "/net", TvType.Movie) { year = 2026 })
            }
            "cookietest" -> {
                app.get("http://10.0.2.2:18080/set-cookie?v=abc123")
                val echo = app.get("http://10.0.2.2:18080/echo-cookie").text
                return listOf(newMovieSearchResponse(echo, "/cookie", TvType.Movie) { year = 2026 })
            }
            "cookiecheck" -> {
                val echo = app.get("http://10.0.2.2:18080/echo-cookie").text
                return listOf(newMovieSearchResponse(echo, "/cookie", TvType.Movie) { year = 2026 })
            }
        }
        // Tahap 2: amap (ParCollections) + addQuality (getQualityFromString)
        val hasil = listOf("Hasil Uji: $query").amap { judul ->
            newMovieSearchResponse(judul, "/hasil", TvType.Movie) { year = 2026 }
        }
        hasil.firstOrNull()?.addQuality("HD")
        return hasil
    }

    override fun getVideoInterceptor(extractorLink: ExtractorLink): okhttp3.Interceptor? = null

    override suspend fun load(url: String): LoadResponse {
        if (url.contains("anime")) {
            // Tahap 2: AnimeLoadResponse + newEpisode
            return newAnimeLoadResponse(
                name = "Anime Uji Tiga", url = url, type = TvType.Anime,
                episodes = mutableMapOf(
                    DubStatus.Subbed to listOf(
                        newEpisode("data:ep1") { name = "Episode 1"; season = 1; episode = 1 },
                        newEpisode("data:ep2") { name = "Episode 2"; season = 1; episode = 2 }
                    )
                )
            ) {
                plot = "Plot anime uji."
                year = 2025
                showStatus = ShowStatus.Ongoing
            }
        }
        // Tahap 2: AppUtils.tryParseJson (Jackson host)
        val dto = tryParseJson<UjiDto>("{\"judul\":\"Film Uji Satu\",\"tahun\":2024}")
        return newMovieLoadResponse(
            name = dto?.judul ?: "Film Uji Satu", url = url, type = TvType.Movie, dataUrl = "data:film-satu"
        ) {
            plot = "Plot film uji."
            year = dto?.tahun ?: 2024
            posterUrl = "https://example.invalid/p1.jpg"
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        // Tahap 3b: selesaikan URL lewat extractor terdaftar (loadExtractor -> UjiExtractor -> M3u8Helper)
        if (data.startsWith("ext:")) {
            return com.lagradost.cloudstream3.utils.loadExtractor(data.removePrefix("ext:"), mainUrl, subtitleCallback, callback)
        }
        return false
    }
}
