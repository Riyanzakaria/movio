package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodePageCollapserTest {

    private fun title(
        name: String,
        providerId: String = "samehadaku",
        typeRaw: String? = "Anime",
        year: Int? = null,
        url: String = "https://example.test/$providerId/${name.hashCode()}",
    ) = SourceTitle(
        providerId = providerId,
        providerName = providerId,
        providerLang = "id",
        name = name,
        url = url,
        typeRaw = typeRaw,
        posterUrl = null,
        year = year,
        quality = null,
    )

    // Bentuk nyata dari probe bangku: Samehadaku menjawab "Boruto"
    // dengan 20 halaman episode, bukan kartu seri.
    private fun borutoEpisodePages(count: Int = 20): List<SourceTitle> =
        (0 until count).map { i ->
            val n = 293 - i
            title(
                name = if (i == 0) "Boruto Episode $n (Part 1 END)" else "Boruto Episode $n",
                url = "https://v2.samehadaku.how/boruto-episode-$n/",
            )
        }

    @Test
    fun twentyEpisodePagesCollapseToOneSeriesCard() {
        val collapsed = EpisodePageCollapser.collapse(borutoEpisodePages())
        assertEquals(1, collapsed.size)
        assertEquals("Boruto", collapsed[0].name)
        assertEquals("samehadaku", collapsed[0].providerId)
        // Wakil membawa URL halaman episode pertama: load() pada URL itu
        // mengembalikan detail serinya di provider ini.
        assertEquals("https://v2.samehadaku.how/boruto-episode-293/", collapsed[0].url)
    }

    @Test
    fun differentSeriesWithSimilarPrefixesStaySeparate() {
        val items = listOf(
            title("Naruto Episode 1"),
            title("Naruto Episode 2"),
            title("Naruto Shippuden Episode 1"),
            title("Naruto Shippuden Episode 2"),
        )
        val collapsed = EpisodePageCollapser.collapse(items)
        assertEquals(2, collapsed.size)
        assertEquals(listOf("Naruto", "Naruto Shippuden"), collapsed.map { it.name })
    }

    @Test
    fun movieWithoutEpisodeMarkerIsUntouched() {
        val movie = title("Boruto: Naruto the Movie", typeRaw = "Movie")
        val collapsed = EpisodePageCollapser.collapse(listOf(movie) + borutoEpisodePages(3))
        assertEquals(2, collapsed.size)
        assertEquals(movie, collapsed[0])
        assertEquals("Boruto", collapsed[1].name)
    }

    @Test
    fun movieKindWithEpisodeWordsIsNotCollapsed() {
        // "Episode" di judul film adalah bagian judul, bukan halaman episode.
        val items = listOf(
            title("Kisah Episode 1", typeRaw = "Movie"),
            title("Kisah Episode 2", typeRaw = "Movie"),
        )
        assertEquals(items, EpisodePageCollapser.collapse(items))
    }

    @Test
    fun seriesCardWinsOverEpisodePages() {
        val seriesCard = title("Boruto", url = "https://v2.samehadaku.how/anime/boruto/")
        val items = listOf(seriesCard) + borutoEpisodePages(3)
        val collapsed = EpisodePageCollapser.collapse(items)
        assertEquals(1, collapsed.size)
        assertEquals(seriesCard, collapsed[0])
    }

    @Test
    fun singleEpisodePageStaysAsIs() {
        val items = borutoEpisodePages(1)
        assertEquals(items, EpisodePageCollapser.collapse(items))
        assertEquals(
            items,
            EpisodePageCollapser.collapseRails(
                listOf(HomeRailData("samehadaku", "Samehadaku", "Latest", items)),
            ).single().items,
        )
    }

    @Test
    fun weakTrailingNumbersAreOnlyConfirmedByHomeRails() {
        val items = listOf(
            title("Gundam Build Divers Re:RISE - 18"),
            title("Gundam Build Divers Re:RISE - 19"),
        )
        assertEquals(items, EpisodePageCollapser.collapse(items))

        val folded = EpisodePageCollapser.collapseRails(
            listOf(HomeRailData("samehadaku", "Samehadaku", "Latest", items)),
        ).flatMap { it.items }
        assertEquals(1, folded.size)
        assertEquals(
            "Gundam Build Divers Re:RISE",
            HomeTitleNormalizer.parse(folded.single().name).cleanTitle,
        )
        assertEquals(
            "Ep. 19",
            HomeTitleNormalizer.parse(folded.single().name).episodeBadge,
        )
    }

    @Test
    fun splitEpisodePartsFoldUsingEpisodeNumberNotPartNumber() {
        val parts = listOf(
            title("Split Series EP18_part1"),
            title("Split Series EP18_part2"),
        )
        val folded = EpisodePageCollapser.collapseRails(
            listOf(HomeRailData("samehadaku", "Samehadaku", "Latest", parts)),
        ).flatMap { it.items }
        assertEquals(1, folded.size)
        assertEquals("Split Series Episode 18", folded.single().name)
        assertEquals(
            "Ep. 18",
            HomeTitleNormalizer.parse(folded.single().name).episodeBadge,
        )

        val wordParts = listOf(
            title("Word Series Episode 18 Part 1"),
            title("Word Series Episode 18 Part 2"),
        )
        val wordFolded = EpisodePageCollapser.collapseRails(
            listOf(HomeRailData("samehadaku", "Samehadaku", "Latest", wordParts)),
        ).flatMap { it.items }
        assertEquals(1, wordFolded.size)
        assertEquals("Word Series Episode 18", wordFolded.single().name)
    }

    @Test
    fun barePartCandidatesNeedGroupingEvidenceAndNeverFoldMovies() {
        val lonePart = title("Lone Series Part 1")
        assertEquals(
            listOf(lonePart),
            EpisodePageCollapser.collapseRails(
                listOf(HomeRailData("samehadaku", "Samehadaku", "Latest", listOf(lonePart))),
            ).single().items,
        )

        val partPairs = listOf(
            title("Grouped Series Part 1"),
            title("Grouped Series Part 2"),
        )
        val folded = EpisodePageCollapser.collapseRails(
            listOf(HomeRailData("samehadaku", "Samehadaku", "Latest", partPairs)),
        ).flatMap { it.items }
        assertEquals(1, folded.size)
        assertEquals("Grouped Series", folded.single().name)
        assertNull(HomeTitleNormalizer.parse(folded.single().name).episodeBadge)

        val filmControls = listOf(
            title("The Godfather Part II", typeRaw = "Movie"),
            title("Harry Potter and the Deathly Hallows: Part 1", typeRaw = "Movie"),
            title("Dune: Part Two", typeRaw = "Movie"),
        )
        assertEquals(
            filmControls,
            EpisodePageCollapser.collapseRails(
                listOf(HomeRailData("movies", "Movies", "Popular", filmControls)),
            ).single().items,
        )
    }

    @Test
    fun episodePagesFromDifferentProvidersDoNotMerge() {
        val items = borutoEpisodePages(3) + listOf(
            title("Boruto Episode 10", providerId = "lain"),
            title("Boruto Episode 11", providerId = "lain"),
        )
        val collapsed = EpisodePageCollapser.collapse(items)
        assertEquals(2, collapsed.size)
        assertEquals(listOf("samehadaku", "lain"), collapsed.map { it.providerId })
    }

    @Test
    fun orderOfOtherResultsIsPreserved() {
        val before = title("Pembuka", providerId = "otakudesu")
        val after = title("Penutup", providerId = "otakudesu")
        val items = listOf(before) + borutoEpisodePages(3) + listOf(after)
        val collapsed = EpisodePageCollapser.collapse(items)
        assertEquals(listOf("Pembuka", "Boruto", "Penutup"), collapsed.map { it.name })
    }

    @Test
    fun seriesNameDetectionRejectsNonEpisodeResults() {
        assertNull(EpisodePageCollapser.seriesNameOf(title("Boruto")))
        assertNull(EpisodePageCollapser.seriesNameOf(title("Episode 12")))
        assertNull(EpisodePageCollapser.seriesNameOf(title("Boruto The Movie", typeRaw = "Movie")))
        assertEquals(
            "Boruto",
            EpisodePageCollapser.seriesNameOf(title("Boruto Episode 293 (Part 1 END)")),
        )
        assertEquals(
            "Boruto: Naruto Next Generations",
            EpisodePageCollapser.seriesNameOf(
                title("Boruto: Naruto Next Generations Episode 12 Subtitle Indonesia"),
            ),
        )
    }

    @Test
    fun borutoCaseEndToEndGrouping() {
        // Kasus bangku penuh: Otakudesu memberi kartu seri, Samehadaku
        // memberi 20 halaman episode. Sesudah dilipat lalu dikelompokkan,
        // pengguna melihat dua kartu seri — bukan 21 kartu.
        val otakudesu = title(
            "Boruto: Naruto Next Generations Subtitle Indonesia",
            providerId = "otakudesu",
            url = "https://otakudesu.blog/anime/borot-sub-indo/",
        )
        val items = listOf(otakudesu) + borutoEpisodePages()
        val groups = TitleGrouper.group(EpisodePageCollapser.collapse(items))
        assertEquals(2, groups.size)
        val samehadakuGroup = groups.first { it.primary.providerId == "samehadaku" }
        assertEquals("Boruto", samehadakuGroup.primary.name)
        assertEquals(1, samehadakuGroup.sources.size)
    }
}
