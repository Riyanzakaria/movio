package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTest {

    private fun title(
        name: String,
        providerId: String = "p1",
        providerLang: String = "id",
        typeRaw: String? = "Movie",
        year: Int? = 2024,
    ) = SourceTitle(
        providerId = providerId,
        providerName = providerId,
        providerLang = providerLang,
        name = name,
        url = "https://example.test/$providerId",
        typeRaw = typeRaw,
        posterUrl = null,
        year = year,
        quality = null,
    )

    @Test
    fun kindFromTypeMapsAllKnownTypes() {
        assertEquals(TitleKind.MOVIE, kindFromType("Movie"))
        assertEquals(TitleKind.SERIES, kindFromType("TvSeries"))
        assertEquals(TitleKind.ANIME, kindFromType("Anime"))
        assertEquals(TitleKind.ASIAN_DRAMA, kindFromType("AsianDrama"))
        assertEquals(TitleKind.LIVE, kindFromType("LiveStream"))
        assertEquals(TitleKind.CARTOON, kindFromType("Cartoon"))
        assertEquals(TitleKind.TORRENT, kindFromType("Torrent"))
        assertEquals(TitleKind.ADULT, kindFromType("NSFW"))
    }

    @Test
    fun kindFromTypeIsCaseInsensitiveAndFallsBackToOther() {
        assertEquals(TitleKind.MOVIE, kindFromType("mOvIe"))
        assertEquals(TitleKind.ADULT, kindFromType("nsfw"))
        assertEquals(TitleKind.OTHER, kindFromType(null))
        assertEquals(TitleKind.OTHER, kindFromType("Dokumenter"))
        assertEquals(TitleKind.OTHER, kindFromType(""))
    }

    @Test
    fun normalizeTitleLowercasesCollapsesSpacesAndDropsPunctuation() {
        assertEquals("kota tanpa pagi", TitleGrouper.normalizeTitle("  Kota   Tanpa: Pagi! "))
        assertEquals("spiderman 2", TitleGrouper.normalizeTitle("Spider-Man 2"))
        assertEquals("a b", TitleGrouper.normalizeTitle("A\t\n  B"))
    }

    @Test
    fun groupMergesSameTitleKindAndYearAcrossProviders() {
        val a = title("Film Sama", providerId = "p1")
        val b = title("film sama!", providerId = "p2")
        val groups = TitleGrouper.group(listOf(a, b))
        assertEquals(1, groups.size)
        assertEquals(listOf(a, b), groups[0].sources)
        assertEquals(a, groups[0].primary)
    }

    @Test
    fun groupMergesSameSeriesWithDifferentProviderSuffixes() {
        // Kasus nyata bangku: seri yang sama, ekor nama berbeda per
        // provider — tanpa pembersihan, keduanya tidak pernah satu
        // kelompok dan kartu "2 sumber" tidak pernah lahir.
        val a = title("Boruto: Naruto Next Generations Subtitle Indonesia", typeRaw = "Anime", year = null)
        val b = title("Boruto: Naruto Next Generations Sub Indo", providerId = "p2", typeRaw = "Anime", year = null)
        val c = title("Scooby-Doo! and the Curse of the 13th Ghost (2019) [ Indonesia]", providerId = "p3", typeRaw = "TvSeries", year = null)
        val d = title("Scooby-Doo! and the Curse of the 13th Ghost (2019)", providerId = "p1", typeRaw = "TvSeries", year = null)
        val groups = TitleGrouper.group(listOf(a, b, c, d))
        assertEquals(2, groups.size)
        assertEquals(2, groups[0].sources.size)
        assertEquals(2, groups[1].sources.size)
    }

    @Test
    fun groupSplitsOnDifferentYear() {
        val groups = TitleGrouper.group(
            listOf(title("Film", year = 2023), title("Film", providerId = "p2", year = 2024)),
        )
        assertEquals(2, groups.size)
    }

    @Test
    fun groupSplitsWhenOnlyOneYearIsNull() {
        val groups = TitleGrouper.group(
            listOf(title("Film", year = null), title("Film", providerId = "p2", year = 2024)),
        )
        assertEquals(2, groups.size)
    }

    @Test
    fun groupMergesWhenBothYearsAreNull() {
        val groups = TitleGrouper.group(
            listOf(title("Film", year = null), title("Film", providerId = "p2", year = null)),
        )
        assertEquals(1, groups.size)
        assertEquals(2, groups[0].sources.size)
    }

    @Test
    fun groupSplitsOnDifferentKindWithSameName() {
        val groups = TitleGrouper.group(
            listOf(
                title("Judul", typeRaw = "Movie"),
                title("Judul", providerId = "p2", typeRaw = "TvSeries"),
            ),
        )
        assertEquals(2, groups.size)
    }

    @Test
    fun groupMergesAdultTitlesWithEachOther() {
        val a = title("Dewasa", typeRaw = "NSFW")
        val b = title("Dewasa", providerId = "p2", typeRaw = "NSFW")
        val groups = TitleGrouper.group(listOf(a, b))
        assertEquals(1, groups.size)
        assertEquals(TitleKind.ADULT, groups[0].primary.kind)
        assertTrue(groups[0].primary.isAdult)
    }

    @Test
    fun groupOrderFollowsFirstAppearance() {
        val groups = TitleGrouper.group(
            listOf(
                title("Beta"),
                title("Alfa", providerId = "p2"),
                title("Beta", providerId = "p3"),
            ),
        )
        assertEquals(listOf("Beta", "Alfa"), groups.map { it.primary.name })
        assertEquals(2, groups[0].sources.size)
    }

    @Test
    fun filterHidesAdultByDefaultAndShowsWhenAllowed() {
        val adult = title("Dewasa", typeRaw = "NSFW")
        val normal = title("Biasa", providerId = "p2")
        assertFalse(CatalogFilter.passes(adult, CatalogFilterState()))
        assertTrue(CatalogFilter.passes(normal, CatalogFilterState()))
        assertTrue(CatalogFilter.passes(adult, CatalogFilterState(showAdult = true)))
        assertEquals(
            listOf(normal),
            CatalogFilter.visibleItems(listOf(adult, normal), CatalogFilterState()),
        )
    }

    @Test
    fun filterByKind() {
        val movie = title("Film")
        val series = title("Serial", providerId = "p2", typeRaw = "TvSeries")
        val filter = CatalogFilterState(kind = TitleKind.SERIES)
        assertFalse(CatalogFilter.passes(movie, filter))
        assertTrue(CatalogFilter.passes(series, filter))
        assertEquals(listOf(series), CatalogFilter.visibleItems(listOf(movie, series), filter))
    }

    @Test
    fun filterByLanguageIsCaseInsensitive() {
        val id = title("Film", providerLang = "ID")
        val en = title("Movie", providerId = "p2", providerLang = "en")
        val filter = CatalogFilterState(language = "id")
        assertTrue(CatalogFilter.passes(id, filter))
        assertFalse(CatalogFilter.passes(en, filter))
    }

    @Test
    fun visibleGroupsDropsFullyFilteredGroupsAndPromotesFirstPassingSource() {
        val hidden = title("Campuran", providerLang = "en")
        val shown = title("Campuran", providerId = "p2", providerLang = "id")
        val gone = title("Hilang", providerId = "p3", providerLang = "en")
        val groups = TitleGrouper.group(listOf(hidden, shown, gone))
        val visible = CatalogFilter.visibleGroups(groups, CatalogFilterState(language = "id"))
        assertEquals(1, visible.size)
        assertEquals(listOf(shown), visible[0].sources)
        assertEquals(shown, visible[0].primary)
    }

    @Test
    fun subtitleNullIsUnknownAndEmptyIsNone() {
        assertEquals(SubtitleState.Unknown, SubtitleStateResolver.fromLanguages(null))
        assertEquals(SubtitleState.None, SubtitleStateResolver.fromLanguages(emptyList()))
    }

    @Test
    fun subtitleAvailableDetectsIndonesianAndDeduplicates() {
        assertEquals(
            SubtitleState.Available(listOf("English", "Indonesian"), hasIndonesian = true),
            SubtitleStateResolver.fromLanguages(listOf("English", "Indonesian", "English")),
        )
        assertEquals(
            SubtitleState.Available(listOf("English"), hasIndonesian = false),
            SubtitleStateResolver.fromLanguages(listOf("English")),
        )
    }

    @Test
    fun isIndonesianAcceptsKnownVariantsOnly() {
        assertTrue(SubtitleStateResolver.isIndonesian("Indonesian"))
        assertTrue(SubtitleStateResolver.isIndonesian(" indonesia "))
        assertTrue(SubtitleStateResolver.isIndonesian("Bahasa Indonesia"))
        assertTrue(SubtitleStateResolver.isIndonesian("ID"))
        assertTrue(SubtitleStateResolver.isIndonesian("ind"))
        assertFalse(SubtitleStateResolver.isIndonesian("English"))
        assertFalse(SubtitleStateResolver.isIndonesian("in"))
        assertFalse(SubtitleStateResolver.isIndonesian(""))
    }
}
