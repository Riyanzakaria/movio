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
}
