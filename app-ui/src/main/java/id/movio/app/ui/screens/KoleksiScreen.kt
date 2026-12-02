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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.data.EpisodeFrameStore
import id.movio.app.data.IdentityRuntime
import id.movio.app.data.LibraryRuntime
import id.movio.app.data.SapuanLogic
import id.movio.app.player.DetailLaunchSnapshot
import id.movio.app.player.PlayerSession
import id.movio.app.ui.components.BackupCodeIcon
import id.movio.app.ui.components.ChevronRightIcon
import id.movio.app.ui.components.EmptyState
import id.movio.app.ui.components.MoreDotsIcon
import id.movio.app.ui.components.MovioTabHeader
import id.movio.app.ui.components.PosterImage
import id.movio.app.ui.components.SapuanSheet
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioType
import id.movio.domain.HistoryRow
import id.movio.domain.LibraryFormat
import id.movio.domain.ResumePolicy
import id.movio.domain.TitleKind
import id.movio.domain.TitleNameCleaner
import id.movio.domain.WatchlistEntry
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun KoleksiScreen(
    showAdult: Boolean,
    onOpenBeranda: () -> Unit,
    onOpenSearch: () -> Unit = onOpenBeranda,
    onOpenTitle: (DetailLaunchSnapshot) -> Unit,
    onContinueClick: (HistoryRow) -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenKodeCadangan: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Riwayat, 1 = Tersimpan
    var watchlist by remember { mutableStateOf<List<WatchlistEntry>>(emptyList()) }
    var history by remember { mutableStateOf<List<HistoryRow>>(emptyList()) }
    var profileName by remember { mutableStateOf("Penonton") }
    var undoDeletedTitle by remember { mutableStateOf<Pair<String, String>?>(null) }
    var menuHistory by remember { mutableStateOf<HistoryRow?>(null) }
    var menuSaved by remember { mutableStateOf<WatchlistEntry?>(null) }

    val libVersion by LibraryRuntime.version.collectAsState()
    val identityVersion by IdentityRuntime.version.collectAsState()

    LaunchedEffect(libVersion, showAdult) {
        val data = LibraryRuntime.read(context) { repo ->
            repo.watchlist() to repo.historyTitles()
        }
        watchlist = data.first.filter { it.kind != TitleKind.ADULT || showAdult }
        history = data.second.filter { it.kind != TitleKind.ADULT || showAdult }
    }

    LaunchedEffect(identityVersion) {
        profileName = runCatching {
            IdentityRuntime.read(context) { it.profile().displayName }
        }.getOrDefault("Penonton")
    }

    undoDeletedTitle?.let {
        LaunchedEffect(it) {
            delay(5_000)
            undoDeletedTitle = null
        }
    }

    val bottomClearance = if (PlayerSession.sessionTitle != null) 172.dp else 104.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MovioColors.Bg),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MovioTabHeader(title = "Koleksi", onOpenSettings = onOpenSettings)

            // Kartu profil lokal + Kode Cadangan (sesuai specimen-koleksi.html).
            LocalProfileCard(
                displayName = profileName,
                onOpenKodeCadangan = onOpenKodeCadangan,
            )

            // Dua tab terpisah tanpa Favorit: Riwayat | Tersimpan.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(MovioRadius.Chip))
                    .background(MovioColors.SurfaceRaised)
                    .border(1.dp, MovioColors.LineStrong, RoundedCornerShape(MovioRadius.Chip))
                    .padding(4.dp),
            ) {
                listOf("Riwayat", "Tersimpan").forEachIndexed { idx, label ->
                    val active = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(MovioRadius.Chip))
                            .background(if (active) MovioColors.ActivePill else Color.Transparent)
                            .clickable { selectedTab = idx },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MovioType.HeroMeta,
                            color = if (active) MovioColors.OnActivePill else MovioColors.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                if (history.isEmpty()) {
                    EmptyState(
                        title = "Belum ada riwayat tontonan",
                        message = "Tontonan yang sempat kamu putar akan muncul di sini supaya gampang dilanjutkan kapan saja.",
                        actionLabel = "Jelajahi Beranda",
                        onAction = onOpenBeranda,
                    )
                } else {
                    val resumeRows = remember(history) {
                        history.filter { !it.finished && ResumePolicy.isResumable(it.positionMs, false) }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomClearance),
                    ) {
                        if (resumeRows.isNotEmpty()) {
                            item(key = "lanjut_hdr") {
                                Text(
                                    text = "Lanjutkan",
                                    style = MovioType.TitleSection,
                                    color = MovioColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                )
                            }
                            items(resumeRows, key = { "cw|${it.titleKey}|${it.episodeIndex}" }) { row ->
                                HistoryItemRow(
                                    row = row,
                                    onClick = { onContinueClick(row) },
                                    onMenu = { menuHistory = row },
                                )
                            }
                        }

                        item(key = "all_hdr") {
                            Text(
                                text = "Semua Riwayat",
                                style = MovioType.TitleSection,
                                color = MovioColors.TextPrimary,
                                modifier = Modifier.padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = if (resumeRows.isNotEmpty()) 16.dp else 6.dp,
                                    bottom = 6.dp,
                                ),
                            )
                        }
                        items(history, key = { "h|${it.titleKey}|${it.episodeIndex}" }) { row ->
                            HistoryItemRow(
                                row = row,
                                onClick = { onContinueClick(row) },
                                onMenu = { menuHistory = row },
                            )
                        }
                        item(key = "nav_pad") {
                            Spacer(modifier = Modifier.navigationBarsPadding())
                        }
                    }
                }
            } else {
                if (watchlist.isEmpty()) {
                    EmptyState(
                        title = "Belum ada tontonan tersimpan",
                        message = "Ketuk tombol Simpan pada halaman judul atau Beranda untuk menyimpannya ke sini.",
                        actionLabel = "Cari Tontonan",
                        onAction = onOpenSearch,
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomClearance),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(watchlist, key = { "w|${it.titleKey}" }) { entry ->
                            SavedGridItem(
                                entry = entry,
                                onClick = {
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
                                },
                                onMore = { menuSaved = entry },
                            )
                        }
                        item(span = { GridItemSpan(maxLineSpan) }, key = "nav_pad") {
                            Spacer(modifier = Modifier.navigationBarsPadding())
                        }
                    }
                }
            }
        }

        undoDeletedTitle?.let { (key, cleanTitle) ->
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 96.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(MovioRadius.Card))
                    .background(MovioColors.SurfaceRaised)
                    .border(1.dp, MovioColors.LineSheet, RoundedCornerShape(MovioRadius.Card))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "\"$cleanTitle\" dihapus dari riwayat.",
                    style = MovioType.BodySmall,
                    color = MovioColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Urungkan",
                    style = MovioType.Label,
                    color = MovioColors.Accent,
                    modifier = Modifier.clickable {
                        undoDeletedTitle = null
                        scope.launch {
                            LibraryRuntime.read(context) { it.undoDeleteHistoryTitle(key) }
                        }
                    },
                )
            }
        }
    }

    menuHistory?.let { row ->
        val clean = TitleNameCleaner.clean(row.titleName).name
        SapuanSheet(onDismissRequest = { menuHistory = null }, title = clean) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                SheetActionItem("Buka Halaman Detail") {
                    menuHistory = null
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
                SheetActionItem("Hapus dari Riwayat", destructiveText = true) {
                    menuHistory = null
                    scope.launch {
                        LibraryRuntime.read(context) { it.deleteHistoryTitle(row.titleKey) }
                        undoDeletedTitle = row.titleKey to clean
                    }
                }
            }
        }
    }

    menuSaved?.let { entry ->
        val clean = TitleNameCleaner.clean(entry.titleName).name
        SapuanSheet(onDismissRequest = { menuSaved = null }, title = clean) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                SheetActionItem("Buka Halaman Detail") {
                    menuSaved = null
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
                SheetActionItem("Hapus dari Tersimpan", destructiveText = true) {
                    menuSaved = null
                    scope.launch {
                        LibraryRuntime.read(context) { it.removeFromWatchlist(entry.titleKey) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalProfileCard(
    displayName: String,
    onOpenKodeCadangan: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(shape)
            .background(MovioColors.Surface)
            .border(1.dp, MovioColors.SurfaceChip, shape)
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MovioColors.SurfaceChip),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = SapuanLogic.castInitials(displayName),
                    style = MovioType.TitleHeader,
                    color = MovioColors.TextPrimary,
                )
            }
            Spacer(modifier = Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    style = MovioType.Headline,
                    color = MovioColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Profil lokal di perangkat ini",
                    style = MovioType.Caption,
                    color = MovioColors.TextSecondary,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(0.dp, Color.Transparent)
                .clickable(onClick = onOpenKodeCadangan)
                .padding(top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = BackupCodeIcon,
                contentDescription = null,
                tint = MovioColors.TextValue,
                modifier = Modifier.size(19.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Kode Cadangan",
                    style = MovioType.CardTitle,
                    color = MovioColors.TextPrimary,
                )
                Text(
                    text = "Ekspor & pulihkan profil tanpa akun awan",
                    style = MovioType.Caption,
                    color = MovioColors.TextSecondary,
                )
            }
            Icon(
                imageVector = ChevronRightIcon,
                contentDescription = null,
                tint = MovioColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun HistoryItemRow(
    row: HistoryRow,
    onClick: () -> Unit,
    onMenu: () -> Unit,
) {
    val context = LocalContext.current
    val cleanTitle = remember(row.titleName) { TitleNameCleaner.clean(row.titleName).name }
    val epNum = row.episodeNumber ?: (row.episodeIndex + 1).takeIf { row.kind != TitleKind.MOVIE }
    val framePath = remember(row.titleKey, epNum, row.episodeIndex) {
        EpisodeFrameStore.framePathFor(context, row.titleKey, epNum, row.episodeIndex)
    }
    val progress = if (row.durationMs > 0L) {
        (row.positionMs.toFloat() / row.durationMs.toFloat()).coerceIn(0.03f, 1f)
    } else {
        0.1f
    }
    val statusText = when {
        row.finished -> listOfNotNull(epNum?.let { "Ep. $it" }, "Selesai").joinToString(" • ")
        row.durationMs > row.positionMs -> {
            val mins = ((row.durationMs - row.positionMs) / 60_000L).coerceAtLeast(1)
            listOfNotNull(epNum?.let { "Ep. $it" }, "Sisa $mins mnt").joinToString(" • ")
        }
        else -> listOfNotNull(epNum?.let { "Ep. $it" }, LibraryFormat.clock(row.positionMs)).joinToString(" • ")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 120.dp, height = 68.dp)
                .clip(RoundedCornerShape(MovioRadius.EpisodeThumb))
                .border(0.5.dp, MovioColors.Line, RoundedCornerShape(MovioRadius.EpisodeThumb)),
        ) {
            PosterImage(
                title = cleanTitle,
                posterUrl = row.posterUrl,
                localFilePath = framePath,
                year = row.year,
                showMachineText = false,
                forceCrop = true,
                cornerRadius = MovioRadius.EpisodeThumb,
                modifier = Modifier.fillMaxSize(),
            )
            if (!row.finished) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.25f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .background(MovioColors.Accent),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = cleanTitle,
                style = MovioType.CardTitle,
                color = MovioColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = statusText,
                style = MovioType.CardState,
                color = if (row.finished) MovioColors.Success else MovioColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onMenu) {
            Icon(
                imageVector = MoreDotsIcon,
                contentDescription = "Pilihan untuk $cleanTitle",
                tint = MovioColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SavedGridItem(
    entry: WatchlistEntry,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val cleanTitle = remember(entry.titleName) { TitleNameCleaner.clean(entry.titleName).name }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .border(0.5.dp, MovioColors.Line, RoundedCornerShape(MovioRadius.Poster)),
        ) {
            PosterImage(
                title = cleanTitle,
                posterUrl = entry.posterUrl,
                year = entry.year,
                forceCrop = true,
                cornerRadius = MovioRadius.Poster,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = cleanTitle,
                style = MovioType.CardTitle,
                color = MovioColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clickable(onClick = onMore),
                contentAlignment = Alignment.TopEnd,
            ) {
                Icon(
                    imageVector = MoreDotsIcon,
                    contentDescription = "Pilihan",
                    tint = MovioColors.TextMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SheetActionItem(
    label: String,
    destructiveText: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MovioRadius.Button))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MovioType.ActionLabel,
            color = if (destructiveText) Color(0xFFE3786E) else MovioColors.TextPrimary,
        )
    }
}
