package id.movio.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.movio.app.data.CatalogRuntime
import id.movio.app.data.UserFacingError
import id.movio.app.data.HomeOutcome
import id.movio.app.data.SearchOutcome
import id.movio.app.runtime.RuntimeState
import id.movio.app.runtime.RuntimeStatus
import id.movio.app.ui.components.EmptyState
import id.movio.app.ui.components.FilterSheet
import id.movio.app.ui.components.GroupedTitleCard
import id.movio.app.ui.components.MovioMark
import id.movio.app.ui.components.PosterImage
import id.movio.app.ui.components.PosterSkeleton
import id.movio.app.ui.components.TitleCard
import id.movio.app.ui.components.kindLabel
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilter
import id.movio.domain.CatalogFilterState
import id.movio.domain.GroupedTitle
import id.movio.domain.SourceTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private sealed interface HomeUi {
    data object Loading : HomeUi
    data class Ready(val outcome: HomeOutcome, val languages: List<String>) : HomeUi
    data class Failed(val reason: String) : HomeUi
}

/**
 * Beranda: hero + rel per provider dari getMainPage() provider yang
 * terpasang. Keadaan mengikuti peta keadaan: memuat, terisi, sebagian,
 * kosong terbimbing, kosong karena filter, dan galat total.
 */
@Composable
fun BerandaScreen(
    filter: CatalogFilterState,
    onFilterChange: (CatalogFilterState) -> Unit,
    onOpenTitle: (SourceTitle) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProvider: () -> Unit,
) {
    val context = LocalContext.current
    var loadKey by remember { mutableIntStateOf(0) }
    var ui by remember { mutableStateOf<HomeUi>(HomeUi.Loading) }
    var showFilter by remember { mutableStateOf(false) }

    LaunchedEffect(loadKey) {
        ui = HomeUi.Loading
        ui = try {
            val repo = CatalogRuntime.repository(context)
            val outcome = repo.loadHome()
            val languages = try {
                repo.providersInfo().map { it.lang }.filter { it.isNotEmpty() }.distinct()
            } catch (e: Exception) {
                emptyList()
            }
            HomeUi.Ready(outcome, languages)
        } catch (e: Exception) {
            HomeUi.Failed(UserFacingError.message(e, "Katalog belum bisa dimuat."))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MovioSpacing.ScreenPadding, vertical = MovioSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MovioMark(modifier = Modifier.size(30.dp))
            Spacer(modifier = Modifier.size(MovioSpacing.Sm))
            Text(text = "movio", style = MovioType.Wordmark, color = MovioColors.TextPrimary)
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = { showFilter = true }) {
                Text(
                    text = if (filter.kind != null || filter.language != null) "Filter •" else "Filter",
                    style = MovioType.Label,
                    color = MovioColors.TextPrimary,
                )
            }
            TextButton(onClick = onOpenSettings) {
                Text(text = "Pengaturan", style = MovioType.Label, color = MovioColors.TextPrimary)
            }
        }

        when (val s = ui) {
            HomeUi.Loading -> HomeSkeleton()
            is HomeUi.Failed -> CatalogError(
                message = s.reason,
                onRetry = { loadKey++ },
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
                        onRetry = { loadKey++ },
                        onOpenProvider = onOpenProvider,
                    )
                    outcome.rails.isEmpty() -> EmptyState(
                        title = "Katalog masih kosong",
                        message = "Provider yang terpasang belum mengembalikan judul apa pun saat ini.",
                        actionLabel = "Coba lagi",
                        onAction = { loadKey++ },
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
                                onOpenTitle = onOpenTitle,
                                onRetry = { loadKey++ },
                            )
                        }
                    }
                }
                if (showFilter) {
                    FilterSheet(
                        current = filter,
                        languages = s.languages,
                        onDismiss = { showFilter = false },
                        onApply = {
                            onFilterChange(it)
                            showFilter = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeContent(
    rails: List<id.movio.domain.HomeRailData>,
    failures: List<String>,
    onOpenTitle: (SourceTitle) -> Unit,
    onRetry: () -> Unit,
) {
    val hero = rails.first().items.first()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = MovioSpacing.Xxl),
    ) {
        item {
            HeroCard(item = hero, onClick = { onOpenTitle(hero) })
        }
        items(rails) { rail ->
            Column(modifier = Modifier.padding(top = MovioSpacing.Xxl)) {
                Column(modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding)) {
                    Text(text = rail.section, style = MovioType.Headline, color = MovioColors.TextPrimary)
                    Text(
                        text = "dari ${rail.providerName}",
                        style = MovioType.Caption,
                        color = MovioColors.TextSecondary,
                    )
                }
                Spacer(modifier = Modifier.height(MovioSpacing.Md))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = MovioSpacing.ScreenPadding),
                    horizontalArrangement = Arrangement.spacedBy(MovioSpacing.RailGap),
                ) {
                    items(rail.items) { item ->
                        TitleCard(
                            item = item,
                            onClick = { onOpenTitle(item) },
                            modifier = Modifier.width(112.dp),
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

@Composable
private fun HeroCard(item: SourceTitle, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MovioSpacing.ScreenPadding)
            .clip(RoundedCornerShape(MovioRadius.Card))
            .background(MovioColors.SurfaceRaised)
            .padding(MovioSpacing.Lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PosterImage(
            title = item.name,
            posterUrl = item.posterUrl,
            year = item.year,
            modifier = Modifier
                .width(104.dp)
                .height(156.dp),
        )
        Spacer(modifier = Modifier.width(MovioSpacing.Lg))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Pilihan dari ${item.providerName}",
                style = MovioType.Caption,
                color = MovioColors.Accent,
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            Text(
                text = item.name,
                style = MovioType.Title,
                color = MovioColors.TextPrimary,
                maxLines = 3,
            )
            val meta = listOfNotNull(
                item.year?.toString(),
                kindLabel(item.kind).ifEmpty { null },
                item.quality,
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                Text(text = meta, style = MovioType.BodySmall, color = MovioColors.TextSecondary)
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MovioColors.Accent,
                    contentColor = MovioColors.OnAccent,
                ),
            ) {
                Text(text = "Lihat detail", style = MovioType.Label)
            }
        }
    }
}

@Composable
private fun HomeSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(MovioSpacing.ScreenPadding),
    ) {
        repeat(2) {
            Box(
                modifier = Modifier
                    .width(140.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(MovioRadius.Chip))
                    .background(MovioColors.SurfaceRaised),
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            Row(horizontalArrangement = Arrangement.spacedBy(MovioSpacing.RailGap)) {
                repeat(3) { PosterSkeleton(modifier = Modifier.width(104.dp)) }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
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

    LaunchedEffect(query, searchKey) {
        val q = query.trim()
        if (q.isEmpty()) {
            ui = SearchUi.Idle
            return@LaunchedEffect
        }
        ui = SearchUi.Loading
        delay(600)
        ui = try {
            val repo = CatalogRuntime.repository(context)
            val outcome = repo.searchAll(q)
            languages = try {
                repo.providersInfo().map { it.lang }.filter { it.isNotEmpty() }.distinct()
            } catch (e: Exception) {
                emptyList()
            }
            SearchUi.Ready(outcome)
        } catch (e: Exception) {
            SearchUi.Failed(UserFacingError.message(e, "Pencarian belum bisa berjalan."))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MovioSpacing.ScreenPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(text = "Cari film, serial, anime…", style = MovioType.Body) },
                singleLine = true,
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
            TextButton(onClick = { showFilter = true }) {
                Text(text = "Filter", style = MovioType.Label, color = MovioColors.TextPrimary)
            }
        }

        when (val s = ui) {
            SearchUi.Idle -> Column(
                modifier = Modifier.padding(MovioSpacing.ScreenPadding),
            ) {
                Text(text = "Cari di semua sumbermu", style = MovioType.Headline, color = MovioColors.TextPrimary)
                Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                Text(
                    text = "Satu pencarian menelusuri semua provider yang kamu pasang. Judul yang sama dari beberapa sumber digabung jadi satu kartu.",
                    style = MovioType.Body,
                    color = MovioColors.TextSecondary,
                )
            }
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

/** Koleksi: rumah bagi daftar tontonan dan riwayat putar pengguna. */
@Composable
fun KoleksiScreen(onOpenBeranda: () -> Unit) {
    EmptyState(
        title = "Koleksi",
        message = "Daftar tontonan dan riwayatmu akan tinggal di sini, siap dilanjutkan kapan pun.",
        actionLabel = "Buka Beranda",
        onAction = onOpenBeranda,
    )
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
    var refreshKey by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<RuntimeState>(RuntimeState.Loading) }
    LaunchedEffect(refreshKey) {
        state = RuntimeState.Loading
        state = withContext(Dispatchers.IO) { RuntimeStatus.fetch(context) }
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
        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
        when (val s = state) {
            RuntimeState.Loading -> Text(
                text = "Memeriksa runtime…",
                style = MovioType.Body,
                color = MovioColors.TextSecondary,
            )
            is RuntimeState.Connected -> {
                Text(
                    text = "Runtime tersambung",
                    style = MovioType.Headline,
                    color = MovioColors.TextPrimary,
                )
                Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                if (s.providerNames.isEmpty()) {
                    Text(
                        text = "Belum ada provider terpasang. Provider yang terpasang " +
                            "beserta status dan label hak kontennya akan tampil di sini.",
                        style = MovioType.Body,
                        color = MovioColors.TextSecondary,
                    )
                } else {
                    Text(
                        text = "${s.providerNames.size} provider terdaftar:",
                        style = MovioType.Body,
                        color = MovioColors.TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(MovioSpacing.Md))
                    for (entry in s.providers) {
                        Text(
                            text = entry.name,
                            style = MovioType.Body,
                            color = MovioColors.TextPrimary,
                        )
                        Text(
                            text = entry.rightsLabel,
                            style = MovioType.Caption,
                            color = if (entry.rightsVerified) {
                                MovioColors.TextSecondary
                            } else {
                                MovioColors.Authorization.Unknown
                            },
                        )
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
                    onClick = { refreshKey++ },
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
