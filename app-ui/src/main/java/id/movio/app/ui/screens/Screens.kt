package id.movio.app.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.data.BootstrapRunner
import id.movio.app.data.CatalogReadiness
import id.movio.app.data.CatalogRuntime
import id.movio.app.data.CatalogSnapshotStore
import id.movio.app.data.EpisodeFrameStore
import id.movio.app.data.HomeUi
import id.movio.app.data.LibraryRuntime
import id.movio.app.data.TabStateStore
import id.movio.app.data.TmdbRepository
import id.movio.app.player.PlayerSession
import id.movio.app.runtime.RuntimeRecovery
import id.movio.app.ui.components.movioTabContentClearance
import id.movio.app.ui.components.ContinueWatchingCard
import id.movio.app.ui.components.EmptyState
import id.movio.app.ui.components.FilterSheet
import id.movio.app.ui.components.GenrePickerSheet
import id.movio.app.ui.components.HeroStage
import id.movio.app.ui.components.HomeBarFade
import id.movio.app.ui.components.HomeChipBar
import id.movio.app.ui.components.movioTopInsetPadding
import id.movio.app.ui.components.HomePortraitCard
import id.movio.app.ui.components.HomeSkeleton
import id.movio.app.ui.components.LandscapeEpisodeCard
import id.movio.app.ui.components.MovioTabHeader
import id.movio.app.ui.components.SapuanDialog
import id.movio.app.ui.components.Top10PosterCard
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilterState
import id.movio.domain.HistoryRow
import id.movio.domain.HomeAssembler
import id.movio.domain.HomeCardItem
import id.movio.domain.HomeCardRatio
import id.movio.domain.HomeChipSelection
import id.movio.domain.HomeSectionSpec
import id.movio.domain.HomeTitleNormalizer
import id.movio.domain.LibraryFormat
import id.movio.domain.LoadDeadlines
import id.movio.domain.RefreshPolicy
import id.movio.domain.RefreshTier
import id.movio.domain.ResumePolicy
import id.movio.domain.SourceTitle
import id.movio.domain.TitleGrouper
import id.movio.domain.TitleKind
import id.movio.domain.WatchlistEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BerandaScreen(
    filter: CatalogFilterState,
    onFilterChange: (CatalogFilterState) -> Unit,
    onOpenTitle: (SourceTitle) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProvider: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onPlayTitle: (SourceTitle) -> Unit = {},
    onContinueClick: (HistoryRow) -> Unit = {},
    onOpenProfile: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var reloadKey by remember { mutableIntStateOf(0) }
    var softRefreshing by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showGenreSheet by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<HistoryRow?>(null) }

    val ui = TabStateStore.homeUiState.value
    var selectedChip by TabStateStore.homeChipState
    var activeGenre by TabStateStore.homeActiveGenreState
    var tmdbHints by TabStateStore.homeTmdbHintsState
    var snapshotDiff by TabStateStore.homeSnapshotDiffState

    val bootstrapSettled by BootstrapRunner.settled.collectAsState()
    val recoveredTick by RuntimeRecovery.recoveredTick.collectAsState()
    val libVersion by LibraryRuntime.version.collectAsState()

    var continueRows by remember { mutableStateOf<List<HistoryRow>>(emptyList()) }
    var savedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(libVersion, filter.showAdult) {
        val (cw, saved) = LibraryRuntime.read(context) { repo ->
            repo.continueWatching(12) to repo.watchlist().map { it.titleKey }.toSet()
        }
        continueRows = cw.filter { it.kind != TitleKind.ADULT || filter.showAdult }
        savedKeys = saved
    }

    suspend fun performLoad(hard: Boolean) {
        if (hard) TabStateStore.homeUiState.value = HomeUi.Loading else softRefreshing = true
        try {
            // Pada pemasangan bersih, tunggu bootstrap daftar awal selesai dulu agar
            // layar tidak memancarkan keadaan kosong atau hanya 1 provider separuh jalan.
            if (!BootstrapRunner.settled.value) {
                BootstrapRunner.awaitSettled()
            }
            val outcome = CatalogReadiness.load(
                context = context,
                deadlineMs = LoadDeadlines.forHome(),
                resultNotReady = {
                    CatalogReadiness.homeResultNotReady(
                        outcome = it,
                        seedAvailable = RuntimeRecovery.hasRegistryFiller,
                        restoreSettled = RuntimeRecovery.registryRestoreSettled && BootstrapRunner.settled.value,
                    )
                },
            ) {
                CatalogRuntime.repository(context).loadHome()
            }
            val languages = runCatching {
                CatalogRuntime.repository(context).providersInfo()
                    .map { it.lang }.filter { it.isNotEmpty() }.distinct()
            }.getOrDefault(emptyList())

            val diff = withContext(Dispatchers.IO) {
                CatalogSnapshotStore.evaluateAndRecord(context, outcome.rails)
            }
            val cachedHints = withContext(Dispatchers.IO) {
                TmdbRepository.cachedCatalogHints(context)
            }
            snapshotDiff = diff
            tmdbHints = cachedHints
            TabStateStore.homeUiState.value = HomeUi.Ready(outcome, languages)
            TabStateStore.homeLoadedAtMs = SystemClock.elapsedRealtime()
            TabStateStore.homeAdultAtLoad = filter.showAdult

            // Pengayaan TMDB di latar: prioritaskan kandidat Hero lebih dulu agar hero segera
            // mendapat backdrop full-bleed, lalu lanjutkan batch katalog untuk genre & mozaik.
            val allSourceItems = outcome.rails.flatMap { it.items }
            if (TmdbRepository.isAvailable() && allSourceItems.isNotEmpty()) {
                val initialHeroItems = HomeAssembler.assemble(
                    rails = outcome.rails,
                    filter = filter,
                    chipSelection = selectedChip,
                    activeGenre = activeGenre,
                    tmdbBackdropsByTitleKey = cachedHints.mapNotNull { (k, v) ->
                        v.backdropUrl?.let { k to it }
                    }.toMap(),
                    tmdbPostersByTitleKey = cachedHints.mapNotNull { (k, v) ->
                        v.posterUrl?.let { k to it }
                    }.toMap(),
                    tmdbGenresByTitleKey = cachedHints.mapValues { it.value.genres },
                    tmdbVoteByTitleKey = cachedHints.mapNotNull { (k, v) ->
                        v.voteAverage?.let { k to it }
                    }.toMap(),
                    heroLimit = 3,
                ).heroSlides.map { it.card.primary }
                val orderedCatalog = (initialHeroItems + allSourceItems)
                scope.launch(Dispatchers.IO) {
                    if (initialHeroItems.isNotEmpty()) {
                        val heroHints = TmdbRepository.enrichCatalogBatch(
                            context = context,
                            items = initialHeroItems,
                            limit = 12,
                        )
                        withContext(Dispatchers.Main) {
                            tmdbHints = heroHints
                        }
                    }
                    val refreshedHints = TmdbRepository.enrichCatalogBatch(
                        context = context,
                        items = orderedCatalog,
                        limit = 48,
                    )
                    withContext(Dispatchers.Main) {
                        tmdbHints = refreshedHints
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (hard) {
                RuntimeRecovery.requestRecovery(context)
                TabStateStore.homeUiState.value = HomeUi.Failed(
                    id.movio.app.data.UserFacingError.message(e, "Katalog belum bisa dimuat."),
                )
            }
        } finally {
            if (!hard) softRefreshing = false
        }
    }

    LaunchedEffect(reloadKey, recoveredTick, bootstrapSettled) {
        if (!bootstrapSettled) {
            TabStateStore.homeUiState.value = HomeUi.Loading
            return@LaunchedEffect
        }
        val currentUi = TabStateStore.homeUiState.value
        val force = reloadKey > 0
        when {
            force -> performLoad(hard = true)
            currentUi !is HomeUi.Ready -> performLoad(hard = true)
            currentUi.outcome.noProviders || currentUi.outcome.rails.isEmpty() -> performLoad(hard = true)
            TabStateStore.homeAdultAtLoad != null && TabStateStore.homeAdultAtLoad != filter.showAdult -> performLoad(hard = true)
            RefreshPolicy.onScreenReturn(
                hasContent = true,
                ageMs = SystemClock.elapsedRealtime() - TabStateStore.homeLoadedAtMs,
            ) == RefreshTier.SOFT -> performLoad(hard = false)
        }
    }

    val scrollTopRequest by TabStateStore.homeScrollTopRequests.collectAsState()
    LaunchedEffect(scrollTopRequest) {
        if (scrollTopRequest > TabStateStore.homeScrollTopHandled) {
            TabStateStore.homeScrollTopHandled = scrollTopRequest
            TabStateStore.homeListState.animateScrollToItem(0)
        }
    }

    when (ui) {
        HomeUi.Loading -> {
            Box(modifier = Modifier.fillMaxSize().background(MovioColors.Bg)) {
                HomeSkeleton()
                MovioTabHeader(title = "Beranda", onOpenSettings = onOpenSettings, backgroundColor = Color.Transparent)
            }
        }
        is HomeUi.Failed -> {
            Box(modifier = Modifier.fillMaxSize().background(MovioColors.Bg)) {
                EmptyState(
                    title = "Katalog belum termuat",
                    message = ui.reason,
                    actionLabel = "Coba Lagi",
                    onAction = { reloadKey += 1 },
                )
                MovioTabHeader(title = "Beranda", onOpenSettings = onOpenSettings, backgroundColor = MovioColors.Bg)
            }
        }
        is HomeUi.Ready -> {
            val outcome = ui.outcome
            val backdropMap = remember(tmdbHints) {
                tmdbHints.mapNotNull { (k, v) -> v.backdropUrl?.let { k to it } }.toMap()
            }
            val posterMap = remember(tmdbHints) {
                tmdbHints.mapNotNull { (k, v) -> v.posterUrl?.let { k to it } }.toMap()
            }
            val genreMap = remember(tmdbHints) {
                tmdbHints.mapValues { it.value.genres }
            }
            val voteMap = remember(tmdbHints) {
                tmdbHints.mapNotNull { (k, v) -> v.voteAverage?.let { k to it } }.toMap()
            }

            val assembled = remember(
                outcome.rails,
                filter,
                selectedChip,
                activeGenre,
                snapshotDiff,
                backdropMap,
                posterMap,
                genreMap,
                voteMap,
            ) {
                HomeAssembler.assemble(
                    rails = outcome.rails,
                    filter = filter,
                    chipSelection = selectedChip,
                    activeGenre = activeGenre,
                    hasPreviousSnapshot = snapshotDiff.hasPreviousSnapshot,
                    firstSeenKeys = snapshotDiff.firstSeenKeys,
                    tmdbBackdropsByTitleKey = backdropMap,
                    tmdbPostersByTitleKey = posterMap,
                    tmdbGenresByTitleKey = genreMap,
                    tmdbVoteByTitleKey = voteMap,
                    heroLimit = 3,
                )
            }

            val availableChips = remember(assembled.kindCounts) {
                buildList {
                    add(HomeChipSelection.ALL to "Semua")
                    val order = listOf(
                        HomeChipSelection.ANIME to "Anime",
                        HomeChipSelection.DONGHUA to "Donghua",
                        HomeChipSelection.FILM to "Film",
                        HomeChipSelection.SERIES to "Serial",
                    )
                    for ((chip, label) in order) {
                        if ((assembled.kindCounts[chip] ?: 0) > 0) {
                            add(chip to label)
                        }
                    }
                }
            }
            val filterProviders = remember(outcome.rails) {
                outcome.rails
                    .map { it.providerId to it.providerName }
                    .distinctBy { it.first }
                    .sortedBy { it.second.lowercase() }
            }
            val hasMoreFilter = filter.kind != null || filter.language != null || filter.hiddenHomeProviderIds.isNotEmpty()

            val listState = TabStateStore.homeListState
            val heroThresholdPx = with(LocalDensity.current) { 360.dp.toPx() }
            val hasHeroSlides = assembled.heroSlides.isNotEmpty()
            // Alpha latar bar atas digerakkan fraksi gulir hero lewat
            // derivedStateOf: hanya pembaca latar yang berkomposisi ulang
            // saat nilainya berubah, bukan seluruh Beranda. Tanpa slide
            // hero, bar padat sejak awal karena tidak ada seni di bawahnya.
            val heroBarAlpha by remember(hasHeroSlides) {
                derivedStateOf {
                    if (!hasHeroSlides) {
                        1f
                    } else {
                        HomeBarFade.alpha(
                            firstVisibleItemIndex = listState.firstVisibleItemIndex,
                            firstVisibleItemScrollOffsetPx = listState.firstVisibleItemScrollOffset,
                            thresholdPx = heroThresholdPx,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MovioColors.Bg),
            ) {
                if (outcome.noProviders) {
                    MovioTabHeader(title = "Beranda", onOpenSettings = onOpenSettings, backgroundColor = MovioColors.Bg)
                    EmptyState(
                        title = "Belum ada sumber tontonan",
                        message = "Daftar sumber awal belum tersedia. Tambahkan sumber melalui tab Provider untuk mulai menjelajah.",
                        actionLabel = "Buka Provider",
                        onAction = onOpenProvider,
                    )
                } else {
                    val bottomClearance = movioTabContentClearance(hasMiniPlayer = PlayerSession.sessionTitle != null)

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomClearance),
                    ) {
                        if (assembled.heroSlides.isNotEmpty()) {
                            item(key = "hero_stage") {
                                HeroStage(
                                    slides = assembled.heroSlides,
                                    isSaved = { key -> key in savedKeys },
                                    onPlaySlide = { slide -> onPlayTitle(slide.card.primary) },
                                    onToggleSaveSlide = { slide ->
                                        val card = slide.card
                                        val already = card.titleKey in savedKeys
                                        scope.launch {
                                            LibraryRuntime.read(context) { repo ->
                                                if (already) {
                                                    repo.removeFromWatchlist(card.titleKey)
                                                } else {
                                                    repo.addToWatchlist(
                                                        WatchlistEntry(
                                                            titleKey = card.titleKey,
                                                            titleName = card.cleanTitle,
                                                            kind = card.primary.kind,
                                                            year = card.primary.year,
                                                            posterUrl = card.primary.posterUrl,
                                                            providerId = card.primary.providerId,
                                                            titleUrl = card.primary.url,
                                                            addedSeq = System.currentTimeMillis(),
                                                        ),
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onOpenDetailSlide = { slide -> onOpenTitle(slide.card.primary) },
                                )
                            }
                        } else {
                            item(key = "empty_hero_spacer") {
                                // Tanpa slide hero pun bar chip tetap tinggal
                                // di bar lengket atas, jadi daftar hanya butuh
                                // ruang kosong setinggi bar itu (header 56dp +
                                // bar chip 44dp + garis pemisah 1dp, di bawah
                                // inset status bar) supaya isi pertama tidak
                                // tertutup bar.
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .movioTopInsetPadding(),
                                ) {
                                    Spacer(modifier = Modifier.height(101.dp))
                                }
                            }
                        }

                        if (outcome.failures.isNotEmpty()) {
                            item(key = "partial_failures") {
                                PartialSourceNotice(
                                    failuresCount = outcome.failures.size,
                                    onRetry = {
                                        CatalogSnapshotStore.resetSessionCache()
                                        reloadKey += 1
                                    },
                                )
                            }
                        }

                        if (continueRows.isNotEmpty() && selectedChip == HomeChipSelection.ALL && activeGenre == null) {
                            item(key = "personal_continue") {
                                ContinueWatchingSection(
                                    rows = continueRows,
                                    onClick = onContinueClick,
                                    onLongClick = { row -> deleteCandidate = row },
                                )
                            }
                        }

                        if (assembled.sections.isEmpty()) {
                            item(key = "filtered_empty") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 48.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = "Tidak ada tontonan di kategori ini",
                                        style = MovioType.Headline,
                                        color = MovioColors.TextPrimary,
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Coba pilih kategori lain atau atur ulang penyaring bahasa.",
                                        style = MovioType.BodySmall,
                                        color = MovioColors.TextSecondary,
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = assembled.sections,
                                key = { _, sec -> sec.id },
                            ) { _, section ->
                                HomeSectionShelf(
                                    section = section,
                                    onOpenCard = { card ->
                                        if (section.ratio == HomeCardRatio.LANDSCAPE_16X9) {
                                            onPlayTitle(card.primary)
                                        } else {
                                            onOpenTitle(card.primary)
                                        }
                                    },
                                )
                            }
                        }

                        item(key = "nav_pad") {
                            Spacer(modifier = Modifier.navigationBarsPadding())
                        }
                    }

                    // Bar atas Beranda yang satu-satunya: header dan bar chip
                    // adalah satu permukaan lengket yang selalu ada. Latarnya
                    // memudar bertahap mengikuti gulir hero (transparan di
                    // puncak, padat penuh di ambang gulir) lewat heroBarAlpha,
                    // jadi tidak ada bar kedua di dalam hero dan tidak ada
                    // pertukaran latar seketika.
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .background(MovioColors.Bg.copy(alpha = heroBarAlpha)),
                    ) {
                        MovioTabHeader(
                            title = "Beranda",
                            onOpenSettings = onOpenSettings,
                            backgroundColor = Color.Transparent,
                        )
                        HomeChipBar(
                            selectedChip = selectedChip,
                            availableChips = availableChips,
                            activeGenre = activeGenre,
                            hasMoreFilter = hasMoreFilter,
                            onSelectChip = { chip ->
                                selectedChip = chip
                                activeGenre = null
                                if (filter.kind != null) {
                                    onFilterChange(filter.copy(kind = null))
                                }
                            },
                            onOpenGenrePicker = { showGenreSheet = true },
                            onClearGenre = { activeGenre = null },
                            onOpenFilterSheet = { showFilterSheet = true },
                            transparentSurface = true,
                        )
                        HorizontalDivider(color = HomeBarFade.dividerColor(MovioColors.Line, heroBarAlpha))
                    }
                }
            }

            if (showFilterSheet) {
                FilterSheet(
                    current = filter,
                    languages = assembled.availableLanguages,
                    providers = filterProviders,
                    selectedChip = selectedChip,
                    onDismiss = { showFilterSheet = false },
                    onApply = { updated, updatedChip ->
                        onFilterChange(updated)
                        selectedChip = updatedChip
                    },
                )
            }

            if (showGenreSheet) {
                GenrePickerSheet(
                    genres = assembled.availableGenres,
                    activeGenre = activeGenre,
                    onSelect = { chosen -> activeGenre = chosen },
                    onDismiss = { showGenreSheet = false },
                )
            }

            deleteCandidate?.let { row ->
                SapuanDialog(
                    onDismissRequest = { deleteCandidate = null },
                    title = "Hapus dari Lanjutkan Menonton?",
                    bodyText = "Kemajuan tonton untuk ${HomeTitleNormalizer.parse(row.titleName).cleanTitle} akan dihapus dari daftar ini.",
                    confirmLabel = "Hapus",
                    isDestructive = true,
                    onConfirm = {
                        val target = row
                        deleteCandidate = null
                        scope.launch {
                            LibraryRuntime.read(context) { it.deleteHistoryTitle(target.titleKey) }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingSection(
    rows: List<HistoryRow>,
    onClick: (HistoryRow) -> Unit,
    onLongClick: (HistoryRow) -> Unit,
) {
    val context = LocalContext.current
    Column(modifier = Modifier.padding(top = 24.dp)) {
        Text(
            text = "Lanjutkan Menonton",
            style = MovioType.TitleSection,
            color = MovioColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(modifier = Modifier.height(11.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(MovioSpacing.RailGap),
        ) {
            items(rows, key = { "${it.titleKey}|${it.episodeIndex}" }) { row ->
                val clean = HomeTitleNormalizer.parse(row.titleName).cleanTitle
                val epNum = row.episodeNumber ?: (row.episodeIndex + 1).takeIf { row.kind != TitleKind.MOVIE }
                val progress = if (row.durationMs > 0L) {
                    (row.positionMs.toFloat() / row.durationMs.toFloat()).coerceIn(0.03f, 0.99f)
                } else {
                    0.15f
                }
                val remText = if (row.durationMs > row.positionMs) {
                    val minsLeft = ((row.durationMs - row.positionMs) / 60_000L).coerceAtLeast(1)
                    "Sisa $minsLeft mnt"
                } else {
                    LibraryFormat.clock(row.positionMs)
                }
                val stateLine = if (epNum != null && row.kind != TitleKind.MOVIE) {
                    "Ep. $epNum • $remText"
                } else {
                    remText
                }
                val framePath = remember(row.titleKey, epNum, row.episodeIndex) {
                    EpisodeFrameStore.framePathFor(context, row.titleKey, epNum, row.episodeIndex)
                }
                ContinueWatchingCard(
                    title = clean,
                    stateText = stateLine,
                    posterUrl = row.posterUrl,
                    localFramePath = framePath,
                    year = row.year,
                    progressFraction = progress,
                    episodeBadge = epNum?.let { "Ep. $it" },
                    onClick = { onClick(row) },
                    onLongClick = { onLongClick(row) },
                )
            }
        }
    }
}

@Composable
private fun HomeSectionShelf(
    section: HomeSectionSpec,
    onOpenCard: (HomeCardItem) -> Unit,
) {
    Column(modifier = Modifier.padding(top = 26.dp)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = section.title,
                style = MovioType.TitleSection,
                color = MovioColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sectionSub = section.subtitle
            if (!sectionSub.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = sectionSub,
                    style = MovioType.SectionSub,
                    color = MovioColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.height(11.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(if (section.isTop10) 14.dp else MovioSpacing.RailGap),
        ) {
            when {
                section.isTop10 -> {
                    itemsIndexed(section.items, key = { _, c -> "top10|${c.titleKey}" }) { idx, card ->
                        Top10PosterCard(
                            rank = idx + 1,
                            card = card,
                            onClick = { onOpenCard(card) },
                        )
                    }
                }
                section.ratio == HomeCardRatio.LANDSCAPE_16X9 -> {
                    items(section.items, key = { "${section.id}|${it.titleKey}" }) { card ->
                        LandscapeEpisodeCard(
                            card = card,
                            onClick = { onOpenCard(card) },
                        )
                    }
                }
                else -> {
                    items(section.items, key = { "${section.id}|${it.titleKey}" }) { card ->
                        HomePortraitCard(
                            card = card,
                            onClick = { onOpenCard(card) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PartialSourceNotice(
    failuresCount: Int,
    onRetry: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .clip(RoundedCornerShape(MovioRadius.Card))
            .background(MovioColors.SurfaceRaised)
            .border(1.dp, MovioColors.LineStrong, RoundedCornerShape(MovioRadius.Card))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$failuresCount sumber sedang tidak menjawab. Katalog lain tetap tampil.",
            style = MovioType.Caption,
            color = MovioColors.TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Muat ulang",
            style = MovioType.Label,
            color = MovioColors.TextPrimary,
            modifier = Modifier
                .clip(RoundedCornerShape(MovioRadius.Chip))
                .background(MovioColors.SurfaceChip)
                .clickable(onClick = onRetry)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
