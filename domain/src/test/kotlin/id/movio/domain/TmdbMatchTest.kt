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
    }
}
