package id.movio.domain

/** Keluarga rail Beranda untuk menegakkan kuota kemunculan d.5. */
enum class HomeFamily {
    PERSONAL,
    COMBINED,
    GENRE,
    KIND,
    PROVIDER,
}

enum class HomeCardRatio {
    PORTRAIT_2X3,
    LANDSCAPE_16X9,
}

enum class HomeChipSelection {
    ALL,
    ANIME,
    DONGHUA,
    FILM,
    SERIES,
    DRAMA_ASIA,
    CARTOON,
}

data class HomeBadge(
    val leftLabel: String? = null,
    val rightLabel: String? = null,
    val rightIsWhiteSub: Boolean = false,
)

data class HomeCardItem(
    val titleKey: String,
    val seriesKey: String,
    val cleanTitle: String,
    val primary: SourceTitle,
    val sourceCount: Int,
    val mergedGenres: List<String>,
    val badge: HomeBadge,
    val backdropUrl: String? = null,
    val tmdbPosterUrl: String? = null,
    val voteAverage: Double? = null,
    val isDonghua: Boolean = false,
)

data class HomeSectionSpec(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val family: HomeFamily,
    val ratio: HomeCardRatio,
    val isTop10: Boolean = false,
    val items: List<HomeCardItem>,
)

private const val COMBINED_RAIL_CAP = 15
private const val DEFAULT_RAIL_CAP = 12

data class HomeHeroSlide(
    val card: HomeCardItem,
    val genreLine: String,
    val metaLine: String,
    val isTmdbBackdrop: Boolean,
)

data class HomeAssemblyResult(
    val heroSlides: List<HomeHeroSlide>,
    val sections: List<HomeSectionSpec>,
    val availableGenres: List<String>,
    val availableLanguages: List<String>,
    val kindCounts: Map<HomeChipSelection, Int>,
)

/**
 * Membersihkan judul kartu Beranda agar nama episode, penanda Sub/Dub,
 * tahun dalam kurung, dan kualitas dipindah ke lencana atau metadata saja.
 */
object HomeTitleNormalizer {

    private val subMarker = Regex(
        """(?i)\b(sub\s*indo|subtitle\s*indonesia|subtitles\s*indonesia|sub\s*indonesia|indo\s*sub)\b""",
    )
    private val dubMarker = Regex(
        """(?i)\b(dub\s*indo|dubbing\s*indonesia|dub\s*indonesia|dubbed|sulih\s*suara)\b""",
    )
    private val trailingYearParenRegex = Regex(
        """\s*[\[(]\s*(?:19|20)\d{2}\s*[])]\s*$""",
    )
    private val trailingBareYearRegex = Regex(
        """\s+((?:19|20)\d{2})\s*$""",
    )
    private val missingSpaceAfterApostropheS = Regex("""(?<='s)(?=[A-Z])""")
    private val multiSpace = Regex("\\s+")

    data class ParsedCardText(
        val cleanTitle: String,
        val episodeBadge: String?,
        val isSub: Boolean,
        val isDub: Boolean,
    )

    data class TrailingYearSplit(
        val title: String,
        val year: Int,
    )

    /**
     * Ekstrak tahun telanjang (19xx/20xx) di ekor judul bersih bila sisa nama
     * sesudah pemotongan tidak kosong dan judul tidak sudah memakai tahun dalam kurung.
     */
    fun extractTrailingBareYear(raw: String, providerLang: String = ""): TrailingYearSplit? {
        val clean = parse(raw, providerLang).cleanTitle
        if (clean.isBlank()) return null
        val trimmedRaw = raw.trim()
        val rawClean = TitleNameCleaner.clean(
            EpisodeMarkerParser.parse(trimmedRaw).cleanedTitle
                .replace(dubMarker, " ")
                .replace(subMarker, " ")
                .replace(multiSpace, " ")
                .trim(),
        ).name
        if (trailingYearParenRegex.containsMatchIn(rawClean)) return null

        val match = trailingBareYearRegex.find(clean) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val stripped = clean.removeRange(match.range)
            .replace(multiSpace, " ")
            .trim('-', '—', '–', ':', '|', '/', ' ')
        if (stripped.isBlank()) return null
        return TrailingYearSplit(title = stripped, year = year)
    }

    /** Hapus kemunculan terakhir token tahun telanjang sambil mempertahankan penanda episode/Sub/Dub. */
    fun stripYearTokenPreservingMarkers(raw: String, year: Int): String {
        val yearTokenRegex = Regex("""\s+$year(?=\s|$)""")
        val lastMatch = yearTokenRegex.findAll(raw).lastOrNull() ?: return raw
        return raw.removeRange(lastMatch.range)
            .replace(multiSpace, " ")
            .trim()
    }

    fun parse(raw: String, providerLang: String = "", sectionHint: String = ""): ParsedCardText {
        // Awalan pagar pada judul mentah provider (mis. "#Zombie
        // Sagashitemasu") adalah sisa penanda daftar sumber, bukan bagian
        // judul; tanpa dibuang di sini ia bocor ke semua permukaan yang
        // menampilkan judul sesi dan riwayat.
        val trimmed = raw.trim().trimStart('#').trim().replace(missingSpaceAfterApostropheS, " ")
        val markers = EpisodeMarkerParser.parse(trimmed)
        val hasDub = dubMarker.containsMatchIn(trimmed) || dubMarker.containsMatchIn(sectionHint)
        val hasSub = !hasDub && (
            subMarker.containsMatchIn(trimmed) ||
                (markers.markerText?.contains("indonesia", ignoreCase = true) == true) ||
                (providerLang.equals("id", ignoreCase = true) && markers.episodeNumber != null)
        )

        val withoutMarkers = markers.cleanedTitle
            .replace(dubMarker, " ")
            .replace(subMarker, " ")
            .replace(multiSpace, " ")
            .trim()
        var candidate = TitleNameCleaner.clean(withoutMarkers).name
        // Buang tahun dalam kurung & embel-embel Season N tanpa subjudul dari kartu tampilan.
        var previous: String
        do {
            previous = candidate
            candidate = candidate
                .replace(trailingYearParenRegex, "")
                .replace(multiSpace, " ")
                .trim('-', '—', '–', ':', '|', '/', ' ')
            candidate = TitleNameCleaner.clean(candidate).name
                .replace(multiSpace, " ")
                .trim('-', '—', '–', ':', '|', '/', ' ')
        } while (candidate != previous && candidate.isNotBlank())

        val cleaned = candidate
            .ifBlank { TitleNameCleaner.clean(withoutMarkers).name }
            .ifBlank { TitleNameCleaner.clean(trimmed).name }

        return ParsedCardText(
            cleanTitle = cleaned,
            episodeBadge = markers.episodeNumber?.let { "Ep. $it" },
            isSub = hasSub,
            isDub = hasDub,
        )
    }
}

/**
 * Perakit seluruh isi Beranda dari rail mentah multi-provider:
 * menggabungkan duplikat lintas provider, membangun Hero + rail kurasi + rail genre +
 * semua rail provider berjudul konten, lalu menerapkan kuota d.5 secara deterministik.
 */
object HomeAssembler {

    private const val MAX_SECTIONS = 60
    private const val MIN_CURATED_ITEMS = 3
    private const val TOP_10_EXACT_COUNT = 10
    private const val MIN_KIND_BESTSELLER_ITEMS = 6
    private const val MIN_GENRE_ITEMS = 6
    private const val MIN_RECENTLY_ADDED_ITEMS = 3

    private const val QUOTA_TOTAL_CATALOG = 5
    private const val QUOTA_COMBINED = 2
    private const val QUOTA_GENRE = 2
    private const val QUOTA_KIND = 1
    private const val QUOTA_PROVIDER = 1

    private val knownProviderNames = listOf(
        "Anichin",
        "Budi",
        "Dubbindo",
        "Kawanfilm",
        "Kuramanime",
        "Otakudesu",
        "Samehadaku",
    )

    private val episodeSectionSignals = listOf(
        "episode",
        "ep terbaru",
        "terbaru",
        "update",
        "rilis",
        "recent",
        "latest",
    )

    private val ongoingSectionSignals = listOf(
        "ongoing",
        "on-going",
        "sedang tayang",
        "tayang",
        "airing",
        "simulcast",
    )

    private val trendingSectionSignals = listOf(
        "trending",
        "populer",
        "popular",
        "top",
        "hot",
        "terlaris",
        "unggulan",
        "terbaik",
    )

    fun isDonghuaSource(item: SourceTitle): Boolean =
        item.providerName.equals("Anichin", ignoreCase = true) ||
            item.genres.any { it.contains("donghua", ignoreCase = true) }

    fun matchesChip(item: SourceTitle, chip: HomeChipSelection): Boolean {
        val donghua = isDonghuaSource(item)
        return when (chip) {
            HomeChipSelection.ALL -> true
            HomeChipSelection.ANIME -> item.kind == TitleKind.ANIME && !donghua
            HomeChipSelection.DONGHUA -> donghua
            HomeChipSelection.FILM -> item.kind == TitleKind.MOVIE
            HomeChipSelection.SERIES -> item.kind == TitleKind.SERIES
            HomeChipSelection.DRAMA_ASIA -> item.kind == TitleKind.ASIAN_DRAMA
            HomeChipSelection.CARTOON -> item.kind == TitleKind.CARTOON && !donghua
        }
    }

    fun chipMatches(card: HomeCardItem, chip: HomeChipSelection): Boolean = when (chip) {
        HomeChipSelection.ALL -> true
        HomeChipSelection.ANIME -> card.primary.kind == TitleKind.ANIME && !card.isDonghua
        HomeChipSelection.DONGHUA -> card.isDonghua
        HomeChipSelection.FILM -> card.primary.kind == TitleKind.MOVIE
        HomeChipSelection.SERIES -> card.primary.kind == TitleKind.SERIES
        HomeChipSelection.DRAMA_ASIA -> card.primary.kind == TitleKind.ASIAN_DRAMA
        HomeChipSelection.CARTOON -> card.primary.kind == TitleKind.CARTOON && !card.isDonghua
    }

    fun kindDisplayLabel(kind: TitleKind, isDonghua: Boolean = false): String = when {
        isDonghua -> "Donghua"
        kind == TitleKind.MOVIE -> "Film"
        kind == TitleKind.SERIES -> "Serial"
        kind == TitleKind.ANIME -> "Anime"
        kind == TitleKind.ASIAN_DRAMA -> "Drama Asia"
        kind == TitleKind.CARTOON -> "Kartun"
        kind == TitleKind.LIVE -> "Siaran Langsung"
        kind == TitleKind.TORRENT -> "Torrent"
        kind == TitleKind.ADULT -> "Dewasa"
        else -> "Tontonan"
    }

    /** Bangun snapshot kunci kanonik untuk perbandingan "Baru Ditambahkan" sesi berikutnya. */
    fun extractSnapshotKeys(rails: List<HomeRailData>): Set<String> {
        val out = LinkedHashSet<String>()
        val yearsBySeriesKey = yearVariantsBySeries(rails)
        for (rail in rails) {
            for (item in rail.items) {
                val parsed = HomeTitleNormalizer.parse(item.name, item.providerLang, rail.section)
                out += homeCardKey(parsed.cleanTitle, item.kind, item.year, yearsBySeriesKey)
            }
        }
        return out
    }

    fun assemble(
        rails: List<HomeRailData>,
        filter: CatalogFilterState,
        chipSelection: HomeChipSelection = HomeChipSelection.ALL,
        activeGenre: String? = null,
        hasPreviousSnapshot: Boolean = false,
        firstSeenKeys: Set<String> = emptySet(),
        tmdbBackdropsByTitleKey: Map<String, String> = emptyMap(),
        tmdbPostersByTitleKey: Map<String, String> = emptyMap(),
        tmdbGenresByTitleKey: Map<String, List<String>> = emptyMap(),
        tmdbVoteByTitleKey: Map<String, Double> = emptyMap(),
        heroLimit: Int = 3,
    ): HomeAssemblyResult {
        // 1. Kumpulkan statistik global dari seluruh rail terfilter dasar (bahasa + dewasa + provider)
        //    agar chip kategori dan daftar genre tetap konsisten di layar.
        val baseRails = rails.mapNotNull { rail ->
            if (filter.hiddenHomeProviderIds.isNotEmpty() && rail.providerId in filter.hiddenHomeProviderIds) {
                return@mapNotNull null
            }
            val filtered = rail.items.filter { item ->
                (filter.showAdult || !item.isAdult) &&
                    (filter.language == null || item.providerLang == filter.language) &&
                    (filter.hiddenHomeProviderIds.isEmpty() || item.providerId !in filter.hiddenHomeProviderIds)
            }
            if (filtered.isEmpty()) null else rail.copy(items = filtered)
        }
        val yearsBySeriesKey = yearVariantsBySeries(baseRails)

        val allEntries = collectCardEntries(
            rails = baseRails,
            yearsBySeriesKey = yearsBySeriesKey,
            tmdbBackdropsByTitleKey = tmdbBackdropsByTitleKey,
            tmdbPostersByTitleKey = tmdbPostersByTitleKey,
            tmdbGenresByTitleKey = tmdbGenresByTitleKey,
            tmdbVoteByTitleKey = tmdbVoteByTitleKey,
        )

        val chipCounts = linkedMapOf<HomeChipSelection, Int>()
        val cardsBeforeChipAndGenre = allEntries.cardsByKey.values.toList()
        chipCounts[HomeChipSelection.ALL] = cardsBeforeChipAndGenre.size
        for (chip in HomeChipSelection.entries) {
            if (chip == HomeChipSelection.ALL) continue
            val count = cardsBeforeChipAndGenre.count { chipMatches(it, chip) }
            if (count > 0) chipCounts[chip] = count
        }

        val genreTotals = linkedMapOf<String, Int>()
        for (card in cardsBeforeChipAndGenre) {
            for (g in card.mergedGenres) {
                genreTotals[g] = (genreTotals[g] ?: 0) + 1
            }
        }
        val availableGenres = genreTotals.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }

        val availableLanguages = baseRails
            .flatMap { it.items }
            .map { it.providerLang }
            .filter { it.isNotBlank() }
            .distinct()

        // 2. Terapkan filter jenis (CatalogFilterState.kind atau HomeChipSelection) + genre aktif.
        val normalizedActiveGenre = activeGenre?.let { GenreNormalizer.normalize(it) ?: it.trim() }
        val activeCardsByKey = linkedMapOf<String, HomeCardItem>()
        for ((key, card) in allEntries.cardsByKey) {
            val matchesCatalogKind = filter.kind == null || card.primary.kind == filter.kind
            val matchesChip = chipMatches(card, chipSelection)
            val matchesGenre = normalizedActiveGenre == null ||
                card.mergedGenres.any { it.equals(normalizedActiveGenre, ignoreCase = true) }
            if (matchesCatalogKind && matchesChip && matchesGenre) {
                activeCardsByKey[key] = card
            }
        }

        if (activeCardsByKey.isEmpty()) {
            return HomeAssemblyResult(
                heroSlides = emptyList(),
                sections = emptyList(),
                availableGenres = availableGenres,
                availableLanguages = availableLanguages,
                kindCounts = chipCounts,
            )
        }

        // 3. Pilih hingga [heroLimit] judul unggulan lintas sumber untuk Hero.
        val heroSlides = buildHeroSlides(
            cards = activeCardsByKey.values.toList(),
            tmdbBackdropsByTitleKey = tmdbBackdropsByTitleKey,
            limit = heroLimit,
        )

        // 4. Rakit kandidat rail sesuai urutan editorial spesifikasi §d.
        val candidateSections = mutableListOf<HomeSectionSpec>()

        // (a) Sedang Tren: skor lintas-provider + posisi awal + sinyal tren provider.
        val trendingCards = activeCardsByKey.values
            .sortedWith(
                compareByDescending<HomeCardItem> { it.sourceCount }
                    .thenByDescending { allEntries.trendingScore[it.titleKey] ?: 0 }
                    .thenByDescending { it.primary.year ?: 0 }
                    .thenBy { allEntries.firstAppearance[it.titleKey] ?: Int.MAX_VALUE },
            )
            .take(50)
        if (trendingCards.size >= MIN_CURATED_ITEMS) {
            candidateSections += HomeSectionSpec(
                id = "combined_trending",
                title = "Sedang Tren",
                family = HomeFamily.COMBINED,
                ratio = HomeCardRatio.PORTRAIT_2X3,
                items = trendingCards,
            )
        }

        // (b) Top 10 Hari Ini: WAJIB genap 10 judul unik; jika kurang dari 10, sembunyikan rail ini.
        val top10Candidates = activeCardsByKey.values
            .sortedWith(
                compareByDescending<HomeCardItem> { (it.sourceCount * 3) + (allEntries.trendingScore[it.titleKey] ?: 0) }
                    .thenByDescending {
                        if (!it.tmdbPosterUrl.isNullOrBlank() || !it.primary.posterUrl.isNullOrBlank()) 1 else 0
                    }
                    .thenByDescending { it.voteAverage ?: 0.0 }
                    .thenBy { allEntries.firstAppearance[it.titleKey] ?: Int.MAX_VALUE },
            )
            .take(TOP_10_EXACT_COUNT)
        if (top10Candidates.size == TOP_10_EXACT_COUNT) {
            candidateSections += HomeSectionSpec(
                id = "combined_top10",
                title = "Top 10 Hari Ini",
                family = HomeFamily.COMBINED,
                ratio = HomeCardRatio.PORTRAIT_2X3,
                isTop10 = true,
                items = top10Candidates,
            )
        }

        // (c) Rilis Terbaru: punya tahun terbaru atau berasal dari rail rilis/terbaru.
        val latestReleaseCards = activeCardsByKey.values
            .filter { card ->
                card.primary.year != null || (allEntries.latestReleaseScore[card.titleKey] ?: 0) > 0
            }
            .sortedWith(
                compareByDescending<HomeCardItem> { it.primary.year ?: 0 }
                    .thenByDescending { allEntries.latestReleaseScore[it.titleKey] ?: 0 }
                    .thenBy { allEntries.firstAppearance[it.titleKey] ?: Int.MAX_VALUE },
            )
            .take(50)
        if (latestReleaseCards.size >= MIN_CURATED_ITEMS) {
            candidateSections += HomeSectionSpec(
                id = "combined_latest_releases",
                title = "Rilis Terbaru",
                family = HomeFamily.COMBINED,
                ratio = HomeCardRatio.PORTRAIT_2X3,
                items = latestReleaseCards,
            )
        }

        // (d) Episode Terbaru (16:9): judul seri/anime/donghua dengan ep badge atau sinyal episode rail.
        val episodeCards = activeCardsByKey.values
            .filter { card ->
                val episodicKind = card.primary.kind in setOf(
                    TitleKind.ANIME,
                    TitleKind.SERIES,
                    TitleKind.ASIAN_DRAMA,
                    TitleKind.CARTOON,
                )
                card.badge.leftLabel != null || (episodicKind && (allEntries.episodeScore[card.titleKey] ?: 0) > 0)
            }
            .sortedWith(
                compareByDescending<HomeCardItem> { if (it.badge.leftLabel != null) 2 else 0 }
                    .thenByDescending { allEntries.episodeScore[it.titleKey] ?: 0 }
                    .thenBy { allEntries.firstAppearance[it.titleKey] ?: Int.MAX_VALUE },
            )
            .take(50)
        if (episodeCards.size >= MIN_CURATED_ITEMS) {
            candidateSections += HomeSectionSpec(
                id = "combined_latest_episodes",
                title = "Episode Terbaru",
                subtitle = "Ketuk untuk langsung memutar",
                family = HomeFamily.COMBINED,
                ratio = HomeCardRatio.LANDSCAPE_16X9,
                items = episodeCards,
            )
        }

        // (e) Baru Ditambahkan: hanya bila ada pembanding snapshot sebelumnya & >= 3 judul baru.
        if (hasPreviousSnapshot) {
            val newCards = activeCardsByKey.values
                .filter { it.titleKey in firstSeenKeys }
                .take(50)
            if (newCards.size >= MIN_RECENTLY_ADDED_ITEMS) {
                candidateSections += HomeSectionSpec(
                    id = "combined_newly_added",
                    title = "Baru Ditambahkan",
                    family = HomeFamily.COMBINED,
                    ratio = HomeCardRatio.PORTRAIT_2X3,
                    items = newCards,
                )
            }
        }

        // (f) Sedang Tayang: seri/anime ongoing atau rail tayang aktif.
        val ongoingCards = activeCardsByKey.values
            .filter { card ->
                (allEntries.ongoingScore[card.titleKey] ?: 0) > 0 ||
                    (card.badge.leftLabel != null && card.primary.kind in setOf(TitleKind.ANIME, TitleKind.SERIES, TitleKind.ASIAN_DRAMA))
            }
            .sortedWith(
                compareByDescending<HomeCardItem> { allEntries.ongoingScore[it.titleKey] ?: 0 }
                    .thenByDescending { it.sourceCount }
                    .thenBy { allEntries.firstAppearance[it.titleKey] ?: Int.MAX_VALUE },
            )
            .take(50)
        if (ongoingCards.size >= MIN_CURATED_ITEMS) {
            candidateSections += HomeSectionSpec(
                id = "combined_ongoing",
                title = "Sedang Tayang",
                family = HomeFamily.COMBINED,
                ratio = HomeCardRatio.PORTRAIT_2X3,
                items = ongoingCards,
            )
        }

        // (g) ‹Jenis› Terlaris (>= 6 judul per jenis).
        val kindSpecs = listOf(
            "anime" to Pair("Anime Terlaris") { c: HomeCardItem -> chipMatches(c, HomeChipSelection.ANIME) },
            "donghua" to Pair("Donghua Terlaris") { c: HomeCardItem -> chipMatches(c, HomeChipSelection.DONGHUA) },
            "film" to Pair("Film Terlaris") { c: HomeCardItem -> chipMatches(c, HomeChipSelection.FILM) },
            "serial" to Pair("Serial Terlaris") { c: HomeCardItem -> chipMatches(c, HomeChipSelection.SERIES) },
            "drama_asia" to Pair("Drama Asia Terlaris") { c: HomeCardItem -> chipMatches(c, HomeChipSelection.DRAMA_ASIA) },
            "kartun" to Pair("Kartun Terlaris") { c: HomeCardItem -> chipMatches(c, HomeChipSelection.CARTOON) },
        )
        for ((idSuffix, pair) in kindSpecs) {
            val (sectionTitle, matcher) = pair
            val itemsForKind = activeCardsByKey.values
                .filter(matcher)
                .sortedWith(
                    compareByDescending<HomeCardItem> { it.sourceCount }
                        .thenByDescending { allEntries.trendingScore[it.titleKey] ?: 0 }
                        .thenBy { allEntries.firstAppearance[it.titleKey] ?: Int.MAX_VALUE },
                )
                .take(18)
            if (itemsForKind.size >= MIN_KIND_BESTSELLER_ITEMS) {
                candidateSections += HomeSectionSpec(
                    id = "kind_$idSuffix",
                    title = sectionTitle,
                    family = HomeFamily.KIND,
                    ratio = HomeCardRatio.PORTRAIT_2X3,
                    items = itemsForKind,
                )
            }
        }

        // (h) Genre: ‹nama› untuk semua genre yang memenuhi >= 6 judul, diurutkan terbanyak.
        val activeGenreBuckets = linkedMapOf<String, MutableList<HomeCardItem>>()
        for (card in activeCardsByKey.values) {
            for (g in card.mergedGenres) {
                activeGenreBuckets.getOrPut(g) { mutableListOf() }.add(card)
            }
        }
        val qualifiedGenres = activeGenreBuckets.entries
            .filter { it.value.size >= MIN_GENRE_ITEMS }
            .sortedWith(compareByDescending<Map.Entry<String, MutableList<HomeCardItem>>> { it.value.size }.thenBy { it.key })

        for ((genreName, items) in qualifiedGenres) {
            val deduped = items.distinctBy { it.titleKey }.take(18)
            if (deduped.size >= MIN_GENRE_ITEMS) {
                candidateSections += HomeSectionSpec(
                    id = "genre_${genreName.lowercase().replace(' ', '_')}",
                    title = "Genre: $genreName",
                    family = HomeFamily.GENRE,
                    ratio = HomeCardRatio.PORTRAIT_2X3,
                    items = deduped,
                )
            }
        }

        // (i) Semua rail getMainPage dari provider dengan judul berbasis konten + resolusi tabrakan.
        val resolvedProviderRails = buildProviderContentSections(
            baseRails = baseRails,
            activeCardsByKey = activeCardsByKey,
            yearsBySeriesKey = yearsBySeriesKey,
            existingTitles = candidateSections.map { it.title.lowercase() }.toMutableSet(),
        )
        candidateSections += resolvedProviderRails

        // 5. Terapkan kuota d.5 & filter ukuran minimum akhir + batas maksimal 60 seksi.
        val quotaApplied = applyQuotas(candidateSections)
            .take(MAX_SECTIONS)
        val isDefaultFeed = chipSelection == HomeChipSelection.ALL &&
            activeGenre == null && filter.kind == null
        val finalSections = if (isDefaultFeed) HomeBalance.apply(quotaApplied) else quotaApplied

        return HomeAssemblyResult(
            heroSlides = heroSlides,
            sections = finalSections,
            availableGenres = availableGenres,
            availableLanguages = availableLanguages,
            kindCounts = chipCounts,
        )
    }

    private class CollectedEntries {
        val cardsByKey = LinkedHashMap<String, HomeCardItem>()
        val firstAppearance = LinkedHashMap<String, Int>()
        val trendingScore = LinkedHashMap<String, Int>()
        val latestReleaseScore = LinkedHashMap<String, Int>()
        val episodeScore = LinkedHashMap<String, Int>()
        val ongoingScore = LinkedHashMap<String, Int>()
    }

    private fun collectCardEntries(
        rails: List<HomeRailData>,
        yearsBySeriesKey: Map<String, Set<Int>>,
        tmdbBackdropsByTitleKey: Map<String, String>,
        tmdbPostersByTitleKey: Map<String, String>,
        tmdbGenresByTitleKey: Map<String, List<String>>,
        tmdbVoteByTitleKey: Map<String, Double>,
    ): CollectedEntries {
        val out = CollectedEntries()
        val sourcesByKey = LinkedHashMap<String, LinkedHashSet<String>>()
        val genresByKey = LinkedHashMap<String, LinkedHashSet<String>>()
        val badgeByKey = LinkedHashMap<String, HomeBadge>()
        val primaryByKey = LinkedHashMap<String, SourceTitle>()
        val cleanTitleByKey = LinkedHashMap<String, String>()
        val seriesKeyByKey = LinkedHashMap<String, String>()
        val donghuaFlags = LinkedHashMap<String, Boolean>()

        var orderIndex = 0
        for (rail in rails) {
            val secLower = rail.section.lowercase()
            val railLooksTrending = trendingSectionSignals.any { it in secLower }
            val railLooksLatest = "rilis" in secLower || "terbaru" in secLower || "latest" in secLower || "recent" in secLower
            val railLooksEpisode = episodeSectionSignals.any { it in secLower }
            val railLooksOngoing = ongoingSectionSignals.any { it in secLower }
            val railLooksDonghua = "donghua" in secLower || rail.providerName.equals("Anichin", ignoreCase = true)

            for (raw in rail.items) {
                val parsed = HomeTitleNormalizer.parse(raw.name, raw.providerLang, rail.section)
                val key = homeCardKey(parsed.cleanTitle, raw.kind, raw.year, yearsBySeriesKey)
                val sKey = TitleGrouper.seriesKeyFor(parsed.cleanTitle, raw.kind)

                if (key !in out.firstAppearance) {
                    out.firstAppearance[key] = orderIndex
                }
                orderIndex += 1

                if (railLooksTrending) out.trendingScore[key] = (out.trendingScore[key] ?: 0) + 1
                if (railLooksLatest) out.latestReleaseScore[key] = (out.latestReleaseScore[key] ?: 0) + 1
                if (railLooksEpisode) out.episodeScore[key] = (out.episodeScore[key] ?: 0) + 1
                if (railLooksOngoing) out.ongoingScore[key] = (out.ongoingScore[key] ?: 0) + 1

                sourcesByKey.getOrPut(key) { LinkedHashSet() }.add(raw.providerId)
                cleanTitleByKey.putIfAbsent(key, parsed.cleanTitle)
                seriesKeyByKey.putIfAbsent(key, sKey)

                val gSet = genresByKey.getOrPut(key) { LinkedHashSet() }
                for (g in GenreNormalizer.normalizeList(raw.genres)) {
                    gSet.add(g)
                }
                (tmdbGenresByTitleKey[key] ?: tmdbGenresByTitleKey[sKey])?.let { extra ->
                    for (g in GenreNormalizer.normalizeList(extra)) {
                        gSet.add(g)
                    }
                }
                if (railLooksDonghua || "donghua" in raw.name.lowercase() || gSet.any { it.equals("Kultivasi", ignoreCase = true) }) {
                    donghuaFlags[key] = true
                }

                // Pilih representasi utama dengan poster dan tahun terlengkap.
                val existingPrimary = primaryByKey[key]
                val candidatePrimary = raw.copy(
                    name = parsed.cleanTitle,
                    genres = gSet.toList(),
                )
                if (existingPrimary == null || isBetterPrimary(candidatePrimary, existingPrimary)) {
                    primaryByKey[key] = candidatePrimary
                }

                // Gabungkan informasi lencana: pertahankan Ep. N terbaru + SUB/DUB bila ada.
                val prevBadge = badgeByKey[key]
                val rightLabel = when {
                    parsed.isDub -> "DUB"
                    parsed.isSub -> "SUB"
                    prevBadge?.rightLabel != null -> prevBadge.rightLabel
                    else -> null
                }
                val rightIsWhite = when {
                    rightLabel == "SUB" -> true
                    rightLabel == "DUB" -> false
                    else -> prevBadge?.rightIsWhiteSub ?: false
                }
                badgeByKey[key] = HomeBadge(
                    leftLabel = highestEpisodeBadge(prevBadge?.leftLabel, parsed.episodeBadge),
                    rightLabel = rightLabel,
                    rightIsWhiteSub = rightIsWhite,
                )
            }
        }

        for ((key, primary) in primaryByKey) {
            val sKey = seriesKeyByKey[key] ?: key
            val mergedGenres = genresByKey[key]?.toList().orEmpty()
            out.cardsByKey[key] = HomeCardItem(
                titleKey = key,
                seriesKey = sKey,
                cleanTitle = cleanTitleByKey[key] ?: primary.name,
                primary = primary.copy(genres = mergedGenres),
                sourceCount = sourcesByKey[key]?.size ?: 1,
                mergedGenres = mergedGenres,
                badge = badgeByKey[key] ?: HomeBadge(),
                backdropUrl = tmdbBackdropsByTitleKey[key] ?: tmdbBackdropsByTitleKey[sKey],
                tmdbPosterUrl = tmdbPostersByTitleKey[key] ?: tmdbPostersByTitleKey[sKey],
                voteAverage = tmdbVoteByTitleKey[key] ?: tmdbVoteByTitleKey[sKey],
                isDonghua = donghuaFlags[key] == true,
            )
        }
        return out
    }

    private fun highestEpisodeBadge(first: String?, second: String?): String? {
        val firstNumber = first?.removePrefix("Ep.")?.trim()?.toIntOrNull()
        val secondNumber = second?.removePrefix("Ep.")?.trim()?.toIntOrNull()
        return when {
            firstNumber == null -> second
            secondNumber == null -> first
            secondNumber > firstNumber -> second
            else -> first
        }
    }

    private fun yearVariantsBySeries(rails: List<HomeRailData>): Map<String, Set<Int>> {
        val yearsBySeriesKey = LinkedHashMap<String, MutableSet<Int>>()
        for (rail in rails) {
            for (item in rail.items) {
                val year = item.year ?: continue
                if (item.kind !in setOf(TitleKind.SERIES, TitleKind.ANIME, TitleKind.ASIAN_DRAMA, TitleKind.CARTOON)) {
                    continue
                }
                val title = HomeTitleNormalizer.parse(item.name, item.providerLang, rail.section).cleanTitle
                val key = TitleGrouper.seriesKeyFor(title, item.kind)
                yearsBySeriesKey.getOrPut(key) { linkedSetOf() }.add(year)
            }
        }
        return yearsBySeriesKey
    }

    private fun homeCardKey(
        title: String,
        kind: TitleKind,
        year: Int?,
        yearsBySeriesKey: Map<String, Set<Int>>,
    ): String {
        if (kind !in setOf(TitleKind.SERIES, TitleKind.ANIME, TitleKind.ASIAN_DRAMA, TitleKind.CARTOON)) {
            return TitleGrouper.keyFor(title, kind, year)
        }
        val seriesKey = TitleGrouper.seriesKeyFor(title, kind)
        val effectiveYear = year ?: yearsBySeriesKey[seriesKey]?.singleOrNull()
        return TitleGrouper.keyFor(title, kind, effectiveYear)
    }

    private fun isBetterPrimary(candidate: SourceTitle, current: SourceTitle): Boolean {
        val candHasPoster = !candidate.posterUrl.isNullOrBlank()
        val currHasPoster = !current.posterUrl.isNullOrBlank()
        if (candHasPoster != currHasPoster) return candHasPoster
        val candHasYear = candidate.year != null
        val currHasYear = current.year != null
        if (candHasYear != currHasYear) return candHasYear
        return candidate.genres.size > current.genres.size
    }

    private fun buildHeroSlides(
        cards: List<HomeCardItem>,
        tmdbBackdropsByTitleKey: Map<String, String>,
        limit: Int,
    ): List<HomeHeroSlide> {
        if (limit <= 0) return emptyList()
        val candidates = cards
            .filter {
                !it.primary.posterUrl.isNullOrBlank() ||
                    !(it.backdropUrl ?: tmdbBackdropsByTitleKey[it.titleKey] ?: tmdbBackdropsByTitleKey[it.seriesKey]).isNullOrBlank()
            }
            .ifEmpty { cards }
            .sortedWith(
                compareByDescending<HomeCardItem> { it.sourceCount }
                    .thenByDescending {
                        val bd = it.backdropUrl ?: tmdbBackdropsByTitleKey[it.titleKey] ?: tmdbBackdropsByTitleKey[it.seriesKey]
                        if (!bd.isNullOrBlank()) 2 else 0
                    }
                    .thenByDescending { it.primary.year ?: 0 }
                    .thenByDescending { it.mergedGenres.size },
            )

        // Usahakan keragaman provider agar hero tidak didominasi satu sumber saja.
        val picked = mutableListOf<HomeCardItem>()
        val usedProviders = mutableSetOf<String>()
        for (card in candidates) {
            if (picked.size >= limit) break
            if (card.primary.providerId !in usedProviders) {
                picked += card
                usedProviders += card.primary.providerId
            }
        }
        for (card in candidates) {
            if (picked.size >= limit) break
            if (card !in picked) picked += card
        }

        return picked.map { card ->
            val genreLine = card.mergedGenres.take(2).joinToString(" • ")
            val kindText = kindDisplayLabel(card.primary.kind, card.isDonghua)
            val metaParts = buildList {
                if (kindText.isNotBlank()) add(kindText)
                card.primary.year?.let { add(it.toString()) }
            }
            val bd = card.backdropUrl ?: tmdbBackdropsByTitleKey[card.titleKey] ?: tmdbBackdropsByTitleKey[card.seriesKey]
            HomeHeroSlide(
                card = card,
                genreLine = genreLine,
                metaLine = metaParts.joinToString(" • "),
                isTmdbBackdrop = !bd.isNullOrBlank(),
            )
        }
    }

    /** Ubah nama section mentah provider menjadi judul konten bebas nama provider, lalu merge jika bertabrakan. */
    internal fun sanitizeProviderSectionTitle(
        rawSection: String,
        providerName: String,
        cards: List<HomeCardItem>,
    ): String {
        var text = rawSection.trim()
        val toStrip = (knownProviderNames + providerName)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }

        for (brand in toStrip) {
            val pattern = Regex("(?i)\\b${Regex.escape(brand)}\\b")
            text = text.replace(pattern, " ")
        }
        text = text.replace(Regex("[\\s\\-—–:|/]+"), " ").trim(' ', '-', '—', '–', ':', '|', '/')

        val translated = when (text.lowercase()) {
            "", "main", "home", "beranda", "utama", "index", "all", "semua" -> null
            "latest", "latest update", "latest updates", "recent", "recent release", "recent updates", "new release" ->
                "Rilis Terbaru"
            "update", "update terbaru", "latest episode", "new episode", "episode terbaru" ->
                "Update Episode"
            "popular", "popular today", "most popular", "trending", "hot", "trending now" ->
                "Pilihan Populer"
            "ongoing", "on going", "on-going", "currently airing" ->
                "Masih Tayang"
            "completed", "complete", "finished", "tamat" ->
                "Seri Tamat"
            "movie", "movies", "film", "latest movie", "latest movies" ->
                "Film Pilihan"
            "series", "tv series", "serial" ->
                "Serial Pilihan"
            "donghua" -> "Donghua Pilihan"
            "anime" -> "Anime Pilihan"
            "recommendations", "recommended", "for you" -> "Rekomendasi"
            else -> text.split(' ').joinToString(" ") { w ->
                if (w.isEmpty()) w else w.replaceFirstChar { it.uppercaseChar() }
            }
        }
        if (translated != null) return translated

        // Fallback berbasis konten dari mayoritas isi rail, bukan nama provider.
        val dominantKind = cards
            .groupingBy { kindDisplayLabel(it.primary.kind, it.isDonghua) }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?: "Tontonan"
        return "$dominantKind Pilihan"
    }

    private fun buildProviderContentSections(
        baseRails: List<HomeRailData>,
        activeCardsByKey: Map<String, HomeCardItem>,
        yearsBySeriesKey: Map<String, Set<Int>>,
        existingTitles: MutableSet<String>,
    ): List<HomeSectionSpec> {
        val mergedByTitle = LinkedHashMap<String, Pair<String, MutableList<HomeCardItem>>>()
        val curationsLower = existingTitles.toSet()

        for ((idx, rail) in baseRails.withIndex()) {
            val cards = rail.items.mapNotNull { raw ->
                val parsed = HomeTitleNormalizer.parse(raw.name, raw.providerLang, rail.section)
                val key = homeCardKey(parsed.cleanTitle, raw.kind, raw.year, yearsBySeriesKey)
                activeCardsByKey[key]
            }.distinctBy { it.titleKey }

            if (cards.size < MIN_CURATED_ITEMS) continue

            var cleanTitle = sanitizeProviderSectionTitle(rail.section, rail.providerName, cards)
            val dominantKind = cards
                .groupingBy { kindDisplayLabel(it.primary.kind, it.isDonghua) }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key

            // Bila bertabrakan dengan rail kurasi atas (mis. "Rilis Terbaru" / "Episode Terbaru" / "Sedang Tayang"),
            // bedakan menurut jenis konten dominan jika belum disebut dalam judul.
            if (cleanTitle.lowercase() in curationsLower && dominantKind != null && dominantKind.lowercase() !in cleanTitle.lowercase()) {
                cleanTitle = "$cleanTitle $dominantKind"
            }

            // Jika masih bertabrakan dengan rail provider sebelumnya, gabungkan isinya agar tidak muncul dua rail berjudul kembar.
            val keyTitle = cleanTitle.lowercase()
            if (keyTitle in mergedByTitle) {
                val bucket = mergedByTitle.getValue(keyTitle).second
                for (c in cards) {
                    if (bucket.none { it.titleKey == c.titleKey }) {
                        bucket += c
                    }
                }
            } else {
                // Jika tetap tabrakan dengan kurasi meski sudah diberi jenis, skip agar tidak kembar di Beranda.
                if (keyTitle !in curationsLower) {
                    mergedByTitle[keyTitle] = cleanTitle to cards.toMutableList()
                    existingTitles += keyTitle
                } else {
                    val altTitle = "$cleanTitle ($dominantKind)"
                        .takeIf { dominantKind != null && "$cleanTitle ($dominantKind)".lowercase() !in curationsLower }
                    if (altTitle != null) {
                        val altKey = altTitle.lowercase()
                        val entry = mergedByTitle.getOrPut(altKey) { altTitle to mutableListOf() }
                        for (c in cards) {
                            if (entry.second.none { it.titleKey == c.titleKey }) entry.second += c
                        }
                    }
                }
            }
            @Suppress("UNUSED_EXPRESSION") idx
        }

        return mergedByTitle.entries.mapIndexed { i, (_, pair) ->
            val (title, items) = pair
            val ratio = if (title.contains("Episode", ignoreCase = true) && items.all { it.primary.kind != TitleKind.MOVIE }) {
                HomeCardRatio.LANDSCAPE_16X9
            } else {
                HomeCardRatio.PORTRAIT_2X3
            }
            HomeSectionSpec(
                id = "provider_$i",
                title = title,
                family = HomeFamily.PROVIDER,
                ratio = ratio,
                items = items.take(18),
            )
        }
    }

    private fun applyQuotas(candidates: List<HomeSectionSpec>): List<HomeSectionSpec> {
        val totalCounts = LinkedHashMap<String, Int>()
        val combinedCounts = LinkedHashMap<String, Int>()
        val genreCounts = LinkedHashMap<String, Int>()
        val kindCounts = LinkedHashMap<String, Int>()
        val providerCounts = LinkedHashMap<String, Int>()

        val result = mutableListOf<HomeSectionSpec>()
        for (section in candidates) {
            if (section.family == HomeFamily.PERSONAL) {
                result += section
                continue
            }

            val accepted = mutableListOf<HomeCardItem>()
            for (item in section.items) {
                val k = item.titleKey
                val total = totalCounts[k] ?: 0
                if (total >= QUOTA_TOTAL_CATALOG) continue

                val familyUsed = when (section.family) {
                    HomeFamily.COMBINED -> (combinedCounts[k] ?: 0) >= QUOTA_COMBINED
                    HomeFamily.GENRE -> (genreCounts[k] ?: 0) >= QUOTA_GENRE
                    HomeFamily.KIND -> (kindCounts[k] ?: 0) >= QUOTA_KIND
                    HomeFamily.PROVIDER -> (providerCounts[k] ?: 0) >= QUOTA_PROVIDER
                    HomeFamily.PERSONAL -> false
                }
                if (familyUsed) continue

                accepted += item
                val cap = when {
                    section.isTop10 -> TOP_10_EXACT_COUNT
                    section.id == "combined_latest_episodes" -> DEFAULT_RAIL_CAP
                    section.family == HomeFamily.COMBINED -> COMBINED_RAIL_CAP
                    else -> DEFAULT_RAIL_CAP
                }
                if (accepted.size >= cap) break
            }

            val meetsMinimum = if (section.isTop10) {
                accepted.size == TOP_10_EXACT_COUNT
            } else {
                val minReq = when (section.family) {
                    HomeFamily.KIND -> MIN_KIND_BESTSELLER_ITEMS
                    HomeFamily.GENRE -> MIN_GENRE_ITEMS
                    else -> MIN_CURATED_ITEMS
                }
                accepted.size >= minReq
            }
            if (!meetsMinimum) continue

            for (item in accepted) {
                val k = item.titleKey
                totalCounts[k] = (totalCounts[k] ?: 0) + 1
                when (section.family) {
                    HomeFamily.COMBINED -> combinedCounts[k] = (combinedCounts[k] ?: 0) + 1
                    HomeFamily.GENRE -> genreCounts[k] = (genreCounts[k] ?: 0) + 1
                    HomeFamily.KIND -> kindCounts[k] = (kindCounts[k] ?: 0) + 1
                    HomeFamily.PROVIDER -> providerCounts[k] = (providerCounts[k] ?: 0) + 1
                    HomeFamily.PERSONAL -> {}
                }
            }
            result += section.copy(items = accepted)
        }
        return result
    }
}

/**
 * Mengatur urutan tampil umpan bawaan "Semua" saja (jaminan Film/Serial di 8 section
 * pertama + maks 2 section dominan anime/donghua berturut-turut) tanpa mengubah isi,
 * gerbang, atau kuota; pasokan tanpa section Film/Serial membuat jaminan diam secara disengaja.
 */
object HomeBalance {
    const val WINDOW = 8
    const val MAX_ANIME_FAMILY_RUN = 2

    private val kindChips = listOf(
        HomeChipSelection.ANIME,
        HomeChipSelection.DONGHUA,
        HomeChipSelection.FILM,
        HomeChipSelection.SERIES,
        HomeChipSelection.DRAMA_ASIA,
        HomeChipSelection.CARTOON,
    )

    private val guaranteedKinds = listOf(
        HomeChipSelection.FILM,
        HomeChipSelection.SERIES,
    )

    private fun bucketCount(section: HomeSectionSpec, chip: HomeChipSelection): Int =
        section.items.count { HomeAssembler.chipMatches(it, chip) }

    fun dominantKind(section: HomeSectionSpec): HomeChipSelection? {
        val total = section.items.size
        if (total == 0) return null
        return kindChips.firstOrNull { chip -> bucketCount(section, chip) * 2 > total }
    }

    fun isAnimeFamilyDominant(section: HomeSectionSpec): Boolean {
        val total = section.items.size
        if (total == 0) return false
        val animeFamilyCount =
            bucketCount(section, HomeChipSelection.ANIME) +
                bucketCount(section, HomeChipSelection.DONGHUA)
        return animeFamilyCount * 2 > total
    }

    fun apply(sections: List<HomeSectionSpec>): List<HomeSectionSpec> {
        if (sections.size < 3) return sections

        // Kunci section PERSONAL di indeks asalnya; putar hanya sub-daftar non-PERSONAL.
        val work = sections.filterTo(mutableListOf()) { it.family != HomeFamily.PERSONAL }

        // 1. Jaminan jendela atas untuk Film lalu Serial; periksa ulang jendela setelah Film dipindah.
        for (targetKind in guaranteedKinds) {
            val windowLimit = minOf(WINDOW, work.size)
            val hasKindInWindow = (0 until windowLimit).any { dominantKind(work[it]) == targetKind }
            if (!hasKindInWindow) {
                val belowIdx = (windowLimit until work.size).firstOrNull { dominantKind(work[it]) == targetKind }
                if (belowIdx != null) {
                    val promoted = work.removeAt(belowIdx)
                    work.add(WINDOW - 1, promoted)
                }
            }
        }

        // 2. Batas deretan anime/donghua: sisipkan pemecah non-anime terdekat bila ada.
        var animeRun = 0
        var i = 0
        while (i < work.size) {
            if (isAnimeFamilyDominant(work[i])) {
                if (animeRun >= MAX_ANIME_FAMILY_RUN) {
                    val breakerIdx = (i + 1 until work.size).firstOrNull { !isAnimeFamilyDominant(work[it]) }
                    if (breakerIdx != null) {
                        val breaker = work.removeAt(breakerIdx)
                        work.add(i, breaker)
                        animeRun = 0
                        i++
                        continue
                    }
                }
                animeRun++
            } else {
                animeRun = 0
            }
            i++
        }

        // 3. Kembalikan daftar utuh dengan section PERSONAL tetap di indeks persisnya.
        val reordered = work.iterator()
        return sections.map { original ->
            if (original.family == HomeFamily.PERSONAL) original else reordered.next()
        }
    }
}
