package id.movio.domain

enum class TitleKind { MOVIE, SERIES, ANIME, ASIAN_DRAMA, LIVE, CARTOON, TORRENT, ADULT, OTHER }

fun kindFromType(raw: String?): TitleKind = when (raw?.trim()?.lowercase()) {
    "movie" -> TitleKind.MOVIE
    "tvseries" -> TitleKind.SERIES
    "anime" -> TitleKind.ANIME
    "asiandrama" -> TitleKind.ASIAN_DRAMA
    "livestream" -> TitleKind.LIVE
    "cartoon" -> TitleKind.CARTOON
    "torrent" -> TitleKind.TORRENT
    "nsfw" -> TitleKind.ADULT
    else -> TitleKind.OTHER
}

data class SourceTitle(
    val providerId: String,
    val providerName: String,
    val providerLang: String,
    val name: String,
    val url: String,
    val typeRaw: String?,
    val posterUrl: String?,
    val year: Int?,
    val quality: String?,
    val genres: List<String> = emptyList(),
) {
    val kind: TitleKind get() = kindFromType(typeRaw)
    val isAdult: Boolean get() = kind == TitleKind.ADULT
}

data class HomeRailData(
    val providerId: String,
    val providerName: String,
    val section: String,
    val items: List<SourceTitle>,
)

data class GroupedTitle(
    val key: String,
    val primary: SourceTitle,
    val sources: List<SourceTitle>,
)

object TitleGrouper {

    fun normalizeTitle(name: String): String =
        // Bersihkan dulu lewat pembersih nama yang sama dengan yang
        // menggambar judul: tanpa itu, seri yang sama dari dua provider
        // gagal satu kelompok hanya karena ekornya berbeda ("Subtitle
        // Indonesia" vs "Sub Indo" vs "[ Indonesia]").
        TitleNameCleaner.clean(name).name.lowercase()
            .filter { it.isLetterOrDigit() || it.isWhitespace() }
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    /** Kunci identitas satu judul lintas sumber: nama bersih | jenis | tahun. */
    fun keyFor(name: String, kind: TitleKind, year: Int?): String =
        "${normalizeTitle(name)}|${kind.name}|${year?.toString() ?: "null"}"

    /** Kunci serial: seperti kunci judul tetapi tanpa tahun, supaya musim dan varian tahun berbagi satu ingatan. */
    fun seriesKeyFor(name: String, kind: TitleKind): String =
        "${normalizeTitle(name)}|${kind.name}"

    // Gabung konservatif: tahun null hanya bergabung dengan tahun null.
    fun group(items: List<SourceTitle>): List<GroupedTitle> {
        val byKey = LinkedHashMap<String, MutableList<SourceTitle>>()
        for (item in items) {
            val key = keyFor(item.name, item.kind, item.year)
            byKey.getOrPut(key) { mutableListOf() } += item
        }
        return byKey.map { (key, sources) ->
            GroupedTitle(key = key, primary = sources.first(), sources = sources.toList())
        }
    }
}

data class CatalogFilterState(
    val kind: TitleKind? = null,
    val language: String? = null,
    val showAdult: Boolean = false,
    val hiddenHomeProviderIds: Set<String> = emptySet(),
)

object CatalogFilter {

    fun passes(item: SourceTitle, filter: CatalogFilterState): Boolean {
        if (item.isAdult && !filter.showAdult) return false
        if (filter.kind != null && item.kind != filter.kind) return false
        if (filter.language != null && !item.providerLang.equals(filter.language, ignoreCase = true)) return false
        return true
    }

    fun visibleItems(items: List<SourceTitle>, filter: CatalogFilterState): List<SourceTitle> =
        items.filter { passes(it, filter) }

    fun visibleGroups(groups: List<GroupedTitle>, filter: CatalogFilterState): List<GroupedTitle> =
        groups.mapNotNull { group ->
            val visible = group.sources.filter { passes(it, filter) }
            if (visible.isEmpty()) null
            else group.copy(primary = visible.first(), sources = visible)
        }
}

data class EpisodeData(
    val data: String,
    val name: String?,
    val season: Int?,
    val episode: Int?,
    val posterUrl: String? = null,
)

data class TitleDetailData(
    val providerId: String,
    val name: String,
    val url: String,
    val typeRaw: String?,
    val plot: String?,
    val year: Int?,
    val dataUrl: String?,
    val episodes: List<EpisodeData>,
    val showStatus: String?,
    val genres: List<String> = emptyList(),
    val posterUrl: String? = null,
    val backgroundPosterUrl: String? = null,
    val score: Double? = null,
    val cast: List<TmdbCastMember> = emptyList(),
) {
    val kind: TitleKind get() = kindFromType(typeRaw)
}

sealed interface SubtitleState {
    data object Unknown : SubtitleState
    data object None : SubtitleState
    data class Available(val languages: List<String>, val hasIndonesian: Boolean) : SubtitleState
}

object SubtitleStateResolver {

    fun isIndonesian(lang: String): Boolean =
        lang.trim().lowercase() in setOf("indonesian", "indonesia", "bahasa indonesia", "id", "ind")

    fun fromLanguages(languages: List<String>?): SubtitleState = when {
        languages == null -> SubtitleState.Unknown
        languages.isEmpty() -> SubtitleState.None
        else -> {
            val unique = languages.distinct()
            SubtitleState.Available(
                languages = unique,
                hasIndonesian = unique.any { isIndonesian(it) },
            )
        }
    }
}
