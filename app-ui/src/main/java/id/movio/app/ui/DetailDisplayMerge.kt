package id.movio.app.ui

import id.movio.domain.GenreNormalizer

/** Display-field precedence for the Detail screen: TMDB enrichment wins
 *  where it has real content; provider data is the fallback. */
object DetailDisplayMerge {

    fun resolvePlot(providerPlot: String?, tmdbOverview: String?): String? =
        tmdbOverview?.takeIf { it.isNotBlank() } ?: providerPlot

    fun mergeGenres(providerGenres: List<String>, tmdbGenres: List<String>?): List<String> =
        GenreNormalizer.normalizeList(tmdbGenres.orEmpty() + providerGenres, maxCount = 4)
}
