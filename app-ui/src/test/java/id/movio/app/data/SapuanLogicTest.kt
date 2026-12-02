package id.movio.app.data

import id.movio.domain.SourceTitle
import id.movio.domain.TitleKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SapuanLogicTest {

    @Test
    fun extractsCleanInitialsAndScoreFormatting() {
        assertEquals("YS", SapuanLogic.castInitials("Yuki Saito"))
        assertEquals("FR", SapuanLogic.castInitials("Frieren"))
        assertEquals("?", SapuanLogic.castInitials("   "))
        assertEquals("★ 8,4", SapuanLogic.formatScore(8.42))
        assertNull(SapuanLogic.formatScore(null))
        assertNull(SapuanLogic.formatScore(0.0))
    }

    @Test
    fun genreTilesCollectThreePosterSlotsCleanlyAndAllowFallbackNulls() {
        val items = listOf(
            SourceTitle("p1", "Otakudesu", "id", "Satu", "u1", "Anime", "https://img/1.jpg", 2024, "HD", listOf("Action")),
            SourceTitle("p1", "Otakudesu", "id", "Dua", "u2", "Anime", "https://img/2.jpg", 2024, "HD", listOf("Aksi")),
            SourceTitle("p2", "Anichin", "id", "Tiga", "u3", "Anime", null, 2025, "HD", listOf("Aksi", "Fantasy")),
        )
        val tiles = SapuanLogic.buildGenreTiles(items)
        val aksi = tiles.first { it.genre == "Aksi" }
        assertEquals(3, aksi.titleCount)
        assertEquals(listOf("https://img/1.jpg", "https://img/2.jpg", null), aksi.posterUrls)
        assertEquals(3, aksi.posterFallbackTitles.size)
        assertEquals("Satu" to 2024, aksi.posterFallbackTitles[0])

        val filtered = SapuanLogic.buildGenreTiles(items, kindFilter = TitleKind.MOVIE)
        assertEquals(0, filtered.size)
    }

    @Test
    fun buildsDeduplicatedSuggestionsRespectingLimit() {
        val items = (1..10).map {
            SourceTitle("p1", "Otakudesu", "id", "Naruto Episode $it Sub Indo", "u$it", "Anime", null, null, null)
        }
        val suggestions = SapuanLogic.buildSuggestions(
            query = "naru",
            history = listOf("Naruto Shippuden", "naruto"),
            catalogItems = items,
            limit = 6,
        )
        assertEquals(listOf("Naruto Shippuden", "naruto"), suggestions)
    }
}
