package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class EpisodePageTest {

    private val dexterWatchUrl =
        "https://www.dubbindo.site/watch/dexter-2006-season-1-episode-1_b6UdVjakCpbnBtM.html"

    private fun movieDetail(
        name: String = "Dexter 2006",
        url: String = dexterWatchUrl,
        typeRaw: String? = "Movie",
        dataUrl: String? = url,
        episodes: List<EpisodeData> = emptyList(),
        year: Int? = 2006,
    ) = TitleDetailData(
        providerId = "dubbindo",
        name = name,
        url = url,
        typeRaw = typeRaw,
        plot = "Sinopsis uji.",
        year = year,
        dataUrl = dataUrl,
        episodes = episodes,
        showStatus = null,
        genres = listOf("Drama"),
        posterUrl = "https://img.example.test/poster.jpg",
    )

    private fun searchItem(
        name: String,
        url: String,
        typeRaw: String? = "Movie",
        year: Int? = 2006,
    ) = SourceTitle(
        providerId = "dubbindo",
        providerName = "Dubbindo",
        providerLang = "id",
        name = name,
        url = url,
        typeRaw = typeRaw,
        posterUrl = "https://img.example.test/poster.jpg",
        year = year,
        quality = "1080p",
    )

    @Test
    fun dexterDubbindoUrlTerdeteksiSebagaiEpisode() {
        val signal = EpisodePageDetector.fromUrl(dexterWatchUrl)
        assertEquals(EpisodePageSignal(season = 1, episode = 1), signal)
    }

    @Test
    fun urlEpsSarangfilmTerdeteksi() {
        assertEquals(
            EpisodePageSignal(season = 1, episode = 1),
            EpisodePageDetector.fromUrl("https://sarangfilm.surf/eps/dexter-season-1-episode-1/"),
        )
        assertEquals(
            EpisodePageSignal(season = null, episode = 7),
            EpisodePageDetector.fromUrl("https://sarangfilm.surf/eps/dexter-episode-7/"),
        )
        assertNull(EpisodePageDetector.fromUrl("https://sarangfilm.surf/eps/dexter-episode/"))
    }

    @Test
    fun urlKompakS01E01Terdeteksi() {
        assertEquals(
            EpisodePageSignal(season = 1, episode = 1),
            EpisodePageDetector.fromUrl("https://example.test/watch/dexter-s01e01-indo.html"),
        )
        assertEquals(
            EpisodePageSignal(season = 1, episode = 12),
            EpisodePageDetector.fromUrl("https://example.test/watch/dexter_s1e12.html"),
        )
        assertNull(EpisodePageDetector.fromUrl("https://example.test/watch/abcs01e01def.html"))
    }

    @Test
    fun normalisasiMembentukSatuEpisodeSerial() {
        val detail = movieDetail()
        val normalized = EpisodePageNormalizer.normalizeDetail(detail)

        assertEquals("TvSeries", normalized.typeRaw)
        assertEquals(TitleKind.SERIES, normalized.kind)
        assertEquals(1, normalized.episodes.size)
        assertEquals(1, normalized.episodes[0].episode)
        assertEquals(1, normalized.episodes[0].season)
        assertEquals(detail.dataUrl, normalized.episodes[0].data)
        assertNull(normalized.episodes[0].name)
        assertNull(normalized.episodes[0].posterUrl)
        assertNull(normalized.dataUrl)
        assertEquals("Dexter 2006", normalized.name)
        assertEquals(detail.plot, normalized.plot)
        assertEquals(detail.year, normalized.year)

        val dirtyNameDetail = movieDetail(name = "Dexter Season 1 Episode 1")
        assertEquals("Dexter", EpisodePageNormalizer.normalizeDetail(dirtyNameDetail).name)
    }

    @Test
    fun urlFilmTanpaTokenEpisodeTidakBerubah() {
        val detail = movieDetail(
            name = "In a Holidaze",
            url = "https://www.dubbindo.site/watch/in-a-holidaze-2026_ab12cd34.html",
            year = 2026,
        )
        assertSame(detail, EpisodePageNormalizer.normalizeDetail(detail))
        assertNull(
            EpisodePageDetector.fromUrl(
                "https://www.dubbindo.site/watch/dexter-season-1-episode_b6UdVjakCpbnBtM.html",
            ),
        )
    }

    @Test
    fun serialTvTidakDinormalisasi() {
        val seriesDetail = movieDetail(
            name = "Dexter",
            url = "https://kawanfilm.test/tv/dexter-2006/",
            typeRaw = "TvSeries",
            dataUrl = null,
            episodes = listOf(EpisodeData(data = "ep1", name = "Episode 1", season = 1, episode = 1)),
        )
        assertSame(seriesDetail, EpisodePageNormalizer.normalizeDetail(seriesDetail))

        val animeDetail = movieDetail(
            name = "Boruto",
            url = "https://samehadaku.test/boruto-episode-1/",
            typeRaw = "Anime",
            dataUrl = null,
            episodes = listOf(EpisodeData(data = "ep1", name = "Episode 1", season = null, episode = 1)),
        )
        assertSame(animeDetail, EpisodePageNormalizer.normalizeDetail(animeDetail))

        assertNull(EpisodePageDetector.fromUrl("https://kawanfilm.test/tv/dexter-2006/"))
        assertNull(EpisodePageDetector.fromUrl("https://kawanfilm.test/tv/dexter-season-1-episode-1/"))
    }

    @Test
    fun filmDenganKataEpisodeDiJudulTidakBerubah() {
        val detail = movieDetail(
            name = "Star Wars: Episode III - Revenge of the Sith",
            url = "https://www.dubbindo.site/watch/star-wars-episode-iii-revenge-of-the-sith_ab12cd34.html",
            year = 2005,
        )
        assertSame(detail, EpisodePageNormalizer.normalizeDetail(detail))
        assertNull(
            EpisodePageDetector.fromUrl(
                "https://www.dubbindo.site/watch/star-wars-episode-3_ab12cd34.html",
            ),
        )
    }

    @Test
    fun itemCariDexterDinormalisasi() {
        val item = searchItem(
            name = "Dexter (2006) Episode 1",
            url = dexterWatchUrl,
        )
        val normalized = EpisodePageNormalizer.normalizeSearchItem(item)

        assertEquals("TvSeries", normalized.typeRaw)
        assertEquals(TitleKind.SERIES, normalized.kind)
        assertEquals(item.copy(typeRaw = "TvSeries"), normalized)

        val nameOnlyItem = searchItem(
            name = "Dexter Season 1 Episode 1",
            url = "https://example.test/title/dexter",
        )
        assertEquals(
            EpisodePageSignal(season = 1, episode = 1),
            EpisodePageDetector.fromSearchItem(nameOnlyItem),
        )
        assertEquals(TitleKind.SERIES, EpisodePageNormalizer.normalizeSearchItem(nameOnlyItem).kind)
    }

    @Test
    fun itemCariFilmTidakBerubah() {
        val item = searchItem(
            name = "In a Holidaze",
            url = "https://www.dubbindo.site/watch/in-a-holidaze-2026_ab12cd34.html",
            year = 2026,
        )
        assertSame(item, EpisodePageNormalizer.normalizeSearchItem(item))
    }

    @Test
    fun tahunDiSlugTidakMemantik() {
        assertNull(
            EpisodePageDetector.fromUrl(
                "https://www.dubbindo.site/watch/dexter-2006_b6UdVjakCpbnBtM.html",
            ),
        )
        assertNull(EpisodePageDetector.fromUrl("/watch/dexter-2006_b6UdVjakCpbnBtM.html"))
    }
}
