@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package id.movio.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import id.movio.app.ui.components.movioTabContentClearance
import id.movio.app.ui.components.BackupCodeIcon
import id.movio.app.ui.components.ChevronRightIcon
import id.movio.app.ui.components.EmptyState
import id.movio.app.ui.components.MoreDotsIcon
import id.movio.app.ui.components.MovioTabHeader
import id.movio.app.ui.components.PosterCoverBadges
import id.movio.app.ui.components.PosterImage
import id.movio.app.ui.components.SapuanDialog
import id.movio.app.ui.components.SapuanSheet
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioType
import id.movio.domain.HistoryRow
import id.movio.domain.HomeBadge
import id.movio.domain.HomeTitleNormalizer
import id.movio.domain.LibraryFormat
import id.movio.domain.ResumePolicy
import id.movio.domain.TitleKind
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
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameField by remember { mutableStateOf("") }
    var renameError by remember { mutableStateOf<String?>(null) }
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

    val bottomClearance = movioTabContentClearance(hasMiniPlayer = PlayerSession.sessionTitle != null)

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
                onRenameProfile = {
                    renameField = profileName
                    renameError = null
                    showRenameDialog = true
                },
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
                                    showProgressBar = true,
                                    onClick = { onContinueClick(row) },
                                    onMenu = { menuHistory = row },
                                )
                            }
                        }

                        item(key = "all_hdr") {
                            Text(
                                text = "Riwayat",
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
                                showProgressBar = false,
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
                        title = "Belum ada yang disimpan",
                        message = "Ketuk tombol Simpan di halaman judul mana pun — judul itu akan menunggumu di tab Tersimpan.",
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
        val clean = HomeTitleNormalizer.parse(row.titleName).cleanTitle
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
                SheetActionItem("Hapus dari Riwayat") {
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
        val clean = HomeTitleNormalizer.parse(entry.titleName).cleanTitle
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
                SheetActionItem("Hapus dari Tersimpan") {
                    menuSaved = null
                    scope.launch {
                        LibraryRuntime.read(context) { it.removeFromWatchlist(entry.titleKey) }
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        SapuanDialog(
            onDismissRequest = { showRenameDialog = false },
            title = "Ubah Nama Profil",
            confirmLabel = "Simpan",
            onConfirm = {
                scope.launch {
                    val err = runCatching {
                        IdentityRuntime.read(context) { it.rename(renameField) }
                    }.getOrElse { "Nama belum tersimpan. Coba lagi." }
                    if (err == null) {
                        profileName = renameField.trim().ifBlank { profileName }
                        showRenameDialog = false
                    } else {
                        renameError = err
                    }
                }
            },
        ) {
            Column {
                OutlinedTextField(
                    value = renameField,
                    onValueChange = { if (it.length <= 60) { renameField = it; renameError = null } },
                    singleLine = true,
                    placeholder = {
                        Text(text = "Nama tampilan", style = MovioType.Body, color = MovioColors.TextMuted)
                    },
                    textStyle = MovioType.Body.copy(color = MovioColors.TextPrimary),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MovioColors.Accent,
                        unfocusedBorderColor = MovioColors.LineStrong,
                        cursorColor = MovioColors.Accent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                renameError?.let { msg ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = msg, style = MovioType.BodySmall, color = MovioColors.TextValue)
                }
            }
        }
    }
}

@Composable
private fun LocalProfileCard(
    displayName: String,
    onRenameProfile: () -> Unit,
    onOpenKodeCadangan: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(shape)
            .background(MovioColors.Surface)
            .border(1.dp, MovioColors.SurfaceChip, shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onRenameProfile)
                .padding(horizontal = 14.dp, vertical = 14.dp),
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
                    text = "Profil lokal — tanpa akun, tersimpan di perangkat ini",
                    style = MovioType.Caption,
                    color = MovioColors.TextSecondary,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = ChevronRightIcon,
                contentDescription = "Ubah nama profil",
                tint = MovioColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }

        HorizontalDivider(color = MovioColors.Line)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenKodeCadangan)
                .padding(horizontal = 14.dp, vertical = 12.dp),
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
                    text = "Simpan & pulihkan profil dan koleksimu",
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
    showProgressBar: Boolean,
    onClick: () -> Unit,
    onMenu: () -> Unit,
) {
    val context = LocalContext.current
    val parsed = remember(row.titleName) { HomeTitleNormalizer.parse(row.titleName, "id") }
    val cleanTitle = parsed.cleanTitle
    val epNum = row.episodeNumber ?: (row.episodeIndex + 1).takeIf { row.kind != TitleKind.MOVIE }
    val framePath = remember(row.titleKey, epNum, row.episodeIndex) {
        EpisodeFrameStore.framePathFor(context, row.titleKey, epNum, row.episodeIndex)
    }
    val hasActiveProgress = showProgressBar && !row.finished && row.positionMs > 0L && row.durationMs > 0L
    val progress = if (hasActiveProgress) {
        (row.positionMs.toFloat() / row.durationMs.toFloat()).coerceIn(0.03f, 0.99f)
    } else {
        0f
    }
    val statusText = when {
        row.finished -> if (epNum != null) "Selesai — Ep. $epNum" else "Selesai"
        row.durationMs > row.positionMs && row.positionMs > 0L -> {
            val mins = ((row.durationMs - row.positionMs) / 60_000L).coerceAtLeast(1)
            "Sisa $mins mnt"
        }
        row.positionMs > 0L -> "Dilanjutkan dari ${LibraryFormat.clock(row.positionMs)}"
        epNum != null -> "Ep. $epNum"
        else -> "Diputar"
    }
    val thumbBadge = HomeBadge(
        leftLabel = if (!row.finished && showProgressBar) epNum?.let { "Ep. $it" } else null,
        rightLabel = if (parsed.isDub || row.providerName.equals("Dubbindo", ignoreCase = true)) {
            "DUB"
        } else if (epNum != null) {
            "SUB"
        } else {
            null
        },
        rightIsWhiteSub = !(parsed.isDub || row.providerName.equals("Dubbindo", ignoreCase = true)),
    )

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
            PosterCoverBadges(badge = thumbBadge)
            if (hasActiveProgress) {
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
                color = if (row.finished) MovioColors.TextMuted else MovioColors.TextSecondary,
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
    val parsed = remember(entry.titleName) { HomeTitleNormalizer.parse(entry.titleName, "id") }
    val cleanTitle = parsed.cleanTitle
    val badge = HomeBadge(
        leftLabel = parsed.episodeBadge,
        rightLabel = if (parsed.isDub) "DUB" else if (parsed.isSub || entry.kind == TitleKind.ANIME) "SUB" else null,
        rightIsWhiteSub = !parsed.isDub && (parsed.isSub || entry.kind == TitleKind.ANIME),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onMore,
            ),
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
            PosterCoverBadges(badge = badge)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = cleanTitle,
            style = MovioType.CardTitle,
            color = MovioColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SheetActionItem(
    label: String,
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
            color = MovioColors.TextPrimary,
        )
    }
}
