package id.movio.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.data.AppSettings
import id.movio.app.data.CatalogReadiness
import id.movio.app.data.CatalogRuntime
import id.movio.app.data.GenreCategoryTile
import id.movio.app.data.HomeUi
import id.movio.app.data.SapuanLogic
import id.movio.app.data.SearchUi
import id.movio.app.data.TabStateStore
import id.movio.app.data.UserFacingError
import id.movio.app.player.PlayerSession
import id.movio.app.runtime.RuntimeRecovery
import id.movio.app.ui.components.movioTabContentClearance
import id.movio.app.ui.components.ArrowUpRightIcon
import id.movio.app.ui.components.ChevronRightIcon
import id.movio.app.ui.components.CloseIcon
import id.movio.app.ui.components.EmptyState
import id.movio.app.ui.components.GroupedTitleCard
import id.movio.app.ui.components.HistoryIcon
import id.movio.app.ui.components.MovioTabHeader
import id.movio.app.ui.components.PosterImage
import id.movio.app.ui.components.PosterMachineView
import id.movio.app.ui.components.PosterSkeleton
import id.movio.app.ui.components.SapuanPrimaryButton
import id.movio.app.ui.components.SearchIcon
import id.movio.app.ui.components.kindLabel
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioScrim
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilter
import id.movio.domain.CatalogFilterState
import id.movio.domain.GroupedTitle
import id.movio.domain.HomeAssembler
import id.movio.domain.HomeChipSelection
import id.movio.domain.HomeTitleNormalizer
import id.movio.domain.LoadDeadlines
import id.movio.domain.PosterMachine
import id.movio.domain.SourceTitle
import id.movio.domain.TitleGrouper
import id.movio.domain.TitleKind
import kotlinx.coroutines.CancellationException

private val categoryChipOptions = listOf(
    HomeChipSelection.ALL to "Semua",
    HomeChipSelection.ANIME to "Anime",
    HomeChipSelection.DONGHUA to "Donghua",
    HomeChipSelection.FILM to "Film",
    HomeChipSelection.SERIES to "Serial",
)

@Composable
fun CariScreen(
    filter: CatalogFilterState,
    onFilterChange: (CatalogFilterState) -> Unit,
    onOpenTitle: (GroupedTitle) -> Unit,
    onOpenProvider: () -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    var query by TabStateStore.searchQueryState
    val ui = TabStateStore.searchUiState.value
    var searchKey by TabStateStore.searchKeyState
    var selectedGenre by TabStateStore.searchSelectedGenreState
    var categoryChip by TabStateStore.searchCategoryChipState

    var history by remember { mutableStateOf(AppSettings.searchHistory(context)) }
    var searchFocused by remember { mutableStateOf(false) }

    val homeUi = TabStateStore.homeUiState.value
    val tmdbHints = TabStateStore.homeTmdbHintsState.value
    val recoveredTick by RuntimeRecovery.recoveredTick.collectAsState()

    val catalogItems: List<SourceTitle> = remember(homeUi, filter.showAdult) {
        val raw = when (homeUi) {
            is HomeUi.Ready -> homeUi.outcome.rails.flatMap { it.items }
            else -> emptyList()
        }
        raw.filter { filter.showAdult || !it.isAdult }
    }

    LaunchedEffect(Unit) {
        if (query.isEmpty() && ui is SearchUi.Idle && selectedGenre == null) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val scrollTopRequest by TabStateStore.searchScrollTopRequests.collectAsState()
    LaunchedEffect(scrollTopRequest) {
        if (scrollTopRequest > TabStateStore.searchScrollTopHandled) {
            TabStateStore.searchScrollTopHandled = scrollTopRequest
            if (ui is SearchUi.Ready || selectedGenre != null) {
                TabStateStore.searchGridState.animateScrollToItem(0)
            } else {
                TabStateStore.searchIdleListState.animateScrollToItem(0)
            }
        }
    }

    fun submitSearch(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            query = ""
            TabStateStore.searchUiState.value = SearchUi.Idle
            return
        }
        selectedGenre = null
        query = trimmed
        TabStateStore.servedSearchKey = -1
        searchKey += 1
        focusManager.clearFocus()
    }

    LaunchedEffect(searchKey, recoveredTick) {
        val currentQuery = query.trim()
        if (currentQuery.isEmpty() || searchKey == 0) {
            TabStateStore.searchUiState.value = SearchUi.Idle
            return@LaunchedEffect
        }
        if (TabStateStore.lastCompletedQuery == currentQuery &&
            TabStateStore.servedSearchKey == searchKey &&
            TabStateStore.searchUiState.value is SearchUi.Ready
        ) {
            return@LaunchedEffect
        }

        TabStateStore.searchUiState.value = SearchUi.Loading
        try {
            val outcome = CatalogReadiness.load(
                context = context,
                deadlineMs = LoadDeadlines.forSearch(),
                resultNotReady = {
                    CatalogReadiness.searchResultNotReady(
                        outcome = it,
                        seedAvailable = RuntimeRecovery.hasRegistryFiller,
                    )
                },
            ) {
                CatalogRuntime.repository(context).searchAll(currentQuery)
            }
            TabStateStore.lastCompletedQuery = currentQuery
            TabStateStore.servedSearchKey = searchKey
            TabStateStore.searchUiState.value = SearchUi.Ready(outcome)

            // Catat ke riwayat HANYA jika pencarian berhasil & ada hasil nyata.
            val filtered = CatalogFilter.visibleGroups(outcome.groups, filter)
            if (filtered.isNotEmpty()) {
                AppSettings.addSearchHistory(context, currentQuery)
                history = AppSettings.searchHistory(context)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RuntimeRecovery.requestRecovery(context)
            TabStateStore.searchUiState.value = SearchUi.Failed(
                UserFacingError.message(e, "Pencarian belum bisa dijalankan."),
            )
        }
    }

    val bottomClearance = movioTabContentClearance(hasMiniPlayer = PlayerSession.sessionTitle != null)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MovioColors.Bg),
    ) {
        MovioTabHeader(title = "Cari", onOpenSettings = onOpenSettings)

        // Bilah cari melingkar penuh sesuai specimen-cari.html.
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(MovioRadius.Chip))
                    .background(MovioColors.SurfaceRaised)
                    .border(
                        1.dp,
                        if (searchFocused) Color(0xFF3D3D49) else MovioColors.LineStrong,
                        RoundedCornerShape(MovioRadius.Chip),
                    )
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = SearchIcon,
                    contentDescription = null,
                    tint = if (searchFocused) MovioColors.TextValue else MovioColors.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Cari judul, anime, film, serial...",
                            style = MovioType.ActionLabel.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal),
                            color = MovioColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { next ->
                            query = next
                            if (next.isBlank()) {
                                TabStateStore.searchUiState.value = SearchUi.Idle
                            }
                        },
                        singleLine = true,
                        textStyle = MovioType.ActionLabel.copy(
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
                            color = MovioColors.TextPrimary,
                        ),
                        cursorBrush = SolidColor(MovioColors.TextPrimary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitSearch(query) }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onFocusChanged { searchFocused = it.isFocused },
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MovioColors.LineStrong)
                            .clickable {
                                query = ""
                                selectedGenre = null
                                TabStateStore.searchUiState.value = SearchUi.Idle
                                runCatching { focusRequester.requestFocus() }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = CloseIcon,
                            contentDescription = "Bersihkan pencarian",
                            tint = MovioColors.TextValue,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

        val showLiveSuggestions = query.isNotBlank() &&
            (ui is SearchUi.Idle || TabStateStore.lastCompletedQuery != query.trim())

        when {
            showLiveSuggestions -> {
                val suggestions = remember(query, history, catalogItems) {
                    SapuanLogic.buildSuggestions(query, history, catalogItems, limit = 6)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomClearance),
                ) {
                    items(suggestions, key = { it }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { submitSearch(item) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = SearchIcon,
                                contentDescription = null,
                                tint = MovioColors.TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = item,
                                style = MovioType.Body,
                                color = MovioColors.TextValue,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = ArrowUpRightIcon,
                                contentDescription = null,
                                tint = MovioColors.TextMuted,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    item(key = "see_all") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { submitSearch(query) }
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Lihat semua hasil untuk \"${query.trim()}\"",
                                style = MovioType.Label,
                                color = MovioColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = ChevronRightIcon,
                                contentDescription = null,
                                tint = MovioColors.TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            selectedGenre != null -> {
                val genreName = selectedGenre!!
                val tmdbGenresMap = remember(tmdbHints) { tmdbHints.mapValues { it.value.genres } }
                val matchingGroups = remember(catalogItems, genreName, categoryChip, tmdbGenresMap) {
                    val matched = catalogItems.filter { item ->
                        if (!HomeAssembler.matchesChip(item, categoryChip)) return@filter false
                        val clean = HomeTitleNormalizer.parse(item.name, item.providerLang).cleanTitle
                        val key = TitleGrouper.keyFor(clean, item.kind, item.year)
                        val itemGenres = item.genres + tmdbGenresMap[key].orEmpty()
                        itemGenres.any { it.equals(genreName, ignoreCase = true) } ||
                            HomeAssembler.kindDisplayLabel(item.kind, HomeAssembler.isDonghuaSource(item))
                                .equals(genreName, ignoreCase = true)
                    }
                    TitleGrouper.group(matched)
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = TabStateStore.searchGridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomClearance),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "genre_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$genreName • ${matchingGroups.size} hasil",
                                style = MovioType.Headline,
                                color = MovioColors.TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(MovioRadius.Chip))
                                    .background(MovioColors.SurfaceChip)
                                    .border(1.dp, MovioColors.LineStrong, RoundedCornerShape(MovioRadius.Chip))
                                    .clickable { selectedGenre = null }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(text = "Tutup", style = MovioType.Caption, color = MovioColors.TextPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = CloseIcon,
                                    contentDescription = "Tutup kategori",
                                    tint = MovioColors.TextPrimary,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                        }
                    }
                    items(matchingGroups, key = { "${it.primary.providerId}|${it.primary.url}" }) { group ->
                        GroupedTitleCard(
                            group = group,
                            onClick = { onOpenTitle(group) },
                        )
                    }
                    item(span = { GridItemSpan(maxLineSpan) }, key = "nav_pad") {
                        Spacer(modifier = Modifier.navigationBarsPadding())
                    }
                }
            }

            ui is SearchUi.Loading -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomClearance),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(9, key = { "skel_$it" }) {
                        PosterSkeleton()
                    }
                }
            }

            ui is SearchUi.Failed -> {
                EmptyState(
                    title = "Pencarian terhenti",
                    message = ui.reason,
                    actionLabel = "Coba Lagi",
                    onAction = { searchKey += 1 },
                )
            }

            ui is SearchUi.Ready -> {
                val readyOutcome = ui.outcome
                val filteredGroups = remember(readyOutcome.groups, filter, categoryChip) {
                    CatalogFilter.visibleGroups(readyOutcome.groups, filter).filter { group ->
                        categoryChip == HomeChipSelection.ALL ||
                            group.sources.any { HomeAssembler.matchesChip(it, categoryChip) }
                    }
                }
                if (readyOutcome.noProviders) {
                    EmptyState(
                        title = "Belum ada sumber terpasang",
                        message = "Aktifkan minimal satu sumber di tab Provider untuk mulai mencari.",
                        actionLabel = "Buka Provider",
                        onAction = onOpenProvider,
                    )
                } else if (filteredGroups.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MovioColors.SurfaceRaised)
                                .border(1.dp, MovioColors.LineStrong, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = SearchIcon,
                                contentDescription = null,
                                tint = MovioColors.TextMuted,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Tidak ada hasil untuk \"${query.trim()}\"",
                            style = MovioType.Headline,
                            color = MovioColors.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Periksa ejaannya, atau coba kata kunci lain — misalnya sebagian judul atau nama tokohnya. Kamu juga bisa menelusuri kategori tanpa mengetik.",
                            style = MovioType.BodySmall,
                            color = MovioColors.TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        SapuanPrimaryButton(
                            text = "Jelajahi Kategori",
                            onClick = {
                                query = ""
                                selectedGenre = null
                                TabStateStore.searchUiState.value = SearchUi.Idle
                                focusManager.clearFocus()
                            },
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Hapus pencarian",
                            style = MovioType.Label,
                            color = MovioColors.TextSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(MovioRadius.Chip))
                                .clickable {
                                    query = ""
                                    selectedGenre = null
                                    TabStateStore.searchUiState.value = SearchUi.Idle
                                    runCatching { focusRequester.requestFocus() }
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        state = TabStateStore.searchGridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomClearance),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "count") {
                            Text(
                                text = "${filteredGroups.size} hasil",
                                style = MovioType.HeroMeta,
                                color = MovioColors.TextValue,
                            )
                        }
                        items(filteredGroups, key = { "${it.primary.providerId}|${it.primary.url}" }) { group ->
                            GroupedTitleCard(
                                group = group,
                                onClick = { onOpenTitle(group) },
                            )
                        }
                        item(span = { GridItemSpan(maxLineSpan) }, key = "nav_pad") {
                            Spacer(modifier = Modifier.navigationBarsPadding())
                        }
                    }
                }
            }

            else -> {
                // Keadaan diam (idle): Terakhir Dicari + Jelajahi Kategori (ubin mozaik 3 poster).
                val tmdbGenresMap = remember(tmdbHints) { tmdbHints.mapValues { it.value.genres } }
                val rawGenreTiles = remember(catalogItems, tmdbGenresMap, categoryChip) {
                    val chipFiltered = catalogItems.filter { HomeAssembler.matchesChip(it, categoryChip) }
                    val fromGenres = SapuanLogic.buildGenreTiles(chipFiltered, tmdbGenresMap, kindFilter = null)
                    if (fromGenres.isNotEmpty()) {
                        fromGenres
                    } else {
                        // Jika provider belum mengisi genre sama sekali dan TMDB tidak aktif,
                        // bentuk mozaik 3 poster nyata dari kategori jenis yang tersedia di katalog.
                        val kindBuckets: Map<String, List<SourceTitle>> = chipFiltered
                            .groupBy { HomeAssembler.kindDisplayLabel(it.kind, HomeAssembler.isDonghuaSource(it)) }
                            .filterKeys { it.isNotBlank() }
                        kindBuckets.entries.mapIndexed { idx, entry ->
                            val label = entry.key
                            val list = entry.value
                            val posters = list.mapNotNull { it.posterUrl?.takeIf(String::isNotBlank) }.distinct().take(3)
                            val fallbacks = List(3) { slot ->
                                val c = list.getOrNull(slot % list.size)
                                val cleanTitle = c?.let { HomeTitleNormalizer.parse(it.name, it.providerLang).cleanTitle } ?: label
                                cleanTitle to (c?.year ?: slot)
                            }
                            GenreCategoryTile(
                                genre = label,
                                titleCount = list.distinctBy { HomeTitleNormalizer.parse(it.name, it.providerLang).cleanTitle }.size,
                                posterUrls = List(3) { slot -> posters.getOrNull(slot) },
                                gradientVariant = idx % 5,
                                posterFallbackTitles = fallbacks,
                            )
                        }
                    }
                }

                LazyColumn(
                    state = TabStateStore.searchIdleListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomClearance),
                ) {
                    if (history.isNotEmpty()) {
                        item(key = "history_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Terakhir Dicari",
                                    style = MovioType.TitleSection,
                                    color = MovioColors.TextPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "Hapus semua",
                                    style = MovioType.Caption,
                                    color = MovioColors.TextSecondary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(MovioRadius.Chip))
                                        .clickable {
                                            AppSettings.clearSearchHistory(context)
                                            history = emptyList()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        items(history, key = { "hist|$it" }) { h ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { submitSearch(h) }
                                    .padding(start = 16.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = HistoryIcon,
                                    contentDescription = null,
                                    tint = MovioColors.TextMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = h,
                                    style = MovioType.CardTitle,
                                    color = MovioColors.TextValue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            AppSettings.removeSearchHistory(context, h)
                                            history = AppSettings.searchHistory(context)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = CloseIcon,
                                        contentDescription = "Hapus riwayat $h",
                                        tint = MovioColors.TextMuted,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }

                    item(key = "explore_header") {
                        Text(
                            text = "Jelajahi Kategori",
                            style = MovioType.TitleSection,
                            color = MovioColors.TextPrimary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 10.dp),
                        )
                    }

                    item(key = "type_chips") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(categoryChipOptions, key = { it.first.name }) { (chip, label) ->
                                val selected = categoryChip == chip
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(MovioRadius.Chip))
                                        .background(if (selected) MovioColors.ActivePill else MovioColors.SurfaceRaised)
                                        .border(
                                            1.dp,
                                            if (selected) MovioColors.ActivePill else MovioColors.LineStrong,
                                            RoundedCornerShape(MovioRadius.Chip),
                                        )
                                        .clickable { categoryChip = chip }
                                        .padding(horizontal = 15.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = MovioType.Label,
                                        color = if (selected) MovioColors.OnActivePill else MovioColors.TextValue,
                                    )
                                }
                            }
                        }
                    }

                    if (rawGenreTiles.isEmpty()) {
                        item(key = "no_tiles") {
                            Text(
                                text = "Ubin kategori akan muncul begitu katalog Beranda selesai memuat daftar judul.",
                                style = MovioType.BodySmall,
                                color = MovioColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                            )
                        }
                    } else {
                        val rows = rawGenreTiles.chunked(2)
                        items(rows.size, key = { "row_$it" }) { rowIndex ->
                            val pair: List<GenreCategoryTile> = rows[rowIndex]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                GenreMosaicTile(
                                    tile = pair[0],
                                    onClick = { selectedGenre = pair[0].genre },
                                    modifier = Modifier.weight(1f),
                                )
                                if (pair.size > 1) {
                                    GenreMosaicTile(
                                        tile = pair[1],
                                        onClick = { selectedGenre = pair[1].genre },
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    item(key = "nav_pad") {
                        Spacer(modifier = Modifier.navigationBarsPadding())
                    }
                }
            }
        }
    }
}

@Composable
private fun GenreMosaicTile(
    tile: GenreCategoryTile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(MovioRadius.TileMosaic)
    val slotGradients = remember {
        listOf(
            Color(0xFF19283C) to Color(0xFF101924),
            Color(0xFF2E1E38) to Color(0xFF18111F),
            Color(0xFF1A332A) to Color(0xFF0E1D17),
            Color(0xFF34251C) to Color(0xFF1C140F),
            Color(0xFF242433) to Color(0xFF13131C),
        )
    }
    Box(
        modifier = modifier
            .height(84.dp)
            .clip(shape)
            .background(MovioColors.Surface)
            .border(1.dp, MovioColors.Line, shape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            tile.posterUrls.forEachIndexed { idx, posterUrl ->
                val pairColor = slotGradients[(tile.gradientVariant + idx) % slotGradients.size]
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Brush.verticalGradient(listOf(pairColor.first, pairColor.second))),
                ) {
                    if (!posterUrl.isNullOrBlank()) {
                        PosterImage(
                            title = "${tile.genre}-$idx",
                            posterUrl = posterUrl,
                            year = null,
                            showMachineText = false,
                            forceCrop = true,
                            cornerRadius = 0.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        val fallback = tile.posterFallbackTitles.getOrNull(idx)
                        PosterMachineView(
                            spec = PosterMachine.spec(
                                title = fallback?.first ?: tile.genre,
                                genre = tile.genre,
                                year = fallback?.second ?: idx,
                            ),
                            showText = false,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(MovioScrim.CategoryMosaic)),
        )
        Text(
            text = tile.genre,
            style = MovioType.ActionLabel,
            color = MovioColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}
