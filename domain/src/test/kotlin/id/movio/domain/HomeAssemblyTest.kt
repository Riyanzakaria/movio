package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAssemblyTest {

    private fun makeItem(
        name: String,
        providerId: String = "p1",
        providerName: String = "Anichin",
        typeRaw: String? = "Anime",
        year: Int? = 2025,
        genres: List<String> = emptyList(),
        posterUrl: String? = "https://img.test/$name.jpg",
    ) = SourceTitle(
        providerId = providerId,
        providerName = providerName,
        providerLang = "id",
        name = name,
        url = "https://ex.test/$providerId/$name",
        typeRaw = typeRaw,
        posterUrl = posterUrl,
        year = year,
        quality = "HD",
        genres = genres,
    )

    @Test
    fun normalizerStripsEpisodeAndSubMarkersToBadges() {
        val parsed = HomeTitleNormalizer.parse("One Piece Episode 1122 Subtitle Indonesia", providerLang = "id")
        assertEquals("One Piece", parsed.cleanTitle)
        assertEquals("Ep. 1122", parsed.episodeBadge)
        assertTrue(parsed.isSub)
        assertFalse(parsed.isDub)

        val dubParsed = HomeTitleNormalizer.parse("Naruto Dubbing Indonesia Ep 44")
        assertEquals("Naruto", dubParsed.cleanTitle)
        assertEquals("Ep. 44", dubParsed.episodeBadge)
        assertTrue(dubParsed.isDub)

        val batchParsed = HomeTitleNormalizer.parse("Kuroneko to Majo Episode 1-24 [BATCH]")
        assertEquals("Kuroneko to Majo", batchParsed.cleanTitle)
    }

    @Test
    fun normalizerStripsLeadingHashFromProviderTitles() {
        // Judul mentah yang bocor ke mini-player di HP pemilik: awalan pagar
        // adalah sisa penanda daftar sumber, bukan bagian judul.
        val parsed = HomeTitleNormalizer.parse("#Zombie Sagashitemasu")
        assertEquals("Zombie Sagashitemasu", parsed.cleanTitle)

        val withSub = HomeTitleNormalizer.parse("#Zombie Sagashitemasu Subtitle Indonesia", providerLang = "id")
        assertEquals("Zombie Sagashitemasu", withSub.cleanTitle)
        assertTrue(withSub.isSub)

        val bracketed = HomeTitleNormalizer.parse("#Zombie Sagashitemasu [SUB INDO]")
        assertEquals("Zombie Sagashitemasu", bracketed.cleanTitle)
        assertTrue(bracketed.isSub)

        val withEpisode = HomeTitleNormalizer.parse("#Zombie Sagashitemasu Episode 3 Sub Indo", providerLang = "id")
        assertEquals("Zombie Sagashitemasu", withEpisode.cleanTitle)
        assertEquals("Ep. 3", withEpisode.episodeBadge)

        // Pagar di tengah judul yang sah tidak disentuh.
        assertEquals(
            "Zombie Sagashitemasu",
            HomeTitleNormalizer.parse("  ##  Zombie Sagashitemasu  ").cleanTitle,
        )
    }

    @Test
    fun top10OnlyAppearsWhenExactTenTitlesQualify() {
        val nineItems = (1..9).map {
            makeItem("Judul $it", providerId = "p1", providerName = "Otakudesu", genres = listOf("Action"))
        }
        val res9 = HomeAssembler.assemble(
            rails = listOf(HomeRailData("p1", "Otakudesu", "Populer", nineItems)),
            filter = CatalogFilterState(),
        )
        assertFalse(res9.sections.any { it.isTop10 })

        val tenItems = (1..10).map {
            makeItem("Judul $it", providerId = "p1", providerName = "Otakudesu", genres = listOf("Action"))
        }
        val res10 = HomeAssembler.assemble(
            rails = listOf(HomeRailData("p1", "Otakudesu", "Populer", tenItems)),
            filter = CatalogFilterState(),
        )
        val top10 = res10.sections.firstOrNull { it.isTop10 }
        assertEquals(10, top10?.items?.size)
    }

    @Test
    fun baruDitambahkanRequiresPreviousSnapshotAndThreeNewTitles() {
        val oldItems = (1..20).map { makeItem("Lama $it", providerId = "p1", providerName = "Otakudesu", year = 2024) }
        val newItems = (1..4).map { makeItem("Baru $it", providerId = "p1", providerName = "Otakudesu", year = null) }
        val allItems = oldItems + newItems
        val newKeys = HomeAssembler.extractSnapshotKeys(listOf(HomeRailData("p1", "Otakudesu", "Update", newItems)))

        val withoutSnap = HomeAssembler.assemble(
            rails = listOf(HomeRailData("p1", "Otakudesu", "Update", allItems)),
            filter = CatalogFilterState(),
            hasPreviousSnapshot = false,
            firstSeenKeys = newKeys,
        )
        assertFalse(withoutSnap.sections.any { it.title == "Baru Ditambahkan" })

        val twoNew = newKeys.take(2).toSet()
        val withTwoNew = HomeAssembler.assemble(
            rails = listOf(HomeRailData("p1", "Otakudesu", "Update", allItems)),
            filter = CatalogFilterState(),
            hasPreviousSnapshot = true,
            firstSeenKeys = twoNew,
        )
        assertFalse(withTwoNew.sections.any { it.title == "Baru Ditambahkan" })

        val threeNew = newKeys.take(3).toSet()
        val withThreeNew = HomeAssembler.assemble(
            rails = listOf(HomeRailData("p1", "Otakudesu", "Update", allItems)),
            filter = CatalogFilterState(),
            hasPreviousSnapshot = true,
            firstSeenKeys = threeNew,
        )
        val rail = withThreeNew.sections.firstOrNull { it.title == "Baru Ditambahkan" }
        assertEquals(3, rail?.items?.size)
    }

    @Test
    fun enforcesD5QuotasAndStripsProviderNamesFromTitles() {
        val items1 = (1..12).map {
            makeItem(
                name = "Judul Hebat Panjang Sekali Untuk Uji Pemotongan Nomor $it Episode $it Sub Indo",
                providerId = "p1",
                providerName = "Anichin",
                genres = listOf("Action", "Fantasy", "Adventure", "Comedy"),
            )
        }
        val items2 = (1..12).map {
            makeItem(
                name = "Judul Hebat Panjang Sekali Untuk Uji Pemotongan Nomor $it",
                providerId = "p2",
                providerName = "Kuramanime",
                genres = listOf("Action", "Fantasy"),
            )
        }
        val rails = listOf(
            HomeRailData("p1", "Anichin", "Anichin - Popular Today", items1),
            HomeRailData("p2", "Kuramanime", "Kuramanime Popular", items2),
            HomeRailData("p2", "Kuramanime", "Kuramanime Latest Update", items2),
        )
        val result = HomeAssembler.assemble(rails, CatalogFilterState())

        // Nama provider terlarang tidak boleh muncul di judul seksi manapun.
        for (sec in result.sections) {
            assertFalse("Seksi '${sec.title}' membocorkan nama provider", sec.title.contains("Anichin", ignoreCase = true))
            assertFalse("Seksi '${sec.title}' membocorkan nama provider", sec.title.contains("Kuramanime", ignoreCase = true))
        }

        // Verifikasi kuota d.5 per titleKey.
        val totalPerKey = mutableMapOf<String, Int>()
        val byFamily = mutableMapOf<Pair<String, HomeFamily>, Int>()
        for (sec in result.sections) {
            if (sec.family == HomeFamily.PERSONAL) continue
            for (card in sec.items) {
                totalPerKey[card.titleKey] = (totalPerKey[card.titleKey] ?: 0) + 1
                val fk = card.titleKey to sec.family
                byFamily[fk] = (byFamily[fk] ?: 0) + 1
            }
        }
        assertTrue(totalPerKey.values.all { it <= 5 })
        assertTrue(byFamily.filterKeys { it.second == HomeFamily.COMBINED }.values.all { it <= 2 })
        assertTrue(byFamily.filterKeys { it.second == HomeFamily.GENRE }.values.all { it <= 2 })
        assertTrue(byFamily.filterKeys { it.second == HomeFamily.KIND }.values.all { it <= 1 })
        assertTrue(byFamily.filterKeys { it.second == HomeFamily.PROVIDER }.values.all { it <= 1 })
    }

    @Test
    fun normalizerStripsTrailingYearSeasonAndCompoundEpisodeMarkers() {
        val multiEp = HomeTitleNormalizer.parse("Legend Hero Episode 13 & 14 Indonesia", providerLang = "id")
        assertEquals("Legend Hero", multiEp.cleanTitle)
        assertEquals("Ep. 13", multiEp.episodeBadge)
        assertTrue(multiEp.isSub)

        assertEquals("Minions & Monsters", HomeTitleNormalizer.parse("Minions & Monsters (2026)").cleanTitle)
        assertEquals("Shinbi's House", HomeTitleNormalizer.parse("Shinbi'sHouse Season 5").cleanTitle)
        assertEquals("Black Clover", HomeTitleNormalizer.parse("Black Clover Season 2").cleanTitle)
        assertEquals(
            "Solo Leveling Season 2: Arise from the Shadow",
            HomeTitleNormalizer.parse("Solo Leveling Season 2: Arise from the Shadow").cleanTitle,
        )
    }

    @Test
    fun heroDefaultsToMaxThreeSlidesAndOmitsSourceCountAndHdInMeta() {
        val items = (1..8).map { idx ->
            makeItem(
                name = "Judul Hero $idx",
                providerId = "p${(idx % 4) + 1}",
                providerName = "Anichin",
                genres = listOf("Action", "Fantasy", "Comedy"),
            )
        }
        val dupItems = items.map { it.copy(providerId = "p9", providerName = "Otakudesu") }
        val result = HomeAssembler.assemble(
            rails = listOf(
                HomeRailData("p1", "Anichin", "Populer", items),
                HomeRailData("p9", "Otakudesu", "Populer", dupItems),
            ),
            filter = CatalogFilterState(),
        )
        assertEquals(3, result.heroSlides.size)
        for (slide in result.heroSlides) {
            assertFalse(slide.metaLine.contains("sumber", ignoreCase = true))
            assertFalse(slide.metaLine.contains("HD"))
        }
    }

    @Test
    fun hiddenHomeProviderIdsExcludesHiddenSourceFromBeranda() {
        val itemsA = (1..5).map { makeItem("Dari A $it", providerId = "prov_a", providerName = "Otakudesu") }
        val itemsB = (1..5).map { makeItem("Dari B $it", providerId = "prov_b", providerName = "Samehadaku") }
        val result = HomeAssembler.assemble(
            rails = listOf(
                HomeRailData("prov_a", "Otakudesu", "Rilis Terbaru", itemsA),
                HomeRailData("prov_b", "Samehadaku", "Rilis Terbaru", itemsB),
            ),
            filter = CatalogFilterState(hiddenHomeProviderIds = setOf("prov_a")),
        )
        val allTitles = result.sections.flatMap { it.items }.map { it.cleanTitle }
        assertTrue(allTitles.any { it.startsWith("Dari B") })
        assertFalse(allTitles.any { it.startsWith("Dari A") })
    }

    @Test
    fun heroReceivesTmdbBackdropViaCleanTitleKeyAndSeriesKeyFallback() {
        val clean = HomeTitleNormalizer.parse("Sasaki to Pii-chan Season 2", "id").cleanTitle
        assertEquals("Sasaki to Pii-chan", clean)
        val seriesKey = TitleGrouper.seriesKeyFor(clean, TitleKind.ANIME)
        val item = makeItem(
            name = "Sasaki to Pii-chan Season 2",
            providerId = "p1",
            providerName = "Otakudesu",
            typeRaw = "Anime",
            year = 2026,
        )
        val result = HomeAssembler.assemble(
            rails = listOf(HomeRailData("p1", "Otakudesu", "Populer", listOf(item))),
            filter = CatalogFilterState(),
            tmdbBackdropsByTitleKey = mapOf(seriesKey to "https://image.tmdb.org/t/p/original/sasaki.jpg"),
            tmdbPostersByTitleKey = mapOf(seriesKey to "https://image.tmdb.org/t/p/w500/sasaki.jpg"),
            tmdbGenresByTitleKey = mapOf(seriesKey to listOf("Fantasi", "Komedi")),
        )
        assertEquals(1, result.heroSlides.size)
        val slide = result.heroSlides.first()
        assertTrue(slide.isTmdbBackdrop)
        assertEquals("https://image.tmdb.org/t/p/original/sasaki.jpg", slide.card.backdropUrl)
        assertEquals("https://image.tmdb.org/t/p/w500/sasaki.jpg", slide.card.tmdbPosterUrl)
        assertTrue(slide.card.mergedGenres.contains("Fantasi"))
    }

    @Test
    fun episodeDialectsFoldAcrossRailsAndKeepControlsAndSeriesCard() {
        val main = listOf(
            makeItem("Gundam Build Divers Re:RISE Episode 26"),
            makeItem("Gundam Build Divers Re:RISE Episode 27"),
            makeItem("Sailor Moon BD - 15"),
            makeItem("Sailor Moon BD - 18"),
            makeItem("House Of Guinness S1 E7"),
            makeItem("House Of Guinness S1 E6"),
            makeItem("House Of Guinness S1 E5"),
            makeItem("Apollo 13"),
            makeItem("Studio 666"),
        )
        val seriesCard = makeItem("Series Card")
        val episodePosts = listOf(
            makeItem("Series Card Episode 11"),
            makeItem("Series Card Episode 9"),
        )
        val rails = EpisodePageCollapser.collapseRails(
            listOf(
                HomeRailData("p1", "Anichin", "Popular", main + seriesCard),
                HomeRailData("p1", "Anichin", "Update Episode", episodePosts),
            ),
        )
        val result = HomeAssembler.assemble(rails, CatalogFilterState())
        val cards = result.sections.flatMap { it.items }.distinctBy { it.titleKey }

        assertEquals(1, cards.count { it.cleanTitle == "Gundam Build Divers Re:RISE" })
        assertEquals(1, cards.count { it.cleanTitle == "Sailor Moon" && it.badge.leftLabel == "Ep. 18" })
        assertEquals(1, cards.count { it.cleanTitle == "House Of Guinness" && it.badge.leftLabel == "Ep. 7" })
        assertEquals(1, cards.count { it.cleanTitle == "Series Card" && it.badge.leftLabel == "Ep. 11" })
        assertEquals("https://ex.test/p1/Series Card", cards.single { it.cleanTitle == "Series Card" }.primary.url)
        assertEquals(1, cards.count { it.cleanTitle == "Apollo 13" })
        assertEquals(1, cards.count { it.cleanTitle == "Studio 666" })

        for (section in result.sections) {
            assertEquals(
                "Duplicate series in ${section.title}",
                section.items.size,
                section.items.distinctBy { it.seriesKey }.size,
            )
        }
        for (card in cards) {
            val markers = EpisodeMarkerParser.parse(card.cleanTitle)
            assertEquals(card.cleanTitle, markers.cleanedTitle)
            assertEquals(null, markers.episodeNumber)
            assertEquals(null, markers.weakTrailingNumber)
        }
    }

    @Test
    fun top10RanksFoldedEpisodeFloodAsOneSeriesWithHighestBadge() {
        val flood = listOf(
            makeItem("Flooded Series Episode 8"),
            makeItem("Flooded Series Episode 9"),
            makeItem("Flooded Series S1 E10"),
            makeItem("Flooded Series S1 E11"),
            makeItem("Flooded Series BD - 12"),
            makeItem("Flooded Series - 13"),
            makeItem("Flooded Series - 14"),
        )
        val unique = (1..10).map { makeItem("Unique Series $it") }
        val foldedRails = EpisodePageCollapser.collapseRails(
            listOf(HomeRailData("p1", "Anichin", "Popular Today", flood + unique)),
        )
        val result = HomeAssembler.assemble(foldedRails, CatalogFilterState())
        val top10 = result.sections.singleOrNull { it.isTop10 }

        assertEquals(10, top10?.items?.size)
        assertEquals(1, top10?.items?.count { it.cleanTitle == "Flooded Series" })
        assertEquals(
            "Ep. 14",
            top10?.items?.single { it.cleanTitle == "Flooded Series" }?.badge?.leftLabel,
        )
        assertEquals(
            foldedRails.flatMap { it.items }.size,
            foldedRails.flatMap { it.items }.distinctBy { it.name }.size,
        )
    }

    @Test
    fun episodeBadgesMergeAcrossKnownAndMissingYearVariants() {
        val rails = EpisodePageCollapser.collapseRails(
            listOf(
                HomeRailData(
                    "p1",
                    "Anichin",
                    "Popular",
                    listOf(
                        makeItem("Sailor Moon BD - 15", providerId = "p1", year = 2025),
                        makeItem("Other Series 1", providerId = "p1"),
                    ),
                ),
                HomeRailData(
                    "p2",
                    "Otakudesu",
                    "Popular",
                    listOf(
                        makeItem("Sailor Moon S1 E18", providerId = "p2", year = null),
                        makeItem("Other Series 2", providerId = "p2"),
                    ),
                ),
            ),
        )
        val result = HomeAssembler.assemble(rails, CatalogFilterState())
        val sailorMoonCards = result.sections.flatMap { it.items }
            .filter { it.cleanTitle == "Sailor Moon" }
            .distinctBy { it.titleKey }

        assertEquals(1, sailorMoonCards.size)
        assertEquals("Ep. 18", sailorMoonCards.single().badge.leftLabel)
        assertEquals(2, sailorMoonCards.single().sourceCount)
    }

    @Test
    fun distinctKnownYearsRemainSeparateSeriesVariants() {
        val result = HomeAssembler.assemble(
            listOf(
                HomeRailData(
                    "p1",
                    "Anichin",
                    "Popular",
                    listOf(
                        makeItem("Example Series", providerId = "p1", year = 2025),
                        makeItem("Another Series", providerId = "p1"),
                    ),
                ),
                HomeRailData(
                    "p2",
                    "Otakudesu",
                    "Popular",
                    listOf(makeItem("Example Series", providerId = "p2", year = 2026)),
                ),
            ),
            CatalogFilterState(),
        )
        val variants = result.sections.flatMap { it.items }
            .filter { it.cleanTitle == "Example Series" }
            .distinctBy { it.titleKey }

        assertEquals(2, variants.size)
        assertEquals(setOf(2025, 2026), variants.mapNotNull { it.primary.year }.toSet())
    }
}
