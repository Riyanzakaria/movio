package id.movio.app.ui

import id.movio.domain.GenreNormalizer
import org.junit.Assert.assertEquals
import org.junit.Test

class DetailDisplayMergeTest {

    @Test
    fun tmdbOverviewWinsOverProviderPlotJunk() {
        val tmdbOverview = "A forensic blood spatter expert leads a secret double life as a vigilante serial killer."
        val resolved = DetailDisplayMerge.resolvePlot(
            providerPlot = "dexter",
            tmdbOverview = tmdbOverview,
        )
        assertEquals(tmdbOverview, resolved)
    }

    @Test
    fun tmdbGenresComeFirstAndCapAtFour() {
        val providerGenres = listOf("Aksi", "Petualangan", "Fantasi", "Romansa", "Komedi", "Horor")
        val tmdbGenres = listOf("Kejahatan", "Drama", "Misteri")
        val merged = DetailDisplayMerge.mergeGenres(
            providerGenres = providerGenres,
            tmdbGenres = tmdbGenres,
        )
        assertEquals(listOf("Kejahatan", "Drama", "Misteri", "Aksi"), merged)
    }

    @Test
    fun nullTmdbKeepsProviderPlotAndGenres() {
        val providerPlot = "Sinopsis dari provider."
        val providerGenres = listOf("Aksi", "Petualangan", "Fantasi", "Romansa", "Komedi")

        assertEquals(
            providerPlot,
            DetailDisplayMerge.resolvePlot(providerPlot = providerPlot, tmdbOverview = null),
        )
        assertEquals(
            GenreNormalizer.normalizeList(providerGenres, maxCount = 4),
            DetailDisplayMerge.mergeGenres(providerGenres = providerGenres, tmdbGenres = null),
        )
    }

    @Test
    fun blankTmdbOverviewFallsBackToProviderPlot() {
        val providerPlot = "Sinopsis dari provider."
        val resolved = DetailDisplayMerge.resolvePlot(
            providerPlot = providerPlot,
            tmdbOverview = "  ",
        )
        assertEquals(providerPlot, resolved)
    }
}
