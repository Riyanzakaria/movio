package id.movio.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PortraitPosterChoiceTest {

    @Test
    fun tmdbPosterTakesPrecedenceOverProviderPoster() {
        assertEquals(
            "https://image.tmdb.org/t/p/w500/poster.jpg",
            choosePortraitPosterUrl(
                tmdbPosterUrl = "https://image.tmdb.org/t/p/w500/poster.jpg",
                providerPosterUrl = "https://provider.test/still.jpg",
                providerWidthPx = 1600,
                providerHeightPx = 900,
            ),
        )
    }

    @Test
    fun landscapeProviderStillUsesGeneratedPoster() {
        assertNull(
            choosePortraitPosterUrl(
                tmdbPosterUrl = null,
                providerPosterUrl = "https://provider.test/still.jpg",
                providerWidthPx = 1600,
                providerHeightPx = 900,
            ),
        )
    }

    @Test
    fun portraitProviderPosterIsUsedWithoutTmdbMatch() {
        assertEquals(
            "https://provider.test/poster.jpg",
            choosePortraitPosterUrl(
                tmdbPosterUrl = null,
                providerPosterUrl = "https://provider.test/poster.jpg",
                providerWidthPx = 600,
                providerHeightPx = 900,
            ),
        )
    }
}
