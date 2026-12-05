package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TmdbMatchTest {

    @Test
    fun rejectsMismatchingYearAndKindConservatively() {
        val candidates = listOf(
            TmdbCandidate(
                tmdbId = 1,
                mediaType = TmdbMediaType.MOVIE,
                title = "Attack on Titan",
                releaseYear = 2015,
            ),
            TmdbCandidate(
                tmdbId = 2,
                mediaType = TmdbMediaType.TV,
                title = "Attack on Titan",
                releaseYear = 2013,
            ),
        )
        // Seri TV dengan tahun jauh berbeda tetap ditolak bila judul tidak menyebut musim.
        assertNull(
            TmdbMatcher.bestMatch(
                queryName = "Attack on Titan",
                queryYear = 2023,
                kind = TitleKind.SERIES,
                candidates = candidates,
            ),
        )
        // Namun seri dengan penanda Season 4 bisa cocok ke TV induk TMDB.
        val seasonMatch = TmdbMatcher.bestMatch(
            queryName = "Attack on Titan Season 4",
            queryYear = 2023,
            kind = TitleKind.ANIME,
            candidates = candidates,
        )
        assertEquals(2, seasonMatch?.tmdbId)
    }

    @Test
    fun rejectsLowSimilarityUnrelatedTitle() {
        val candidates = listOf(
            TmdbCandidate(
                tmdbId = 99,
                mediaType = TmdbMediaType.MOVIE,
                title = "Completely Different Movie Title",
                releaseYear = 2024,
            ),
        )
        assertNull(
            TmdbMatcher.bestMatch(
                queryName = "Judul Lokal Spesifik",
                queryYear = 2024,
                kind = TitleKind.MOVIE,
                candidates = candidates,
            ),
        )
    }

    @Test
    fun resolvesEpisodeCoverChainInStrictFiveLayerOrder() {
        assertEquals(
            EpisodeCoverLayer.TMDB_STILL,
            EpisodeCoverChain.resolve("https://still", "/local.webp", "https://ep", "https://poster").layer,
        )
        assertEquals(
            EpisodeCoverLayer.LOCAL_FRAME,
            EpisodeCoverChain.resolve(null, "/local.webp", "https://ep", "https://poster").layer,
        )
        assertEquals(
            EpisodeCoverLayer.PROVIDER_EPISODE,
            EpisodeCoverChain.resolve(null, null, "https://ep", "https://poster").layer,
        )
        assertEquals(
            EpisodeCoverLayer.SERIES_POSTER_16X9,
            EpisodeCoverChain.resolve(null, null, null, "https://poster").layer,
        )
        assertEquals(
            EpisodeCoverLayer.POSTER_MACHINE,
            EpisodeCoverChain.resolve(null, null, null, null).layer,
        )
    }

    @Test
    fun extractsSeasonNumberFromSeriesTitleOrEpisode() {
        assertEquals(2, TmdbSeasonExtractor.seasonNumber("Solo Leveling Season 2", EpisodeData("d", "Ep 1", null, 1)))
        assertEquals(3, TmdbSeasonExtractor.seasonNumber("Jujutsu Kaisen", EpisodeData("d", "Ep 4", season = 3, episode = 4)))
        assertEquals(1, TmdbSeasonExtractor.seasonNumber("Frieren", EpisodeData("d", "Episode 1", null, 1)))
        assertEquals(2, TmdbSeasonExtractor.seasonNumber("Black Clover Season II", EpisodeData("d", "Ep 1", null, 1)))
        assertEquals(2, TmdbSeasonExtractor.seasonNumber("Sasaki to Pii-chan Season 2", EpisodeData("d", "Ep 1", null, 1)))
    }

    @Test
    fun matchesSasakiToPiiChanSeason2ViaAlternativeTitleAndHandlesDecoratedBlackClover() {
        assertEquals("Sasaki to Pii-chan", TmdbMatcher.searchQuery("Sasaki to Pii-chan Season 2"))
        assertEquals("black clover", TmdbMatcher.comparableTitle("Black Clover Season 2 (2026) [Sub Indo]"))

        val sasakiWithoutAlt = listOf(
            TmdbCandidate(
                tmdbId = 206630,
                mediaType = TmdbMediaType.TV,
                title = "Sasaki and Peeps",
                originalTitle = "佐々木とピーちゃん",
                releaseYear = 2024,
                backdropUrl = "https://image.tmdb.org/t/p/original/sasaki.jpg",
            ),
        )
        // Tanpa alternativeTitles, padanan romaji vs judul Inggris memang gagal di skor judul.
        assertNull(
            TmdbMatcher.bestMatch(
                queryName = "Sasaki to Pii-chan Season 2",
                queryYear = 2026,
                kind = TitleKind.ANIME,
                candidates = sasakiWithoutAlt,
            ),
        )

        val sasakiWithAlt = listOf(
            sasakiWithoutAlt.first().copy(alternativeTitles = listOf("Sasaki to Pii-chan")),
        )
        val matchedSasaki = TmdbMatcher.bestMatch(
            queryName = "Sasaki to Pii-chan Season 2",
            queryYear = 2026,
            kind = TitleKind.ANIME,
            candidates = sasakiWithAlt,
        )
        assertEquals(206630, matchedSasaki?.tmdbId)

        val blackCloverCandidates = listOf(
            TmdbCandidate(
                tmdbId = 73223,
                mediaType = TmdbMediaType.TV,
                title = "Black Clover",
                originalTitle = "ブラッククローバー",
                releaseYear = 2017,
                backdropUrl = "https://image.tmdb.org/t/p/original/bc.jpg",
            ),
        )
        val matchedBc = TmdbMatcher.bestMatch(
            queryName = "Black Clover Season 2 (2026)",
            queryYear = 2026,
            kind = TitleKind.ANIME,
            candidates = blackCloverCandidates,
        )
        assertEquals(73223, matchedBc?.tmdbId)
    }

    @Test
    fun mapsProviderSeasonsToSingleMegaSeasonAndMultiSeasonTmdbStructures() {
        // Kasus 1: Black Clover di TMDB 1 musim (170 ep), provider menjualnya sebagai Season 2.
        val megaSeason = TmdbEnrichment(
            tmdbId = 73223,
            mediaType = TmdbMediaType.TV,
            title = "Black Clover",
            seasonCount = 1,
            seasonCounts = mapOf(1 to 170),
            episodesBySeason = mapOf(
                1 to (1..170).map { ep ->
                    TmdbEpisodeInfo(season = 1, episode = ep, stillUrl = "https://img/bc_$ep.jpg")
                },
            ),
        )
        // Penomoran lanjutan (Ep 52..102) maupun reset (Ep 1..51) tetap menemukan still dari Musim 1 TMDB.
        assertEquals(
            "https://img/bc_52.jpg",
            TmdbSeasonExtractor.findEpisodeInfo(
                enrichment = megaSeason,
                seriesTitle = "Black Clover Season 2",
                episode = EpisodeData("d", "Black Clover Season 2 Episode 52", null, 52),
                resolvedEpisodeNumber = 52,
            )?.stillUrl,
        )
        assertEquals(
            "https://img/bc_1.jpg",
            TmdbSeasonExtractor.findEpisodeInfo(
                enrichment = megaSeason,
                seriesTitle = "Black Clover Season 2",
                episode = EpisodeData("d", "Black Clover Season 2 Episode 1", null, 1),
                resolvedEpisodeNumber = 1,
            )?.stillUrl,
        )

        // Kasus 2: Sasaki to Pii-chan TMDB punya Musim 1 (12 ep) & Musim 2 (12 ep).
        val multiSeason = TmdbEnrichment(
            tmdbId = 206630,
            mediaType = TmdbMediaType.TV,
            title = "Sasaki and Peeps",
            seasonCount = 2,
            seasonCounts = mapOf(1 to 12, 2 to 12),
            episodesBySeason = mapOf(
                1 to (1..12).map { TmdbEpisodeInfo(1, it, stillUrl = "https://img/s1_$it.jpg") },
                2 to (1..12).map { TmdbEpisodeInfo(2, it, stillUrl = "https://img/s2_$it.jpg") },
            ),
        )
        assertEquals(
            "https://img/s2_3.jpg",
            TmdbSeasonExtractor.findEpisodeInfo(
                enrichment = multiSeason,
                seriesTitle = "Sasaki to Pii-chan Season 2",
                episode = EpisodeData("d", "Episode 3", null, 3),
                resolvedEpisodeNumber = 3,
            )?.stillUrl,
        )
        // Kasus 3: Provider menggabungkan 24 episode dalam satu daftar tanpa penanda Season 2.
        assertEquals(
            "https://img/s2_2.jpg",
            TmdbSeasonExtractor.findEpisodeInfo(
                enrichment = multiSeason,
                seriesTitle = "Sasaki to Pii-chan",
                episode = EpisodeData("d", "Episode 14", null, 14),
                resolvedEpisodeNumber = 14,
            )?.stillUrl,
        )

        // Kasus 4: Musim tengah hilang -> berhenti aman tanpa salah lompat ke Musim 3.
        val gapped = TmdbEnrichment(
            tmdbId = 999,
            mediaType = TmdbMediaType.TV,
            title = "Test",
            seasonCount = 3,
            episodesBySeason = mapOf(
                1 to (1..12).map { TmdbEpisodeInfo(1, it, stillUrl = "https://img/s1_$it.jpg") },
                3 to (1..12).map { TmdbEpisodeInfo(3, it, stillUrl = "https://img/s3_$it.jpg") },
            ),
        )
        assertNull(
            TmdbSeasonExtractor.findEpisodeInfo(
                enrichment = gapped,
                seriesTitle = "Test Season 2",
                episode = EpisodeData("d", "Episode 15", null, 15),
                resolvedEpisodeNumber = 15,
            ),
        )
    }

    @Test
    fun matchesBareTrailingYearDexterTo2006SeriesAndRejectsNewBlood2021() {
        assertEquals("Dexter", TmdbMatcher.fallbackBaseQuery("Dexter 2006"))
        assertEquals(listOf("Dexter"), TmdbMatcher.fallbackQueries("Dexter 2006"))
        assertEquals(
            HomeTitleNormalizer.TrailingYearSplit("Dexter", 2006),
            TmdbMatcher.splitTrailingYearQuery("Dexter 2006"),
        )
        assertNull(TmdbMatcher.fallbackBaseQuery("1917"))
        assertNull(TmdbMatcher.splitTrailingYearQuery("1917"))

        val dexter2006 = TmdbCandidate(
            tmdbId = 1405,
            mediaType = TmdbMediaType.TV,
            title = "Dexter",
            releaseYear = 2006,
            backdropUrl = "https://image.tmdb.org/t/p/original/dexter.jpg",
        )
        val dexterNewBlood = TmdbCandidate(
            tmdbId = 131927,
            mediaType = TmdbMediaType.TV,
            title = "Dexter: New Blood",
            releaseYear = 2021,
            backdropUrl = "https://image.tmdb.org/t/p/original/new_blood.jpg",
        )

        val matched = TmdbMatcher.bestMatch(
            queryName = "Dexter 2006",
            queryYear = null,
            kind = TitleKind.SERIES,
            candidates = listOf(dexterNewBlood, dexter2006),
        )
        assertEquals(1405, matched?.tmdbId)

        val matchedWithExplicitYear = TmdbMatcher.bestMatch(
            queryName = "Dexter 2006",
            queryYear = 2006,
            kind = TitleKind.SERIES,
            candidates = listOf(dexterNewBlood, dexter2006),
        )
        assertEquals(1405, matchedWithExplicitYear?.tmdbId)

        assertNull(
            TmdbMatcher.bestMatch(
                queryName = "Dexter 2006",
                queryYear = null,
                kind = TitleKind.SERIES,
                candidates = listOf(dexterNewBlood),
            ),
        )

        val joker2019 = TmdbCandidate(
            tmdbId = 475557,
            mediaType = TmdbMediaType.MOVIE,
            title = "Joker",
            releaseYear = 2019,
        )
        val joker2024 = TmdbCandidate(
            tmdbId = 889737,
            mediaType = TmdbMediaType.MOVIE,
            title = "Joker: Folie à Deux",
            releaseYear = 2024,
        )
        assertEquals("Joker", TmdbMatcher.fallbackBaseQuery("Joker 2019"))
        assertEquals(
            475557,
            TmdbMatcher.bestMatch(
                queryName = "Joker 2019",
                queryYear = null,
                kind = TitleKind.MOVIE,
                candidates = listOf(joker2024, joker2019),
            )?.tmdbId,
        )

        val wonderWoman1984 = TmdbCandidate(
            tmdbId = 464052,
            mediaType = TmdbMediaType.MOVIE,
            title = "Wonder Woman 1984",
            releaseYear = 2020,
        )
        assertEquals(
            464052,
            TmdbMatcher.bestMatch(
                queryName = "Wonder Woman 1984",
                queryYear = null,
                kind = TitleKind.MOVIE,
                candidates = listOf(wonderWoman1984),
            )?.tmdbId,
        )
    }
}
