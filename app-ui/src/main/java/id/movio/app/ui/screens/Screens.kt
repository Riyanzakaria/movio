package id.movio.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.data.AppSettings
import id.movio.app.data.CatalogReadiness
import id.movio.app.data.CatalogRuntime
import id.movio.app.data.UserFacingError
import id.movio.app.data.HomeOutcome
import id.movio.app.data.SearchOutcome
import id.movio.app.runtime.RuntimeRecovery
import id.movio.app.runtime.RuntimeState
import id.movio.app.runtime.RuntimeStatus
import id.movio.app.ui.components.AlertIcon
import id.movio.app.ui.components.BackdropHero
import id.movio.app.ui.components.CheckCircleIcon
import id.movio.app.ui.components.CloseIcon
import id.movio.app.ui.components.EmptyState
import id.movio.app.ui.components.FilterSheet
import id.movio.app.ui.components.GroupedTitleCard
import id.movio.app.ui.components.HistoryIcon
import id.movio.app.ui.components.HomeSkeleton
import id.movio.app.R
import id.movio.app.ui.components.PosterImage
import id.movio.app.ui.components.PosterSkeleton
import id.movio.app.ui.components.RefreshIcon
import id.movio.app.ui.components.SearchIcon
import id.movio.app.ui.components.TitleCard
import id.movio.app.ui.components.TuneIcon
import id.movio.app.ui.components.kindLabel
import id.movio.app.ui.components.languageLabel
import id.movio.app.ui.components.movioEntrance
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilter
import id.movio.domain.CatalogFilterState
import id.movio.domain.GroupedTitle
import id.movio.domain.LoadDeadlines
import id.movio.domain.HomeRailData
import id.movio.domain.PosterMachine
import id.movio.domain.SourceTitle
import id.movio.domain.TitleKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tombol ikon lingkaran di bar atas (permukaan terangkat, target 40dp visual). */
@Composable
private fun CircleIconButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MovioColors.SurfaceRaised),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Chip filter sejajar: pilihan langsung diterapkan, tanpa sheet. */
@Composable
private fun MovioFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = label, style = MovioType.Label, maxLines = 1) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MovioColors.Accent,
            selectedLabelColor = MovioColors.OnAccent,
            containerColor = MovioColors.SurfaceRaised,
            labelColor = MovioColors.TextPrimary,
        ),
        border = null,
    )
}

private sealed interface HomeUi {
    data object Loading : HomeUi
    data class Ready(val outcome: HomeOutcome, val languages: List<String>) : HomeUi
    data class Failed(val reason: String) : HomeUi
}

/**
 * Beranda: hero sinematik + grup chip filter sejajar + rel per provider
 * dari getMainPage() provider yang terpasang. Keadaan mengikuti peta
 * keadaan: memuat, terisi, sebagian, kosong terbimbing, kosong karena
 * filter, dan galat total.
 */
@Composable
fun BerandaScreen(
    filter: CatalogFilterState,
    onFilterChange: (CatalogFilterState) -> Unit,
    onOpenTitle: (SourceTitle) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProvider: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onPlayTitle: (SourceTitle) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loadKey by remember { mutableIntStateOf(0) }
    var ui by remember { mutableStateOf<HomeUi>(HomeUi.Loading) }

    LaunchedEffect(loadKey) {
        ui = HomeUi.Loading
        ui = try {
            val outcome = CatalogReadiness.load(
                context = context,
                deadlineMs = LoadDeadlines.forHome(),
                resultNotReady = {
                    CatalogReadiness.homeResultNotReady(it, RuntimeRecovery.hasSeedFiller)
                },
            ) {
                CatalogRuntime.repository(context).loadHome()
            }
            val languages = try {
                CatalogRuntime.repository(context).providersInfo()
                    .map { it.lang }.filter { it.isNotEmpty() }.distinct()
            } catch (e: Exception) {
                emptyList()
            }
            HomeUi.Ready(outcome, languages)
        } catch (e: CancellationException) {
            // Pembatalan (layar ditinggalkan, muatan dimulai ulang oleh
            // pemulihan) bukan kegagalan — jangan pernah jadi keadaan
            // gagal di layar.
            throw e
        } catch (e: Exception) {
            // Kegagalan muatan adalah kabar kesehatan runtime juga: minta
            // penjaga memulihkan, supaya layar ini bisa sembuh sendiri
            // lewat recoveredTick tanpa menunggu ketukan pengguna.
            RuntimeRecovery.requestRecovery(context)
            HomeUi.Failed(UserFacingError.message(e, "Katalog belum bisa dimuat."))
        }
    }

    // Runtime yang dipulihkan (di latar, atau saat aplikasi di depan oleh
    // penjaga berkala) memuat ulang katalog bila layar ini sedang gagal
    // atau kosong. Keadaan memuat TIDAK dimuat ulang dari sini: muatan yang
    // sedang berjalan sudah menunggu kesiapan runtime lewat gerbangnya
    // sendiri, dan memulai ulangnya dari tick hanya akan mengulang jendela
    // tunggu dari nol — pada runtime yang dicegah naik, layar gagal yang
    // jujur tidak akan pernah tiba. Katalog yang sehat tidak berkedip.
    val recoveredTick by RuntimeRecovery.recoveredTick.collectAsState()
    LaunchedEffect(recoveredTick) {
        if (recoveredTick == 0) return@LaunchedEffect
        val s = ui
        val needsReload = when (s) {
            is HomeUi.Failed -> true
            is HomeUi.Ready -> s.outcome.noProviders || s.outcome.rails.isEmpty()
            HomeUi.Loading -> false
        }
        if (needsReload) loadKey++
    }

    // Coba lagi di sini bukan sekadar membaca ulang: ia meminta penjaga
    // runtime membangun ulang sambungan lebih dulu, baru katalog dibaca.
    val retryLoad: () -> Unit = {
        scope.launch {
            RuntimeRecovery.ensure(context)
            loadKey++
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MovioSpacing.ScreenPadding, vertical = MovioSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.movio_lockup),
                contentDescription = "Movio",
                modifier = Modifier.height(30.dp),
            )
            Spacer(modifier = Modifier.weight(1f))
            CircleIconButton(icon = SearchIcon, label = "Cari", onClick = onOpenSearch)
            Spacer(modifier = Modifier.width(MovioSpacing.Sm))
            CircleIconButton(icon = TuneIcon, label = "Pengaturan", onClick = onOpenSettings)
        }

        when (val s = ui) {
            HomeUi.Loading -> HomeSkeleton()
            is HomeUi.Failed -> CatalogError(
                message = s.reason,
                onRetry = retryLoad,
                onOpenProvider = onOpenProvider,
            )
            is HomeUi.Ready -> {
                val outcome = s.outcome
                when {
                    outcome.noProviders -> EmptyState(
                        title = "Belum ada sumber tontonan",
                        message = "Katalog diisi oleh provider yang terpasang, dan saat ini belum ada provider yang terpasang. Keadaan provider bisa diperiksa di sudut Provider.",
                        actionLabel = "Periksa Provider",
                        onAction = onOpenProvider,
                    )
                    outcome.rails.isEmpty() && outcome.failures.isNotEmpty() -> CatalogError(
                        message = "Semua sumber gagal menjawab. Periksa sambunganmu, lalu coba lagi.",
                        onRetry = retryLoad,
                        onOpenProvider = onOpenProvider,
                    )
                    outcome.rails.isEmpty() -> EmptyState(
                        title = "Katalog masih kosong",
                        message = "Provider yang terpasang belum mengembalikan judul apa pun saat ini.",
                        actionLabel = "Coba lagi",
                        onAction = retryLoad,
                    )
                    else -> {
                        val visibleRails = outcome.rails.mapNotNull { rail ->
                            val items = CatalogFilter.visibleItems(rail.items, filter)
                            if (items.isEmpty()) null else rail.copy(items = items)
                        }
                        if (visibleRails.isEmpty()) {
                            EmptyState(
                                title = "Tidak ada judul untuk filter ini",
                                message = "Coba longgarkan filternya — judul dari sumbermu mungkin memakai jenis atau bahasa lain.",
                                actionLabel = "Reset filter",
                                onAction = { onFilterChange(filter.copy(kind = null, language = null)) },
                            )
                        } else {
                            HomeContent(
                                rails = visibleRails,
                                failures = outcome.failures.map { it.providerName },
                                filter = filter,
                                languages = s.languages,
                                onFilterChange = onFilterChange,
                                onOpenTitle = onOpenTitle,
                                onPlayTitle = onPlayTitle,
                                onRetry = retryLoad,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeContent(
    rails: List<HomeRailData>,
    failures: List<String>,
    filter: CatalogFilterState,
    languages: List<String>,
    onFilterChange: (CatalogFilterState) -> Unit,
    onOpenTitle: (SourceTitle) -> Unit,
    onPlayTitle: (SourceTitle) -> Unit,
    onRetry: () -> Unit,
) {
    val hero = rails.first().items.first()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = MovioSpacing.Xxl),
    ) {
        item {
            BackdropHero(
                item = hero,
                onPlay = { onPlayTitle(hero) },
                onDetail = { onOpenTitle(hero) },
            )
        }
        item {
            HomeFilterChips(
                filter = filter,
                languages = languages,
                onFilterChange = onFilterChange,
            )
        }
        itemsIndexed(rails) { railIndex, rail ->
            // Bentuk kartu mengikuti isi rel: begitu satu gambar rel ini
            // terbukti lanskap (cuplikan episode/video), seluruh rel
            // beralih ke kartu lanskap 16:9 — gambar memenuhi bingkai,
            // bukan pita tipis mengambang di kartu potret.
            var landscapeRail by remember(rail.providerId, rail.section) { mutableStateOf(false) }
            Column(modifier = Modifier.padding(top = MovioSpacing.Xxl)) {
                Column(modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding)) {
                    Text(
                        text = rail.section,
                        style = MovioType.Headline,
                        color = MovioColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "dari ${rail.providerName}",
                        style = MovioType.Caption,
                        color = MovioColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(MovioSpacing.Md))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = MovioSpacing.ScreenPadding),
                    horizontalArrangement = Arrangement.spacedBy(MovioSpacing.RailGap),
                ) {
                    itemsIndexed(rail.items) { index, item ->
                        TitleCard(
                            item = item,
                            onClick = { onOpenTitle(item) },
                            modifier = Modifier
                                .width(if (landscapeRail) 216.dp else 124.dp)
                                .movioEntrance(index),
                            landscape = landscapeRail,
                            onPosterRatio = { ratio ->
                                if (ratio > 1.15f && !landscapeRail) landscapeRail = true
                            },
                        )
                    }
                }
            }
        }
        if (failures.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(MovioSpacing.ScreenPadding)) {
                    Text(
                        text = "Sebagian sumber tidak menjawab: ${failures.joinToString(", ")}. " +
                            "Katalog tetap tampil dari sumber lain.",
                        style = MovioType.BodySmall,
                        color = MovioColors.TextSecondary,
                    )
                    TextButton(onClick = onRetry) {
                        Text(text = "Coba lagi", style = MovioType.Label, color = MovioColors.Accent)
                    }
                }
            }
        }
    }
}

/** Grup chip sejajar Beranda: BAHASA dari bahasa provider nyata, JENIS dari TitleKind. */
@Composable
private fun HomeFilterChips(
    filter: CatalogFilterState,
    languages: List<String>,
    onFilterChange: (CatalogFilterState) -> Unit,
) {
    val kinds: List<Pair<TitleKind?, String>> = listOf(
        null to "Semua",
        TitleKind.MOVIE to kindLabel(TitleKind.MOVIE),
        TitleKind.SERIES to kindLabel(TitleKind.SERIES),
        TitleKind.ANIME to kindLabel(TitleKind.ANIME),
        TitleKind.ASIAN_DRAMA to kindLabel(TitleKind.ASIAN_DRAMA),
        TitleKind.LIVE to kindLabel(TitleKind.LIVE),
        TitleKind.CARTOON to kindLabel(TitleKind.CARTOON),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MovioSpacing.ScreenPadding)
            .padding(top = MovioSpacing.Xl),
    ) {
        if (languages.isNotEmpty()) {
            Text(text = "BAHASA", style = MovioType.Label, color = MovioColors.TextSecondary)
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MovioSpacing.Sm)) {
                MovioFilterChip(
                    label = "Semua",
                    selected = filter.language == null,
                    onClick = { onFilterChange(filter.copy(language = null)) },
                )
                for (code in languages) {
                    MovioFilterChip(
                        label = languageLabel(code),
                        selected = filter.language == code,
                        onClick = { onFilterChange(filter.copy(language = code)) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
        }
        Text(text = "JENIS", style = MovioType.Label, color = MovioColors.TextSecondary)
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MovioSpacing.Sm)) {
            for ((value, label) in kinds) {
                MovioFilterChip(
                    label = label,
                    selected = filter.kind == value,
                    onClick = { onFilterChange(filter.copy(kind = value)) },
                )
            }
        }
    }
}

@Composable
private fun CatalogError(message: String, onRetry: () -> Unit, onOpenProvider: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(MovioSpacing.ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Katalog belum bisa dimuat", style = MovioType.Headline, color = MovioColors.TextPrimary)
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        Text(text = message, style = MovioType.Body, color = MovioColors.TextSecondary)
        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(
                containerColor = MovioColors.Accent,
                contentColor = MovioColors.OnAccent,
            ),
        ) {
            Text(text = "Coba lagi", style = MovioType.Label)
        }
        TextButton(onClick = onOpenProvider) {
            Text(text = "Periksa Provider", style = MovioType.Label, color = MovioColors.TextSecondary)
        }
    }
}

private sealed interface SearchUi {
    data object Idle : SearchUi
    data object Loading : SearchUi
    data class Ready(val outcome: SearchOutcome) : SearchUi
    data class Failed(val reason: String) : SearchUi
}

/**
 * Cari: satu pintu lintas semua provider. Hasil judul yang sama dari banyak
 * sumber digabung menjadi satu kartu; daftar sumbernya hidup di Detail.
 * Keadaan awal menampilkan riwayat pencarian nyata dan daftar peringkat
 * dari rel pertama Beranda dengan nama seksinya sendiri.
 */
@Composable
fun CariScreen(
    filter: CatalogFilterState,
    onFilterChange: (CatalogFilterState) -> Unit,
    onOpenTitle: (GroupedTitle) -> Unit,
    onOpenProvider: () -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var searchKey by remember { mutableIntStateOf(0) }
    var ui by remember { mutableStateOf<SearchUi>(SearchUi.Idle) }
    var showFilter by remember { mutableStateOf(false) }
    var languages by remember { mutableStateOf<List<String>>(emptyList()) }
    var history by remember { mutableStateOf(AppSettings.searchHistory(context)) }
    var firstRail by remember { mutableStateOf<HomeRailData?>(null) }

    LaunchedEffect(Unit) {
        firstRail = try {
            CatalogReadiness.load(
                context = context,
                deadlineMs = LoadDeadlines.forHome(),
                resultNotReady = {
                    CatalogReadiness.homeResultNotReady(it, RuntimeRecovery.hasSeedFiller)
                },
            ) {
                CatalogRuntime.repository(context).loadHome()
            }.rails.firstOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    LaunchedEffect(query, searchKey) {
        val q = query.trim()
        if (q.isEmpty()) {
            ui = SearchUi.Idle
            return@LaunchedEffect
        }
        ui = SearchUi.Loading
        delay(600)
        ui = try {
            val outcome = CatalogReadiness.load(
                context = context,
                deadlineMs = LoadDeadlines.forSearch(),
                resultNotReady = {
                    CatalogReadiness.searchResultNotReady(it, RuntimeRecovery.hasSeedFiller)
                },
            ) {
                CatalogRuntime.repository(context).searchAll(q)
            }
            languages = try {
                CatalogRuntime.repository(context).providersInfo()
                    .map { it.lang }.filter { it.isNotEmpty() }.distinct()
            } catch (e: Exception) {
                emptyList()
            }
            // Pencarian yang benar-benar dijalankan masuk riwayat.
            AppSettings.addSearchHistory(context, q)
            history = AppSettings.searchHistory(context)
            SearchUi.Ready(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RuntimeRecovery.requestRecovery(context)
            SearchUi.Failed(UserFacingError.message(e, "Pencarian belum bisa berjalan."))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MovioSpacing.ScreenPadding, vertical = MovioSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(text = "Cari film, serial, anime…", style = MovioType.Body) },
                leadingIcon = {
                    Icon(
                        imageVector = SearchIcon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(MovioRadius.Chip),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MovioColors.TextPrimary,
                    unfocusedTextColor = MovioColors.TextPrimary,
                    focusedContainerColor = MovioColors.Surface,
                    unfocusedContainerColor = MovioColors.Surface,
                    focusedBorderColor = MovioColors.Accent,
                    unfocusedBorderColor = MovioColors.Line,
                ),
                modifier = Modifier.weight(1f),
            )
            if (query.isNotEmpty()) {
                TextButton(onClick = { query = "" }) {
                    Text(text = "Batal", style = MovioType.Label, color = MovioColors.Accent)
                }
            }
            CircleIconButton(icon = TuneIcon, label = "Filter", onClick = { showFilter = true })
        }

        when (val s = ui) {
            SearchUi.Idle -> SearchIdleContent(
                history = history,
                firstRail = firstRail,
                onPickHistory = { query = it },
                onRemoveHistory = { entry ->
                    AppSettings.removeSearchHistory(context, entry)
                    history = AppSettings.searchHistory(context)
                },
                onClearHistory = {
                    AppSettings.clearSearchHistory(context)
                    history = emptyList()
                },
                onOpenTitle = onOpenTitle,
            )
            SearchUi.Loading -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(MovioSpacing.ScreenPadding),
                horizontalArrangement = Arrangement.spacedBy(MovioSpacing.RailGap),
                verticalArrangement = Arrangement.spacedBy(MovioSpacing.Lg),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(9) { PosterSkeleton(modifier = Modifier.fillMaxWidth()) }
            }
            is SearchUi.Failed -> CatalogError(
                message = s.reason,
                onRetry = { searchKey++ },
                onOpenProvider = onOpenProvider,
            )
            is SearchUi.Ready -> {
                val outcome = s.outcome
                when {
                    outcome.noProviders -> EmptyState(
                        title = "Belum ada sumber tontonan",
                        message = "Pencarian membutuhkan provider yang terpasang, dan saat ini belum ada provider yang terpasang. Keadaan provider bisa diperiksa di sudut Provider.",
                        actionLabel = "Periksa Provider",
                        onAction = onOpenProvider,
                    )
                    outcome.groups.isEmpty() && outcome.failures.isNotEmpty() -> CatalogError(
                        message = "Semua sumber gagal menjawab pencarian ini. Periksa sambunganmu, lalu coba lagi.",
                        onRetry = { searchKey++ },
                        onOpenProvider = onOpenProvider,
                    )
                    else -> {
                        val groups = CatalogFilter.visibleGroups(outcome.groups, filter)
                        if (groups.isEmpty()) {
                            EmptyState(
                                title = "Tidak ada hasil",
                                message = "Tidak ada judul yang cocok untuk “${query.trim()}” dengan filter saat ini. Coba kata lain atau longgarkan filternya.",
                                actionLabel = "Reset filter",
                                onAction = { onFilterChange(filter.copy(kind = null, language = null)) },
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (outcome.failures.isNotEmpty()) {
                                    Text(
                                        text = "Sebagian sumber tidak menjawab: " +
                                            outcome.failures.joinToString(", ") { it.providerName } + ".",
                                        style = MovioType.BodySmall,
                                        color = MovioColors.TextSecondary,
                                        modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding),
                                    )
                                    Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                                }
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(3),
                                    contentPadding = PaddingValues(MovioSpacing.ScreenPadding),
                                    horizontalArrangement = Arrangement.spacedBy(MovioSpacing.RailGap),
                                    verticalArrangement = Arrangement.spacedBy(MovioSpacing.Lg),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    items(groups) { group ->
                                        GroupedTitleCard(group = group, onClick = { onOpenTitle(group) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showFilter) {
            FilterSheet(
                current = filter,
                languages = languages,
                onDismiss = { showFilter = false },
                onApply = {
                    onFilterChange(it)
                    showFilter = false
                },
            )
        }
    }
}

/** Keadaan awal Cari: riwayat nyata + peringkat dari rel pertama Beranda. */
@Composable
private fun SearchIdleContent(
    history: List<String>,
    firstRail: HomeRailData?,
    onPickHistory: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenTitle: (GroupedTitle) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(MovioSpacing.ScreenPadding),
    ) {
        if (history.isEmpty() && firstRail == null) {
            item {
                Text(text = "Cari di semua sumbermu", style = MovioType.Headline, color = MovioColors.TextPrimary)
                Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                Text(
                    text = "Satu pencarian menelusuri semua provider yang kamu pasang. Judul yang sama dari beberapa sumber digabung jadi satu kartu.",
                    style = MovioType.Body,
                    color = MovioColors.TextSecondary,
                )
            }
        }
        if (history.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Pencarian Terakhir",
                        style = MovioType.Headline,
                        color = MovioColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClearHistory) {
                        Text(text = "Hapus Semua", style = MovioType.Label, color = MovioColors.Accent)
                    }
                }
            }
            items(history) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPickHistory(entry) }
                        .padding(vertical = MovioSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = HistoryIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(MovioSpacing.Md))
                    Text(
                        text = entry,
                        style = MovioType.Body,
                        color = MovioColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onRemoveHistory(entry) }) {
                        Icon(
                            imageVector = CloseIcon,
                            contentDescription = "Hapus “$entry” dari riwayat",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        if (firstRail != null) {
            item {
                Spacer(modifier = Modifier.height(MovioSpacing.Xl))
                Text(
                    text = firstRail.section,
                    style = MovioType.Headline,
                    color = MovioColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(MovioSpacing.Md))
            }
            itemsIndexed(firstRail.items.take(5)) { index, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onOpenTitle(
                                GroupedTitle(
                                    key = "${item.providerId}|${item.url}",
                                    primary = item,
                                    sources = listOf(item),
                                ),
                            )
                        }
                        .padding(vertical = MovioSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MovioType.Title,
                        color = MovioColors.Accent,
                        modifier = Modifier.width(28.dp),
                    )
                    PosterImage(
                        title = item.name,
                        posterUrl = item.posterUrl,
                        year = item.year,
                        modifier = Modifier
                            .width(48.dp)
                            .height(72.dp),
                    )
                    Spacer(modifier = Modifier.width(MovioSpacing.Md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            style = MovioType.Label,
                            color = MovioColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOfNotNull(
                            item.year?.toString(),
                            kindLabel(item.kind).ifEmpty { null },
                            item.quality,
                        ).joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta,
                                style = MovioType.Caption,
                                color = MovioColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Koleksi: kepala sesuai desain + keadaan kosong yang jujur. Isi koleksi
 * (daftar tontonan & riwayat persisten) belum tersedia — layar ini
 * tidak menjanjikan aksi simpan yang belum ada, dan tanpa tab.
 */
@Composable
fun KoleksiScreen(onOpenBeranda: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(MovioSpacing.ScreenPadding)) {
            Text(text = "Koleksi", style = MovioType.Display, color = MovioColors.TextPrimary)
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            Text(
                text = "Daftar tontonan dan riwayat putarmu akan tersimpan di sini.",
                style = MovioType.Body,
                color = MovioColors.TextSecondary,
            )
        }
        EmptyState(
            title = "Koleksimu masih kosong",
            message = "Belum ada judul yang tersimpan. Jelajahi katalog di Beranda untuk menemukan tontonanmu.",
            actionLabel = "Buka Beranda",
            onAction = onOpenBeranda,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Provider: sudut status — satu-satunya wilayah yang memakai kosakata
 * sistem. Status runtime dan tiap provider terdaftar dibaca di sini, dan
 * label hak kontennya ditampilkan apa adanya. Status runtime di bawah dibaca
 * langsung dari server HTTP lokal runtime di dalam aplikasi ini.
 */
@Composable
fun ProviderScreen(onOpenBeranda: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshKey by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<RuntimeState>(RuntimeState.Loading) }
    LaunchedEffect(refreshKey) {
        state = RuntimeState.Loading
        state = withContext(Dispatchers.IO) { RuntimeStatus.fetch(context) }
    }

    // Pemulihan runtime yang terjadi dari jalur lain (kembali ke depan,
    // Coba lagi di Beranda) menyegarkan layar ini hanya bila keadaannya
    // memang yang dipulihkan: belum tersambung, atau tersambung dengan
    // registri yang sempat kosong.
    val recoveredTick by RuntimeRecovery.recoveredTick.collectAsState()
    LaunchedEffect(recoveredTick) {
        if (recoveredTick == 0) return@LaunchedEffect
        val s = state
        if (s is RuntimeState.Unreachable ||
            (s is RuntimeState.Connected && s.providerNames.isEmpty())
        ) {
            refreshKey++
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(MovioSpacing.ScreenPadding),
    ) {
        Text(
            text = "Provider",
            style = MovioType.Display,
            color = MovioColors.TextPrimary,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        Text(
            text = "Sumber tontonan yang terpasang di aplikasi ini, beserta label hak kontennya.",
            style = MovioType.Body,
            color = MovioColors.TextSecondary,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
        when (val s = state) {
            RuntimeState.Loading -> Text(
                text = "Memeriksa runtime…",
                style = MovioType.Body,
                color = MovioColors.TextSecondary,
            )
            is RuntimeState.Connected -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(MovioRadius.Card))
                        .background(MovioColors.SurfaceRaised)
                        .padding(MovioSpacing.Lg),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${s.providerNames.size} provider terdaftar",
                                style = MovioType.Headline,
                                color = MovioColors.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                            Text(
                                text = "Runtime tersambung",
                                style = MovioType.BodySmall,
                                color = MovioColors.Success,
                            )
                        }
                        IconButton(onClick = { refreshKey++ }) {
                            Icon(
                                imageVector = RefreshIcon,
                                contentDescription = "Segarkan daftar provider",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                if (s.providerNames.isEmpty()) {
                    Text(
                        text = "Belum ada provider terpasang. Provider yang terpasang " +
                            "beserta status dan label hak kontennya akan tampil di sini.",
                        style = MovioType.Body,
                        color = MovioColors.TextSecondary,
                    )
                    // Registri bisa kosong karena runtime baru lahir kembali
                    // di tengah sesi; Coba lagi di sini meminta penjaga
                    // runtime memeriksa dan mengisinya ulang, bukan sekadar
                    // membaca ulang daftar yang kosong.
                    TextButton(
                        onClick = {
                            scope.launch {
                                RuntimeRecovery.ensure(context)
                                refreshKey++
                            }
                        },
                    ) {
                        Text(text = "Coba lagi", style = MovioType.Label, color = MovioColors.Accent)
                    }
                } else {
                    for (entry in s.providers) {
                        ProviderCard(name = entry.name, rightsLabel = entry.rightsLabel, rightsVerified = entry.rightsVerified)
                        Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    }
                }
            }
            is RuntimeState.Unreachable -> {
                Text(
                    text = "Runtime belum tersambung",
                    style = MovioType.Headline,
                    color = MovioColors.TextPrimary,
                )
                Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                Text(
                    text = s.reason,
                    style = MovioType.BodySmall,
                    color = MovioColors.TextSecondary,
                )
                Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                Button(
                    // Coba lagi membangun ulang sambungan lebih dulu lewat
                    // penjaga runtime; membaca ulang keadaan yang mati
                    // tidak akan pernah menyembuhkannya.
                    onClick = {
                        scope.launch {
                            RuntimeRecovery.ensure(context)
                            refreshKey++
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MovioColors.Accent,
                        contentColor = MovioColors.Bg,
                    ),
                ) {
                    Text(text = "Coba lagi")
                }
            }
        }
    }
}

/** Kartu provider: avatar huruf berwarna deterministik dari palet Poster Mesin. */
@Composable
private fun ProviderCard(name: String, rightsLabel: String, rightsVerified: Boolean) {
    val palettes = remember { PosterMachine.genrePalettes.values.toList() }
    val palette = palettes[(PosterMachine.fnv1a(name) % palettes.size).toInt()]
    val avatarBg = remember(palette) {
        Color(android.graphics.Color.parseColor(palette.first))
    }
    val tint = PosterMachine.lighten(palette.first, 0.30)
    val rightsColor = if (rightsVerified) {
        MovioColors.Authorization.Verified
    } else {
        MovioColors.Authorization.Unknown
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MovioRadius.Card))
            .background(MovioColors.Surface)
            .padding(MovioSpacing.Lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(avatarBg),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.trim().firstOrNull()?.uppercase() ?: "?",
                style = MovioType.Title,
                color = Color(tint.r, tint.g, tint.b),
            )
        }
        Spacer(modifier = Modifier.width(MovioSpacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MovioType.Body,
                color = MovioColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (rightsVerified) CheckCircleIcon else AlertIcon,
                    contentDescription = null,
                    tint = rightsColor,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(MovioSpacing.Xs))
                Text(
                    text = rightsLabel,
                    style = MovioType.Caption,
                    color = rightsColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
