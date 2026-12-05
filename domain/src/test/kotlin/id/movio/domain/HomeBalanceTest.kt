package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeBalanceTest {

    private fun makeItem(
        name: String,
        providerId: String = "p1",
        providerName: String = "Otakudesu",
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

    private fun makeCard(
        name: String,
        typeRaw: String = "Anime",
        providerName: String = "Otakudesu",
        isDonghua: Boolean = false,
        genres: List<String> = emptyList(),
    ): HomeCardItem {
        val primary = makeItem(
            name = name,
            providerName = providerName,
            typeRaw = typeRaw,
            genres = genres,
        )
        return HomeCardItem(
            titleKey = TitleGrouper.keyFor(name, primary.kind, primary.year),
            seriesKey = TitleGrouper.seriesKeyFor(name, primary.kind),
            cleanTitle = name,
            primary = primary,
            sourceCount = 1,
            mergedGenres = genres,
            badge = HomeBadge(),
            isDonghua = isDonghua,
        )
    }

    private fun makeSection(
        id: String,
        title: String = id,
        family: HomeFamily = HomeFamily.PROVIDER,
        items: List<HomeCardItem>,
    ) = HomeSectionSpec(
        id = id,
        title = title,
        family = family,
        ratio = HomeCardRatio.PORTRAIT_2X3,
        items = items,
    )

    private fun maxAnimeFamilyRun(sections: List<HomeSectionSpec>): Int {
        var maxRun = 0
        var run = 0
        for (section in sections) {
            if (HomeBalance.isAnimeFamilyDominant(section)) {
                run++
                if (run > maxRun) maxRun = run
            } else {
                run = 0
            }
        }
        return maxRun
    }

    @Test
    fun deretanAnimeTerputusOlehPemecah() {
        val animeItems = (1..10).map {
            makeItem("Anime Juara $it", providerId = "p1", providerName = "Otakudesu", typeRaw = "Anime")
        }
        val donghuaItems = (1..10).map {
            makeItem("Donghua Hebat $it", providerId = "p2", providerName = "Anichin", typeRaw = "Anime")
        }
        val filmItems = (1..8).map {
            makeItem("Film Unggulan $it", providerId = "p3", providerName = "Kawanfilm", typeRaw = "Movie", year = 2020)
        }
        val rails = listOf(
            HomeRailData("p1", "Otakudesu", "Populer", animeItems),
            HomeRailData("p2", "Anichin", "Populer", donghuaItems),
            HomeRailData("p3", "Kawanfilm", "Film Pilihan", filmItems),
        )

        val result = HomeAssembler.assemble(rails, CatalogFilterState())

        assertTrue(result.sections.any { HomeBalance.dominantKind(it) == HomeChipSelection.FILM })
        assertTrue(
            "Deretan keluarga anime melebihi ${HomeBalance.MAX_ANIME_FAMILY_RUN}: ${result.sections.map { it.id }}",
            maxAnimeFamilyRun(result.sections) <= HomeBalance.MAX_ANIME_FAMILY_RUN,
        )
    }

    @Test
    fun filmDanSerialTerjaminDiDelapanPertama() {
        val animeItems = (1..30).map {
            makeItem(
                name = "Anime Kaya $it Episode 1 Sub Indo",
                providerId = "p1",
                providerName = "Otakudesu",
                typeRaw = "Anime",
                year = 2025,
                genres = listOf("Action", "Fantasy", "Adventure"),
            )
        }
        val donghuaItems = (1..30).map {
            makeItem(
                name = "Donghua Kaya $it Episode 1 Sub Indo",
                providerId = "p2",
                providerName = "Anichin",
                typeRaw = "Anime",
                year = 2025,
                genres = listOf("Action", "Fantasy", "Comedy"),
            )
        }
        val filmItems = (1..8).map {
            makeItem(
                name = "Film Kaya $it",
                providerId = "p3",
                providerName = "Kawanfilm",
                typeRaw = "Movie",
                year = 2020,
            )
        }
        val serialItems = (1..8).map {
            makeItem(
                name = "Serial Kaya $it",
                providerId = "p4",
                providerName = "SerialBox",
                typeRaw = "TvSeries",
                year = 2020,
            )
        }
        val rails = listOf(
            HomeRailData("p1", "Otakudesu", "Populer Ongoing Update", animeItems),
            HomeRailData("p2", "Anichin", "Populer Ongoing Update", donghuaItems),
            HomeRailData("p3", "Kawanfilm", "Film Pilihan", filmItems),
            HomeRailData("p4", "SerialBox", "Serial Pilihan", serialItems),
        )
        val firstSeenKeys = HomeAssembler.extractSnapshotKeys(
            listOf(HomeRailData("p2", "Anichin", "Populer Ongoing Update", donghuaItems.take(15))),
        )

        val result = HomeAssembler.assemble(
            rails = rails,
            filter = CatalogFilterState(),
            hasPreviousSnapshot = true,
            firstSeenKeys = firstSeenKeys,
        )

        val topWindow = result.sections.take(HomeBalance.WINDOW)
        assertTrue(topWindow.any { HomeBalance.dominantKind(it) == HomeChipSelection.FILM })
        assertTrue(topWindow.any { HomeBalance.dominantKind(it) == HomeChipSelection.SERIES })
    }

    @Test
    fun pasokanTanpaFilmTidakMengarangSection() {
        val animeItems = (1..18).map {
            makeItem(
                name = "Anime Murni $it",
                providerId = "p1",
                providerName = "Otakudesu",
                typeRaw = "Anime",
                genres = listOf("Action", "Fantasy"),
            )
        }
        val rails = listOf(
            HomeRailData("p1", "Otakudesu", "Populer", animeItems),
        )

        val balanced = HomeAssembler.assemble(rails, CatalogFilterState())
        // Karena seluruh pasokan bertipe Anime non-donghua, filter chip ANIME menghasilkan
        // himpunan kartu identik tanpa memanggil HomeBalance.apply.
        val unbalanced = HomeAssembler.assemble(
            rails = rails,
            filter = CatalogFilterState(),
            chipSelection = HomeChipSelection.ANIME,
        )

        assertFalse(balanced.sections.any { HomeBalance.dominantKind(it) == HomeChipSelection.FILM })
        assertEquals(unbalanced.sections.size, balanced.sections.size)
        assertEquals(
            unbalanced.sections.map { it.id }.toSet(),
            balanced.sections.map { it.id }.toSet(),
        )
    }

    @Test
    fun umpanTerfilterTidakDisentuh() {
        val animeItems = (1..12).map {
            makeItem(
                name = "Anime Campur $it",
                providerId = "p1",
                providerName = "Otakudesu",
                typeRaw = "Anime",
                year = 2025,
                genres = listOf("Action"),
            )
        }
        val donghuaItems = (1..12).map {
            makeItem(
                name = "Donghua Campur $it",
                providerId = "p2",
                providerName = "Anichin",
                typeRaw = "Anime",
                year = 2025,
                genres = listOf("Action"),
            )
        }
        val filmItems = (1..8).map {
            makeItem(
                name = "Film Campur $it",
                providerId = "p3",
                providerName = "Kawanfilm",
                typeRaw = "Movie",
                year = 2020,
                genres = listOf("Action"),
            )
        }
        val rails = listOf(
            HomeRailData("p1", "Otakudesu", "Populer", animeItems),
            HomeRailData("p2", "Anichin", "Populer", donghuaItems),
            HomeRailData("p3", "Kawanfilm", "Film Pilihan", filmItems),
        )

        val defaultBalanced = HomeAssembler.assemble(rails, CatalogFilterState())
        val genreFiltered = HomeAssembler.assemble(
            rails = rails,
            filter = CatalogFilterState(),
            activeGenre = "Action",
        )
        val filmChipFiltered = HomeAssembler.assemble(
            rails = rails,
            filter = CatalogFilterState(),
            chipSelection = HomeChipSelection.FILM,
        )

        // Dengan genre "Action" yang dimiliki semua judul, himpunan section identik dengan
        // umpan bawaan tetapi penyeimbang tidak dijalankan sehingga urutannya berbeda.
        assertFalse(
            defaultBalanced.sections.map { it.id } == genreFiltered.sections.map { it.id },
        )
        assertTrue(maxAnimeFamilyRun(genreFiltered.sections) > HomeBalance.MAX_ANIME_FAMILY_RUN)
        assertEquals(
            defaultBalanced.sections.map { it.id },
            HomeBalance.apply(genreFiltered.sections).map { it.id },
        )

        // Filter chip FILM tetap mengikuti urutan kandidat tanpa penyeimbang.
        val expectedFilmOrder = listOf(
            "combined_trending",
            "combined_latest_releases",
            "kind_film",
            "genre_aksi",
            "provider_0",
        )
        assertEquals(expectedFilmOrder, filmChipFiltered.sections.map { it.id })
    }

    @Test
    fun isiSectionTidakBerubahHanyaUrutan() {
        val input = buildRichHandcraftedSections()
        val beforeKeysById = input.associate { it.id to it.items.map { card -> card.titleKey } }
        val beforeTitlesById = input.associate { it.id to it.title }
        val beforeFamiliesById = input.associate { it.id to it.family }

        val after = HomeBalance.apply(input)

        assertEquals(input.size, after.size)
        assertFalse(input.map { it.id } == after.map { it.id })
        assertEquals(beforeKeysById, after.associate { it.id to it.items.map { card -> card.titleKey } })
        assertEquals(beforeTitlesById, after.associate { it.id to it.title })
        assertEquals(beforeFamiliesById, after.associate { it.id to it.family })
    }

    @Test
    fun personalTidakBergerak() {
        val animeCards = (1..4).map { makeCard("Anime P $it", typeRaw = "Anime") }
        val filmCards = (1..4).map { makeCard("Film P $it", typeRaw = "Movie") }
        val serialCards = (1..4).map { makeCard("Serial P $it", typeRaw = "TvSeries") }
        val dramaCards = (1..4).map { makeCard("Drama P $it", typeRaw = "AsianDrama") }

        val input = listOf(
            makeSection("a0", family = HomeFamily.COMBINED, items = animeCards),
            makeSection("a1", family = HomeFamily.COMBINED, items = animeCards),
            makeSection("a2", family = HomeFamily.COMBINED, items = animeCards),
            makeSection("a3", family = HomeFamily.KIND, items = animeCards),
            makeSection("a4", family = HomeFamily.GENRE, items = animeCards),
            makeSection("personal_mid", title = "Lanjutkan", family = HomeFamily.PERSONAL, items = listOf(animeCards.first())),
            makeSection("a5", family = HomeFamily.GENRE, items = animeCards),
            makeSection("a6", family = HomeFamily.GENRE, items = animeCards),
            makeSection("a7", family = HomeFamily.PROVIDER, items = animeCards),
            makeSection("film_sec", family = HomeFamily.KIND, items = filmCards),
            makeSection("serial_sec", family = HomeFamily.KIND, items = serialCards),
            makeSection("drama_sec", family = HomeFamily.KIND, items = dramaCards),
        )

        val after = HomeBalance.apply(input)

        val idxBefore = input.indexOfFirst { it.family == HomeFamily.PERSONAL }
        val idxAfter = after.indexOfFirst { it.family == HomeFamily.PERSONAL }
        assertEquals(5, idxBefore)
        assertEquals(idxBefore, idxAfter)
        assertEquals("personal_mid", after[idxAfter].id)
        assertFalse(input.map { it.id } == after.map { it.id })
    }

    @Test
    fun deterministik() {
        val input = buildRichHandcraftedSections()

        val first = HomeBalance.apply(input)
        val second = HomeBalance.apply(input)
        val appliedTwice = HomeBalance.apply(first)

        assertEquals(first, second)
        assertEquals(first, appliedTwice)
    }

    @Test
    fun ambangMayoritasKetatDanDaftarKecil() {
        val empty = makeSection("empty", items = emptyList())
        assertNull(HomeBalance.dominantKind(empty))
        assertFalse(HomeBalance.isAnimeFamilyDominant(empty))

        val tie5050 = makeSection(
            id = "tie",
            items = listOf(
                makeCard("A1", typeRaw = "Anime"),
                makeCard("A2", typeRaw = "Anime"),
                makeCard("F1", typeRaw = "Movie"),
                makeCard("F2", typeRaw = "Movie"),
            ),
        )
        assertNull(HomeBalance.dominantKind(tie5050))
        assertFalse(HomeBalance.isAnimeFamilyDominant(tie5050))

        // 2 Anime + 2 Donghua dari 6 kartu = 67% keluarga anime, meski tiap jenis <= 50%.
        val combinedAnimeDonghua = makeSection(
            id = "combo_anime",
            items = listOf(
                makeCard("A1", typeRaw = "Anime"),
                makeCard("A2", typeRaw = "Anime"),
                makeCard("D1", typeRaw = "Anime", providerName = "Anichin", isDonghua = true),
                makeCard("D2", typeRaw = "Anime", providerName = "Anichin", isDonghua = true),
                makeCard("F1", typeRaw = "Movie"),
                makeCard("S1", typeRaw = "TvSeries"),
            ),
        )
        assertNull(HomeBalance.dominantKind(combinedAnimeDonghua))
        assertTrue(HomeBalance.isAnimeFamilyDominant(combinedAnimeDonghua))

        val tiny = listOf(empty, tie5050)
        assertEquals(tiny, HomeBalance.apply(tiny))
    }

    private fun buildRichHandcraftedSections(): List<HomeSectionSpec> {
        val animeCards = (1..6).map { makeCard("Anime Hand $it", typeRaw = "Anime") }
        val donghuaCards = (1..6).map {
            makeCard("Donghua Hand $it", typeRaw = "Anime", providerName = "Anichin", isDonghua = true)
        }
        val filmCards = (1..6).map { makeCard("Film Hand $it", typeRaw = "Movie") }
        val serialCards = (1..6).map { makeCard("Serial Hand $it", typeRaw = "TvSeries") }
        val dramaCards = (1..6).map { makeCard("Drama Hand $it", typeRaw = "AsianDrama") }
        val cartoonCards = (1..6).map { makeCard("Kartun Hand $it", typeRaw = "Cartoon") }

        return listOf(
            makeSection("s0_trending", family = HomeFamily.COMBINED, items = animeCards),
            makeSection("s1_top10", family = HomeFamily.COMBINED, items = animeCards),
            makeSection("s2_latest", family = HomeFamily.COMBINED, items = donghuaCards),
            makeSection("s3_episodes", family = HomeFamily.COMBINED, items = animeCards),
            makeSection("s4_ongoing", family = HomeFamily.COMBINED, items = donghuaCards),
            makeSection("s5_kind_anime", family = HomeFamily.KIND, items = animeCards),
            makeSection("s6_kind_donghua", family = HomeFamily.KIND, items = donghuaCards),
            makeSection("s7_genre_action", family = HomeFamily.GENRE, items = animeCards),
            makeSection("s8_kind_film", family = HomeFamily.KIND, items = filmCards),
            makeSection("s9_kind_serial", family = HomeFamily.KIND, items = serialCards),
            makeSection("s10_kind_drama", family = HomeFamily.KIND, items = dramaCards),
            makeSection("s11_kind_kartun", family = HomeFamily.KIND, items = cartoonCards),
        )
    }
}
