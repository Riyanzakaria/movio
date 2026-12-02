package id.movio.app.data

import id.movio.domain.GenreNormalizer
import id.movio.domain.HomeTitleNormalizer
import id.movio.domain.SourceTitle
import id.movio.domain.TitleGrouper
import id.movio.domain.TitleKind
import kotlin.math.abs

data class GenreCategoryTile(
    val genre: String,
    val titleCount: Int,
    val posterUrls: List<String?>,
    val gradientVariant: Int,
    val posterFallbackTitles: List<Pair<String, Int>> = emptyList(),
)

/**
 * Logika murni permukaan Sapuan (Cari, Koleksi, Detail, Provider, Pengaturan):
 * bebas Compose agar teruji cepat di JVM.
 */
object SapuanLogic {

    /** Inisial nama pemeran (maks 2 huruf kapital) untuk avatar polos Detail. */
    fun castInitials(name: String): String {
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return "?"
        if (words.size == 1) return words[0].take(2).uppercase()
        return "${words.first().first()}${words.last().first()}".uppercase()
    }

    /** Format nilai rating skor ke gaya Indonesia: "★ 8,4" atau null jika tak ada skor. */
    fun formatScore(score: Double?): String? {
        if (score == null || score <= 0.0) return null
        val formatted = String.format(java.util.Locale.US, "%.1f", score).replace('.', ',')
        return "★ $formatted"
    }

    /** Bentuk 3 saran pengetikan cepat dari riwayat + katalog lokal (maks 6 item). */
    fun buildSuggestions(
        query: String,
        history: List<String>,
        catalogItems: List<SourceTitle>,
        limit: Int = 6,
    ): List<String> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val out = LinkedHashMap<String, String>()
        for (h in history) {
            if (q in h.lowercase()) {
                out.putIfAbsent(h.lowercase(), h)
                if (out.size >= limit) return out.values.toList()
            }
        }
        for (item in catalogItems) {
            val clean = HomeTitleNormalizer.parse(item.name, item.providerLang).cleanTitle
            if (q in clean.lowercase()) {
                out.putIfAbsent(clean.lowercase(), clean)
                if (out.size >= limit) return out.values.toList()
            }
        }
        return out.values.toList()
    }

    /**
     * Rakit ubin Jelajahi Kategori (mozaik 3 poster vertikal 2:3 per genre,
     * masing-masing slot mengambil posterUrl terbaik atau fallback Poster Mesin/gradien).
     */
    fun buildGenreTiles(
        items: List<SourceTitle>,
        tmdbGenresByKey: Map<String, List<String>> = emptyMap(),
        kindFilter: TitleKind? = null,
        maxTiles: Int = 16,
    ): List<GenreCategoryTile> {
        val buckets = LinkedHashMap<String, MutableList<SourceTitle>>()
        val seenPerGenre = LinkedHashMap<String, MutableSet<String>>()

        for (item in items) {
            if (kindFilter != null && item.kind != kindFilter) continue
            val clean = HomeTitleNormalizer.parse(item.name, item.providerLang).cleanTitle
            val key = TitleGrouper.keyFor(clean, item.kind, item.year)
            val itemGenres = GenreNormalizer.normalizeList(
                item.genres + tmdbGenresByKey[key].orEmpty(),
            )
            for (g in itemGenres) {
                val seen = seenPerGenre.getOrPut(g) { LinkedHashSet() }
                if (seen.add(key)) {
                    buckets.getOrPut(g) { mutableListOf() }.add(item)
                }
            }
        }

        return buckets.entries
            .sortedWith(compareByDescending<Map.Entry<String, MutableList<SourceTitle>>> { it.value.size }.thenBy { it.key })
            .take(maxTiles)
            .map { (genre, list) ->
                val distinctPosters = list
                    .mapNotNull { it.posterUrl?.takeIf(String::isNotBlank) }
                    .distinct()
                    .take(3)
                val padded = List(3) { slot -> distinctPosters.getOrNull(slot) }
                val fallbacks = List(3) { slot ->
                    val candidate = list.getOrNull(slot % list.size)
                    val cleanTitle = candidate?.let {
                        HomeTitleNormalizer.parse(it.name, it.providerLang).cleanTitle
                    } ?: genre
                    cleanTitle to (candidate?.year ?: slot)
                }
                GenreCategoryTile(
                    genre = genre,
                    titleCount = list.size,
                    posterUrls = padded,
                    gradientVariant = abs(genre.hashCode()) % 5,
                    posterFallbackTitles = fallbacks,
                )
            }
    }

    /** Format ukuran byte lokal secara manusiawi untuk Pengaturan Cache. */
    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return "Kosong"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "${kb.toInt().coerceAtLeast(1)} KB"
        val mb = kb / 1024.0
        return String.format(java.util.Locale.forLanguageTag("id-ID"), "%.1f MB", mb)
    }
}
