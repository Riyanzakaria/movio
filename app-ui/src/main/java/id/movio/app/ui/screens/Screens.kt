package id.movio.app.ui.screens

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.data.AppSettings
import id.movio.app.data.CatalogReadiness
import id.movio.app.data.CatalogRuntime
import id.movio.app.data.LibraryRuntime
import id.movio.app.data.UserFacingError
import id.movio.app.data.HomeUi
import id.movio.app.data.SearchUi
import id.movio.app.data.TabStateStore
import id.movio.app.player.DetailLaunchSnapshot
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
import id.movio.app.ui.components.MovioMark
import id.movio.app.ui.components.CollectionSkeleton
import id.movio.app.ui.components.HomeSkeleton
import id.movio.app.R
import id.movio.app.ui.components.PosterImage
import id.movio.app.ui.components.PosterSkeleton
import id.movio.app.ui.components.ProviderSkeleton
import id.movio.app.ui.components.RefreshIcon
import id.movio.app.ui.components.SearchIcon
import id.movio.app.ui.components.TitleCard
import id.movio.app.ui.components.TuneIcon
import id.movio.app.ui.components.kindLabel
import id.movio.app.ui.components.languageLabel
import id.movio.app.ui.components.movioEntrance
import id.movio.app.ui.components.movioPressScale
import id.movio.app.ui.components.movioReducedMotion
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioMotion
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilter
import id.movio.domain.CatalogFilterState
import id.movio.domain.GroupedTitle
import id.movio.domain.HistoryRow
import id.movio.domain.LibraryFormat
import id.movio.domain.LoadDeadlines
import id.movio.domain.HomeRailData
import id.movio.domain.PosterMachine
import id.movio.domain.RefreshPolicy
import id.movio.domain.RefreshTier
import id.movio.domain.ResumePolicy
import id.movio.domain.SourceTitle
import id.movio.domain.TitleKind
import id.movio.domain.WatchStatus
import id.movio.domain.WatchlistEntry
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

/**
 * Beranda: hero sinematik + grup chip filter sejajar + rel per provider
 * dari getMainPage() provider yang terpasang. Keadaan mengikuti peta
 * keadaan: memuat, terisi, sebagian, kosong terbimbing, kosong karena
 * filter, dan galat total.
 *
 * Keadaan layar dipegang TabStateStore di tingkat aplikasi: berpindah
 * tab tidak membuang isi maupun posisi gulir. Menampilkan lagi layar
 * ini dinilai oleh RefreshPolicy — isi segar tampil apa adanya tanpa
 * panggilan baru, isi basi tampil seketika sambil disegarkan di latar,
 * dan muatan penuh hanya untuk layar yang belum berisi, yang gagal,
 * atau yang saklar dewasanya berubah sejak muatan terakhir.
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
    onContinueClick: (HistoryRow) -> Unit = {},
    onOpenProfile: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui by TabStateStore.homeUiState
    var hardKey by remember { mutableIntStateOf(0) }
    var softKey by remember { mutableIntStateOf(0) }
    // Penyegaran latar yang sedang berjalan di atas isi: ditandai supaya
    // daftar bisa menampilkannya sebagai baris muat di dalam daftar,
    // bukan mengganti isi yang sedang tampil.
    var softRefreshing by remember { mutableStateOf(false) }

    // Rel Lanjutkan dibaca dari perpustakaan lokal: murah, tidak
    // menunggu katalog, dan segar setiap ada penulisan posisi baru.
    var continueRows by remember { mutableStateOf<List<HistoryRow>>(emptyList()) }
    val libVersion by LibraryRuntime.version.collectAsState()
    LaunchedEffect(libVersion, filter.showAdult) {
        val rows = LibraryRuntime.read(context) { it.continueWatching(10) }
        continueRows = rows.filter { it.kind != TitleKind.ADULT || filter.showAdult }
    }

    // Satu-satunya jalur memuat Beranda. HARD menampilkan keadaan memuat
    // lebih dulu dan kegagalannya menjadi layar gagal; SOFT berjalan di
    // latar di atas isi yang sedang tampil — kegagalannya diam, isi lama
    // bertahan, dan pemulihan runtime tetap bisa menyembuhkan lewat tick.
    suspend fun performLoad(hard: Boolean) {
        if (hard) TabStateStore.homeUiState.value = HomeUi.Loading
        if (!hard) softRefreshing = true
        try {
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
            TabStateStore.homeUiState.value = HomeUi.Ready(outcome, languages)
            TabStateStore.homeLoadedAtMs = SystemClock.elapsedRealtime()
            TabStateStore.homeAdultAtLoad = filter.showAdult
        } catch (e: CancellationException) {
            // Pembatalan (layar ditinggalkan, muatan dimulai ulang oleh
            // pemulihan) bukan kegagalan — jangan pernah jadi keadaan
            // gagal di layar.
            throw e
        } catch (e: Exception) {
            if (hard) {
                // Kegagalan muatan adalah kabar kesehatan runtime juga: minta
                // penjaga memulihkan, supaya layar ini bisa sembuh sendiri
                // lewat recoveredTick tanpa menunggu ketukan pengguna.
                RuntimeRecovery.requestRecovery(context)
                TabStateStore.homeUiState.value =
                    HomeUi.Failed(UserFacingError.message(e, "Katalog belum bisa dimuat."))
            }
        } finally {
            if (!hard) softRefreshing = false
        }
    }

    // Penilaian saat layar ditampilkan: saklar dewasa yang berubah sejak
    // muatan terakhir selalu muatan penuh; selain itu umur isi yang
    // memutuskan antara tampil apa adanya dan segarkan di latar.
    LaunchedEffect(Unit) {
        val adultChanged = TabStateStore.homeAdultAtLoad?.let { it != filter.showAdult } ?: false
        val tier = if (adultChanged) {
            RefreshTier.HARD
        } else {
            RefreshPolicy.onScreenReturn(
                hasContent = TabStateStore.homeUiState.value is HomeUi.Ready,
                ageMs = SystemClock.elapsedRealtime() - TabStateStore.homeLoadedAtMs,
            )
        }
        when (tier) {
            RefreshTier.CACHE_ONLY -> Unit
            RefreshTier.SOFT -> performLoad(hard = false)
            RefreshTier.HARD -> performLoad(hard = true)
        }
    }

    LaunchedEffect(hardKey) {
        if (hardKey > 0) performLoad(hard = true)
    }

    LaunchedEffect(softKey) {
        if (softKey > 0) performLoad(hard = false)
    }

    // Runtime yang dipulihkan (di latar, atau saat aplikasi di depan oleh
    // penjaga berkala) menyembuhkan katalog yang gagal atau kosong lewat
    // muatan penuh, dan menyegarkan katalog yang berisi di latar.
    // Keadaan memuat TIDAK dimuat ulang dari sini: muatan yang sedang
    // berjalan sudah menunggu kesiapan runtime lewat gerbangnya
    // sendiri, dan memulai ulangnya dari tick hanya akan mengulang jendela
    // tunggu dari nol — pada runtime yang dicegah naik, layar gagal yang
    // jujur tidak akan pernah tiba. Katalog yang sehat tidak berkedip.
    val recoveredTick by RuntimeRecovery.recoveredTick.collectAsState()
    var tickSeenAtCompose by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(recoveredTick) {
        // Tick yang sudah ada saat layar (kembali) tampil bukan kejadian
        // baru: pemulihan yang terjadi selama pengguna di tab lain sudah
        // dinilai oleh penilaian tampil di atas. Yang bereaksi di sini
        // hanya kenaikan tick selama layar ini hidup.
        val seen = tickSeenAtCompose
        tickSeenAtCompose = recoveredTick
        if (seen == null || recoveredTick == seen || recoveredTick == 0) return@LaunchedEffect
        val tier = when (val s = TabStateStore.homeUiState.value) {
            HomeUi.Loading -> null
            is HomeUi.Failed -> RefreshPolicy.onRecovered(hasContent = false)
            is HomeUi.Ready -> RefreshPolicy.onRecovered(
                hasContent = !s.outcome.noProviders && s.outcome.rails.isNotEmpty(),
            )
        }
        when (tier) {
            RefreshTier.HARD -> hardKey++
            RefreshTier.SOFT -> softKey++
            else -> Unit
        }
    }

    // Ketuk ulang tab Beranda yang sedang aktif: naik ke atas, tanpa
    // menyegarkan apa pun.
    val scrollTopRequests by TabStateStore.homeScrollTopRequests.collectAsState()
    LaunchedEffect(scrollTopRequests) {
        if (scrollTopRequests > TabStateStore.homeScrollTopHandled) {
            TabStateStore.homeScrollTopHandled = scrollTopRequests
            TabStateStore.homeListState.animateScrollToItem(0)
        }
    }

    // Coba lagi di sini bukan sekadar membaca ulang: ia meminta penjaga
    // runtime membangun ulang sambungan lebih dulu, baru katalog dibaca.
    val retryLoad: () -> Unit = {
        scope.launch {
            RuntimeRecovery.ensure(context)
            hardKey++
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
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MovioColors.SurfaceRaised)
                    .clickable(onClick = onOpenProfile)
                    .semantics { contentDescription = "Profil" },
                contentAlignment = Alignment.Center,
            ) {
                MovioMark(modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(MovioSpacing.Sm))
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
                                continueRows = continueRows,
                                onContinueClick = onContinueClick,
                                refreshing = softRefreshing,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Bentuk kartu satu rel Beranda: poster 2:3 atau lanskap 16:9. */
private enum class RailShape { Poster, Landscape }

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
    continueRows: List<HistoryRow> = emptyList(),
    onContinueClick: (HistoryRow) -> Unit = {},
    refreshing: Boolean = false,
) {
    val hero = rails.first().items.first()
    LazyColumn(
        state = TabStateStore.homeListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = MovioSpacing.Xxl),
    ) {
        if (refreshing) {
            // Baris muat di dalam daftar: penyegaran latar terlihat tanpa
            // mengosongkan isi yang sedang tampil.
            item {
                Column(modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding)) {
                    LinearProgressIndicator(
                        color = MovioColors.Accent,
                        trackColor = MovioColors.Line,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                    )
                    Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                    Text(
                        text = "Menyegarkan katalog…",
                        style = MovioType.CaptionMicro,
                        color = MovioColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(MovioSpacing.Md))
                }
            }
        }
        item {
            BackdropHero(
                item = hero,
                onPlay = { onPlayTitle(hero) },
                onDetail = { onOpenTitle(hero) },
            )
        }
        if (continueRows.isNotEmpty()) {
            item {
                ContinueRail(rows = continueRows, onContinueClick = onContinueClick)
            }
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
            // Taksonomi rel: Poster (2:3) sampai ada gambar rel yang
            // terbukti lanskap, lalu seluruh rel menjadi Landscape (16:9).
            val railShape = if (landscapeRail) RailShape.Landscape else RailShape.Poster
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
                    state = TabStateStore.railListState(rail.providerId, rail.section),
                    contentPadding = PaddingValues(horizontal = MovioSpacing.ScreenPadding),
                    horizontalArrangement = Arrangement.spacedBy(MovioSpacing.RailGap),
                ) {
                    itemsIndexed(rail.items) { index, item ->
                        TitleCard(
                            item = item,
                            onClick = { onOpenTitle(item) },
                            modifier = Modifier
                                .width(if (railShape == RailShape.Landscape) 216.dp else 124.dp)
                                .movioEntrance(index),
                            landscape = railShape == RailShape.Landscape,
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

/**
 * Rel Lanjutkan Menonton: rel pertama di bawah hero. Kartu lanskap
 * dengan bilah kemajuan nyata (posisi/durasi tersimpan), label episode
 * dan posisi, serta sisa waktu — semua dari baris riwayat persisten,
 * tidak ada yang dikarang. Ketuk kartu = putar dari posisi tersimpan.
 */
@Composable
private fun ContinueRail(rows: List<HistoryRow>, onContinueClick: (HistoryRow) -> Unit) {
    Column(modifier = Modifier.padding(top = MovioSpacing.Xxl)) {
        Text(
            text = "Lanjutkan Menonton",
            style = MovioType.Headline,
            color = MovioColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding),
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Md))
        LazyRow(
            state = TabStateStore.railListState("lanjutkan", "Lanjutkan Menonton"),
            contentPadding = PaddingValues(horizontal = MovioSpacing.ScreenPadding),
            horizontalArrangement = Arrangement.spacedBy(MovioSpacing.RailGap),
        ) {
            items(rows, key = { it.titleKey }) { row ->
                ContinueCard(row = row, onClick = { onContinueClick(row) })
            }
        }
    }
}

@Composable
private fun ContinueCard(row: HistoryRow, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(216.dp)
            .clickable(onClick = onClick),
    ) {
        Box {
            PosterImage(
                title = row.titleName,
                posterUrl = row.posterUrl,
                year = row.year,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(121.dp),
                forceCrop = true,
            )
            if (row.durationMs > 0L && row.positionMs > 0L) {
                val fraction = (row.positionMs.toFloat() / row.durationMs.toFloat()).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomStart)
                        .background(MovioColors.Line),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(3.dp)
                            .background(MovioColors.Accent),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        Text(
            text = row.titleName,
            style = MovioType.Label,
            color = MovioColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val episodePart = if ((row.episodeCount ?: 0) > 1 || row.episodeIndex > 0 || row.episodeNumber != null) {
            "Episode ${row.episodeNumber ?: (row.episodeIndex + 1)} · "
        } else {
            ""
        }
        Text(
            text = episodePart + LibraryFormat.clock(row.positionMs),
            style = MovioType.Caption,
            color = MovioColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        LibraryFormat.remainingLabel(row.positionMs, row.durationMs)?.let { remaining ->
            Text(
                text = remaining,
                style = MovioType.Caption,
                color = MovioColors.Accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
    var query by TabStateStore.searchQueryState
    var ui by TabStateStore.searchUiState
    var showFilter by remember { mutableStateOf(false) }
    var languages by TabStateStore.searchLanguagesState
    var history by remember { mutableStateOf(AppSettings.searchHistory(context)) }
    var firstRail by TabStateStore.searchFirstRailState
    val searchKey = TabStateStore.searchKeyState.value
    // Pencarian lanjutan di atas hasil yang sudah tampil: hasil lama
    // bertahan, jalannya pencarian dan kegagalannya menjadi baris di
    // dalam daftar — bukan layar pengganti.
    var searchingMore by remember { mutableStateOf(false) }
    var searchInlineError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (firstRail != null) return@LaunchedEffect
        // Rel peringkat adalah rel pertama Beranda: bila Beranda sudah
        // termuat, ambil dari keadaannya — tidak ada panggilan baru.
        (TabStateStore.homeUiState.value as? HomeUi.Ready)?.outcome?.rails?.firstOrNull()?.let {
            firstRail = it
            return@LaunchedEffect
        }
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
        // Kueri yang sama dengan hasil yang masih tampil: keadaan Cari
        // bertahan apa adanya — tidak ada muatan, tidak ada panggilan.
        if (q == TabStateStore.lastCompletedQuery &&
            searchKey == TabStateStore.servedSearchKey &&
            ui is SearchUi.Ready
        ) {
            return@LaunchedEffect
        }
        val hadResults = ui is SearchUi.Ready
        searchInlineError = null
        if (hadResults) {
            searchingMore = true
        } else {
            ui = SearchUi.Loading
        }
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
            TabStateStore.lastCompletedQuery = q
            TabStateStore.servedSearchKey = searchKey
            SearchUi.Ready(outcome)
        } catch (e: CancellationException) {
            searchingMore = false
            throw e
        } catch (e: Exception) {
            RuntimeRecovery.requestRecovery(context)
            if (hadResults) {
                // Hasil lama tetap tampil; kegagalan pencarian baru
                // menjadi baris galat di dalam daftar.
                searchInlineError = UserFacingError.message(e, "Pencarian belum bisa berjalan.")
                ui
            } else {
                SearchUi.Failed(UserFacingError.message(e, "Pencarian belum bisa berjalan."))
            }
        }
        searchingMore = false
    }

    // Ketuk ulang tab Cari yang sedang aktif: naik ke atas pada daftar
    // yang sedang tampil, tanpa menjalankan pencarian lagi.
    val searchScrollTopRequests by TabStateStore.searchScrollTopRequests.collectAsState()
    LaunchedEffect(searchScrollTopRequests) {
        if (searchScrollTopRequests <= TabStateStore.searchScrollTopHandled) return@LaunchedEffect
        TabStateStore.searchScrollTopHandled = searchScrollTopRequests
        when (TabStateStore.searchUiState.value) {
            is SearchUi.Ready -> TabStateStore.searchGridState.animateScrollToItem(0)
            SearchUi.Idle -> TabStateStore.searchIdleListState.animateScrollToItem(0)
            else -> Unit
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
                onRetry = { TabStateStore.searchKeyState.value += 1 },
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
                        onRetry = { TabStateStore.searchKeyState.value += 1 },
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
                                if (searchingMore) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding),
                                    ) {
                                        LinearProgressIndicator(
                                            color = MovioColors.Accent,
                                            trackColor = MovioColors.Line,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(2.dp),
                                        )
                                        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                                        Text(
                                            text = "Mencari…",
                                            style = MovioType.CaptionMicro,
                                            color = MovioColors.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                                    }
                                }
                                searchInlineError?.let { message ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = MovioSpacing.ScreenPadding),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = message,
                                            style = MovioType.BodySmall,
                                            color = MovioColors.TextSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(onClick = { TabStateStore.searchKeyState.value += 1 }) {
                                            Text(
                                                text = "Coba lagi",
                                                style = MovioType.Label,
                                                color = MovioColors.Accent,
                                            )
                                        }
                                    }
                                }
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
                                    state = TabStateStore.searchGridState,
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
        state = TabStateStore.searchIdleListState,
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
                val rowInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .movioPressScale(rowInteraction)
                        .clickable(
                            interactionSource = rowInteraction,
                            indication = LocalIndication.current,
                        ) { onPickHistory(entry) }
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
                val rowInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .movioPressScale(rowInteraction)
                        .clickable(
                            interactionSource = rowInteraction,
                            indication = LocalIndication.current,
                        ) {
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

/** Keadaan hapus yang bisa diurungkan, ditampilkan sebagai bar bawah Koleksi. */
private sealed interface KoleksiUndo {
    data class WatchlistRemoved(val entry: WatchlistEntry) : KoleksiUndo
    data class HistoryRemoved(val titleKey: String, val titleName: String) : KoleksiUndo
}

/**
 * Koleksi: dua tab — Watchlist dan Riwayat — dari perpustakaan lokal
 * persisten. Entri dewasa disembunyikan saat saklar dewasa mati (data
 * tidak dihapus). Entri yang sumbernya tidak lagi terdaftar dipisah ke
 * kelompok Sumber Nonaktif dan tetap bisa dibuka ke Detail snapshot.
 * Hapus selalu bisa diurungkan dari bar bawah.
 */
@Composable
fun KoleksiScreen(
    showAdult: Boolean,
    onOpenBeranda: () -> Unit,
    onOpenTitle: (DetailLaunchSnapshot) -> Unit,
    onContinueClick: (HistoryRow) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf(false) }
    var watchlist by remember { mutableStateOf<List<WatchlistEntry>>(emptyList()) }
    var statuses by remember { mutableStateOf<Map<String, WatchStatus>>(emptyMap()) }
    var history by remember { mutableStateOf<List<HistoryRow>>(emptyList()) }
    var activeProviderIds by remember { mutableStateOf<Set<String>?>(null) }
    var undo by remember { mutableStateOf<KoleksiUndo?>(null) }
    val libVersion by LibraryRuntime.version.collectAsState()

    LaunchedEffect(libVersion, showAdult) {
        val data = LibraryRuntime.read(context) { repo ->
            val wl = repo.watchlist()
            Triple(
                wl,
                wl.associate { it.titleKey to repo.watchStatus(it.titleKey) },
                repo.historyTitles(),
            )
        }
        watchlist = data.first.filter { it.kind != TitleKind.ADULT || showAdult }
        statuses = data.second
        history = data.third.filter { it.kind != TitleKind.ADULT || showAdult }
        loaded = true
    }
    LaunchedEffect(Unit) {
        activeProviderIds = runCatching {
            CatalogRuntime.repository(context).providersInfo().map { it.id }.toSet()
        }.getOrNull()
    }
    LaunchedEffect(undo) {
        if (undo != null) {
            delay(5_000)
            undo = null
        }
    }

    fun removeWatchlist(entry: WatchlistEntry) {
        scope.launch {
            LibraryRuntime.read(context) { it.removeFromWatchlist(entry.titleKey) }
            undo = KoleksiUndo.WatchlistRemoved(entry)
        }
    }

    fun removeHistory(row: HistoryRow) {
        scope.launch {
            LibraryRuntime.read(context) { it.deleteHistoryTitle(row.titleKey) }
            undo = KoleksiUndo.HistoryRemoved(row.titleKey, row.titleName)
        }
    }

    fun performUndo() {
        val current = undo ?: return
        undo = null
        scope.launch {
            LibraryRuntime.read(context) { repo ->
                when (current) {
                    is KoleksiUndo.WatchlistRemoved -> repo.restoreWatchlistEntry(current.entry)
                    is KoleksiUndo.HistoryRemoved -> repo.undoDeleteHistoryTitle(current.titleKey)
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(MovioSpacing.ScreenPadding)) {
            Text(text = "Koleksi", style = MovioType.Display, color = MovioColors.TextPrimary)
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            Row(horizontalArrangement = Arrangement.spacedBy(MovioSpacing.Sm)) {
                MovioFilterChip(label = "Watchlist", selected = tab == 0, onClick = { tab = 0 })
                MovioFilterChip(label = "Riwayat", selected = tab == 1, onClick = { tab = 1 })
            }
        }
        Box(modifier = Modifier.weight(1f)) {
            when {
                !loaded -> CollectionSkeleton()
                tab == 0 -> WatchlistTab(
                    entries = watchlist,
                    statuses = statuses,
                    activeProviderIds = activeProviderIds,
                    onOpenTitle = onOpenTitle,
                    onRemove = ::removeWatchlist,
                    onOpenBeranda = onOpenBeranda,
                )
                else -> HistoryTab(
                    rows = history,
                    activeProviderIds = activeProviderIds,
                    onOpenTitle = onOpenTitle,
                    onContinueClick = onContinueClick,
                    onRemove = ::removeHistory,
                    onOpenBeranda = onOpenBeranda,
                )
            }
        }
        val reduceMotion = movioReducedMotion()
        AnimatedVisibility(
            visible = undo != null,
            enter = if (reduceMotion) {
                EnterTransition.None
            } else {
                fadeIn(tween(durationMillis = MovioMotion.MicroMs, easing = MovioMotion.EasingStandard)) +
                    slideInVertically(tween(durationMillis = MovioMotion.MicroMs, easing = MovioMotion.EasingStandard)) { it / 2 }
            },
            exit = if (reduceMotion) {
                ExitTransition.None
            } else {
                fadeOut(tween(durationMillis = MovioMotion.MicroMs, easing = MovioMotion.EasingStandard)) +
                    slideOutVertically(tween(durationMillis = MovioMotion.MicroMs, easing = MovioMotion.EasingStandard)) { it / 2 }
            },
        ) {
            val current = undo ?: return@AnimatedVisibility
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MovioColors.SurfaceRaised)
                    .padding(horizontal = MovioSpacing.ScreenPadding, vertical = MovioSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when (current) {
                        is KoleksiUndo.WatchlistRemoved -> "Dihapus dari watchlist."
                        is KoleksiUndo.HistoryRemoved -> "Riwayat “${current.titleName}” dihapus."
                    },
                    style = MovioType.BodySmall,
                    color = MovioColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = ::performUndo) {
                    Text(text = "Urungkan", style = MovioType.Label, color = MovioColors.Accent)
                }
            }
        }
    }
}

@Composable
private fun WatchlistTab(
    entries: List<WatchlistEntry>,
    statuses: Map<String, WatchStatus>,
    activeProviderIds: Set<String>?,
    onOpenTitle: (DetailLaunchSnapshot) -> Unit,
    onRemove: (WatchlistEntry) -> Unit,
    onOpenBeranda: () -> Unit,
) {
    if (entries.isEmpty()) {
        EmptyState(
            title = "Belum ada yang disimpan",
            message = "Ketuk Simpan pada halaman judul untuk menyimpannya di sini. Judul yang kamu simpan " +
                "akan tetap ada di sini, bahkan setelah aplikasi ditutup.",
            actionLabel = "Jelajahi Beranda",
            onAction = onOpenBeranda,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    val (available, inactive) = if (activeProviderIds == null) {
        entries to emptyList()
    } else {
        entries.partition { it.providerId == null || it.providerId in activeProviderIds }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = MovioSpacing.ScreenPadding),
    ) {
        items(available, key = { it.titleKey }) { entry ->
            WatchlistRow(
                entry = entry,
                status = statuses[entry.titleKey] ?: WatchStatus.NotWatched,
                sourceInactive = false,
                onOpenTitle = onOpenTitle,
                onRemove = onRemove,
            )
        }
        if (inactive.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(MovioSpacing.Xl))
                Text(text = "Sumber Nonaktif", style = MovioType.Headline, color = MovioColors.TextPrimary)
                Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            }
            items(inactive, key = { it.titleKey }) { entry ->
                WatchlistRow(
                    entry = entry,
                    status = statuses[entry.titleKey] ?: WatchStatus.NotWatched,
                    sourceInactive = true,
                    onOpenTitle = onOpenTitle,
                    onRemove = onRemove,
                )
            }
        }
    }
}

@Composable
private fun WatchlistRow(
    entry: WatchlistEntry,
    status: WatchStatus,
    sourceInactive: Boolean,
    onOpenTitle: (DetailLaunchSnapshot) -> Unit,
    onRemove: (WatchlistEntry) -> Unit,
) {
    val rowInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .movioPressScale(rowInteraction)
            .clickable(interactionSource = rowInteraction, indication = LocalIndication.current) {
                onOpenTitle(
                    DetailLaunchSnapshot(
                        titleKey = entry.titleKey,
                        titleName = entry.titleName,
                        kind = entry.kind,
                        year = entry.year,
                        posterUrl = entry.posterUrl,
                        providerId = entry.providerId,
                        titleUrl = entry.titleUrl,
                    ),
                )
            }
            .padding(vertical = MovioSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PosterImage(
            title = entry.titleName,
            posterUrl = entry.posterUrl,
            year = entry.year,
            modifier = Modifier
                .width(56.dp)
                .height(84.dp),
        )
        Spacer(modifier = Modifier.width(MovioSpacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.titleName,
                style = MovioType.Label,
                color = MovioColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                kindLabel(entry.kind).ifEmpty { null },
                entry.year?.toString(),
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
            Text(
                text = when {
                    sourceInactive -> "Sumber tidak aktif"
                    status is WatchStatus.NotWatched -> "Belum ditonton"
                    status is WatchStatus.Finished -> "Selesai"
                    status is WatchStatus.Watching ->
                        "Sedang ditonton" + (status.episodeLabel?.let { " · $it" } ?: "")
                    else -> ""
                },
                style = MovioType.Caption,
                color = if (sourceInactive) MovioColors.Warning else MovioColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = { onRemove(entry) }) {
            Icon(
                imageVector = CloseIcon,
                contentDescription = "Hapus “${entry.titleName}” dari watchlist",
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun HistoryTab(
    rows: List<HistoryRow>,
    activeProviderIds: Set<String>?,
    onOpenTitle: (DetailLaunchSnapshot) -> Unit,
    onContinueClick: (HistoryRow) -> Unit,
    onRemove: (HistoryRow) -> Unit,
    onOpenBeranda: () -> Unit,
) {
    if (rows.isEmpty()) {
        EmptyState(
            title = "Belum ada riwayat tontonan",
            message = "Judul yang kamu tonton akan muncul di sini, lengkap dengan posisi terakhirmu, " +
                "supaya kamu bisa melanjutkannya kapan saja.",
            actionLabel = "Jelajahi Beranda",
            onAction = onOpenBeranda,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    val (available, inactive) = if (activeProviderIds == null) {
        rows to emptyList()
    } else {
        rows.partition { it.providerId in activeProviderIds }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = MovioSpacing.ScreenPadding),
    ) {
        items(available, key = { it.titleKey }) { row ->
            HistoryRowView(
                row = row,
                sourceInactive = false,
                onOpenTitle = onOpenTitle,
                onContinueClick = onContinueClick,
                onRemove = onRemove,
            )
        }
        if (inactive.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(MovioSpacing.Xl))
                Text(text = "Sumber Nonaktif", style = MovioType.Headline, color = MovioColors.TextPrimary)
                Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            }
            items(inactive, key = { it.titleKey }) { row ->
                HistoryRowView(
                    row = row,
                    sourceInactive = true,
                    onOpenTitle = onOpenTitle,
                    onContinueClick = onContinueClick,
                    onRemove = onRemove,
                )
            }
        }
    }
}

@Composable
private fun HistoryRowView(
    row: HistoryRow,
    sourceInactive: Boolean,
    onOpenTitle: (DetailLaunchSnapshot) -> Unit,
    onContinueClick: (HistoryRow) -> Unit,
    onRemove: (HistoryRow) -> Unit,
) {
    val resumable = ResumePolicy.isResumable(row.positionMs, row.finished)
    val rowInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .movioPressScale(rowInteraction)
            .clickable(interactionSource = rowInteraction, indication = LocalIndication.current) {
                onOpenTitle(
                    DetailLaunchSnapshot(
                        titleKey = row.titleKey,
                        titleName = row.titleName,
                        kind = row.kind,
                        year = row.year,
                        posterUrl = row.posterUrl,
                        providerId = row.providerId,
                        titleUrl = row.titleUrl,
                    ),
                )
            }
            .padding(vertical = MovioSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PosterImage(
            title = row.titleName,
            posterUrl = row.posterUrl,
            year = row.year,
            modifier = Modifier
                .width(56.dp)
                .height(84.dp),
        )
        Spacer(modifier = Modifier.width(MovioSpacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.titleName,
                style = MovioType.Label,
                color = MovioColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val episodePart = if ((row.episodeCount ?: 0) > 1 || row.episodeIndex > 0 || row.episodeNumber != null) {
                "Episode ${row.episodeNumber ?: (row.episodeIndex + 1)} · "
            } else {
                ""
            }
            Text(
                text = when {
                    sourceInactive -> "Sumber tidak aktif"
                    row.finished -> "Selesai"
                    else -> episodePart + LibraryFormat.clock(row.positionMs) +
                        (LibraryFormat.remainingLabel(row.positionMs, row.durationMs)?.let { " · $it" } ?: "")
                },
                style = MovioType.Caption,
                color = if (sourceInactive) MovioColors.Warning else MovioColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "dari ${row.providerName}",
                style = MovioType.Caption,
                color = MovioColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (resumable && !sourceInactive) {
                TextButton(onClick = { onContinueClick(row) }) {
                    Text(text = "Lanjutkan", style = MovioType.Label, color = MovioColors.Accent)
                }
            }
        }
        IconButton(onClick = { onRemove(row) }) {
            Icon(
                imageVector = CloseIcon,
                contentDescription = "Hapus riwayat “${row.titleName}”",
                modifier = Modifier.size(18.dp),
            )
        }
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
            RuntimeState.Loading -> ProviderSkeleton(embedded = true)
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
