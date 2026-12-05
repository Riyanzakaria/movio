package id.movio.domain

/**
 * Folds confirmed episode pages into one series entry per provider and kind.
 * Lone episodes and weakly marked titles stay untouched; weak candidates
 * fold only when distinct variants share the same provider, kind, and prefix.
 */
object EpisodePageCollapser {

    private val episodicKinds = setOf(
        TitleKind.SERIES, TitleKind.ANIME, TitleKind.ASIAN_DRAMA, TitleKind.CARTOON,
    )

    private data class Candidate(
        val index: Int,
        val item: SourceTitle,
        val seriesName: String,
        val episodeNumber: Int?,
        val weakNumber: Int?,
        val weakPartNumber: Int?,
    )

    private data class Entry(
        val railIndex: Int,
        val item: SourceTitle,
    )

    fun seriesNameOf(item: SourceTitle): String? {
        if (item.kind !in episodicKinds) return null
        val parsed = EpisodeMarkerParser.parse(item.name)
        if (parsed.episodeNumber == null) return null
        val prefix = parsed.seriesPrefix ?: return null
        return HomeTitleNormalizer.parse(prefix, item.providerLang).cleanTitle.ifBlank { null }
    }

    fun collapse(items: List<SourceTitle>): List<SourceTitle> {
        return collapseEntries(
            items.map { Entry(railIndex = 0, item = it) },
            confirmWeakTrailingNumbers = false,
            preserveHighestBadge = false,
        ).map { it.item }
    }

    fun collapseRails(rails: List<HomeRailData>): List<HomeRailData> {
        val entries = rails.flatMapIndexed { railIndex, rail ->
            rail.items.map { Entry(railIndex, it) }
        }
        val collapsed = collapseEntries(
            entries,
            confirmWeakTrailingNumbers = true,
            preserveHighestBadge = true,
        )
        val itemsByRail = collapsed.groupBy { it.railIndex }.mapValues { (_, entriesForRail) ->
            entriesForRail.map { it.item }
        }
        return rails.mapIndexed { index, rail ->
            rail.copy(items = itemsByRail[index].orEmpty())
        }.filter { it.items.isNotEmpty() }
    }

    private fun collapseEntries(
        entries: List<Entry>,
        confirmWeakTrailingNumbers: Boolean,
        preserveHighestBadge: Boolean,
    ): List<Entry> {
        val groups = LinkedHashMap<String, MutableList<Candidate>>()
        entries.forEachIndexed { index, entry ->
            val item = entry.item
            if (item.kind !in episodicKinds) return@forEachIndexed
            val markers = EpisodeMarkerParser.parse(item.name)
            val strongEpisode = markers.episodeNumber
            val weakCandidate = if (strongEpisode == null) {
                EpisodeMarkerParser.weakSeriesNameOf(item.name)
            } else {
                null
            }
            if (strongEpisode == null && (!confirmWeakTrailingNumbers || weakCandidate == null)) {
                return@forEachIndexed
            }
            val seriesName = when {
                strongEpisode != null -> {
                    val prefix = markers.seriesPrefix ?: return@forEachIndexed
                    HomeTitleNormalizer.parse(prefix, item.providerLang).cleanTitle
                }
                weakCandidate != null -> TitleNameCleaner.clean(weakCandidate.seriesName).name
                else -> return@forEachIndexed
            }.ifBlank { return@forEachIndexed }
            val candidate = Candidate(
                index,
                item,
                seriesName,
                strongEpisode,
                weakCandidate?.number?.takeUnless { weakCandidate.isPart },
                weakCandidate?.number?.takeIf { weakCandidate.isPart },
            )
            val key = "${item.providerId}|${item.kind.name}|${TitleGrouper.normalizeTitle(seriesName)}"
            groups.getOrPut(key) { mutableListOf() } += candidate
        }
        if (groups.isEmpty()) return entries

        val dropped = HashSet<Int>()
        val replaced = HashMap<Int, SourceTitle>()
        for (members in groups.values) {
            val weakVariants = members.mapNotNull { it.weakNumber ?: it.weakPartNumber }.distinct()
            val confirmed = members.size >= 2 &&
                (members.any { it.episodeNumber != null } || weakVariants.size >= 2)
            if (!confirmed) continue

            val first = members.first()
            val normalizedSeries = TitleGrouper.normalizeTitle(first.seriesName)
            val memberIndices = members.mapTo(HashSet()) { it.index }
            val realSeries = entries.withIndex().firstOrNull { (index, entry) ->
                val item = entry.item
                index !in memberIndices &&
                    item.providerId == first.item.providerId &&
                    item.kind == first.item.kind &&
                    TitleGrouper.normalizeTitle(
                        HomeTitleNormalizer.parse(item.name, item.providerLang).cleanTitle,
                    ) == normalizedSeries
            }
            val highestEpisode = members.mapNotNull { it.episodeNumber ?: it.weakNumber }.maxOrNull()
            val representative = realSeries?.value?.item ?: first.item
            val representativeIndex = realSeries?.index ?: first.index
            replaced[representativeIndex] = representative.copy(
                name = if (preserveHighestBadge && highestEpisode != null) {
                    "${first.seriesName} Episode $highestEpisode"
                } else if (realSeries == null) {
                    first.seriesName
                } else {
                    representative.name
                },
            )
            members.forEach { if (it.index != representativeIndex) dropped += it.index }
        }
        if (dropped.isEmpty() && replaced.isEmpty()) return entries
        return entries.mapIndexedNotNull { index, entry ->
            when {
                index in dropped -> null
                index in replaced -> entry.copy(item = replaced.getValue(index))
                else -> entry
            }
        }
    }
}
