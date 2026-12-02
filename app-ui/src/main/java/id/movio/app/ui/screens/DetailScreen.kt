package id.movio.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.data.CatalogReadiness
import id.movio.app.data.CatalogRuntime
import id.movio.app.data.CompanionCallException
import id.movio.app.data.LibraryRuntime
import id.movio.app.data.SubtitleProbe
import id.movio.app.data.UserFacingError
import id.movio.app.player.DetailLaunchStore
import id.movio.app.player.PlayerRequestFactory
import id.movio.app.ui.components.movioPressScale
import id.movio.app.ui.components.AlertIcon
import id.movio.app.ui.components.BookmarkIcon
import id.movio.app.ui.components.ChevronLeftIcon
import id.movio.app.ui.components.PlayIcon
import id.movio.app.ui.components.PosterImage
import id.movio.app.ui.components.kindLabel
import id.movio.app.ui.components.languageLabel
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioScrim
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.EpisodeMatcher
import id.movio.domain.EpisodeNormalizer
import id.movio.domain.HistoryRow
import id.movio.domain.LibraryFormat
import id.movio.domain.LoadDeadlines
import id.movio.domain.ResumePolicy
import id.movio.domain.SourceTitle
import id.movio.domain.SubtitleState
import id.movio.domain.TitleDetailData
import id.movio.domain.TitleGrouper
import id.movio.domain.TitleKind
import id.movio.domain.WatchlistEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private sealed interface DetailUi {
    data object Loading : DetailUi
    data class Loaded(
        val detail: TitleDetailData,
        val providerName: String,
        val siblings: List<SourceTitle>,
    ) : DetailUi
    data class Failed(val reason: String, val empty: Boolean) : DetailUi

    /** Sumber terakhir judul ini tidak lagi terdaftar: tampilkan snapshot + jalan keluar. */
    data class Nonaktif(val alternative: SourceTitle?) : DetailUi
}

private sealed interface ProbeUi {
    data object Idle : ProbeUi
    data object Probing : ProbeUi
    data class Done(val probe: SubtitleProbe) : ProbeUi
}

/**
 * Detail judul: backdrop 16:9 dengan tombol putar di tengah, judul dan
 * meta, baris Putar yang selalu mendahului sinopsis, kartu sumber sejajar,
 * keterangan subtitle yang dibuktikan dari sumbernya, dan daftar episode
 * berlabel hasil normalisasi domain.
 *
 * Anggaran tampilan (batas keras di komponen): judul maks 3 baris, meta 1 baris,
 * sinopsis pratinjau maks 4 baris, judul baris episode maks 1 baris.
 */
@Composable
fun DetailScreen(
    providerId: String,
    url: String,
    title: String,
    posterUrl: String?,
    onBack: () -> Unit,
    onPlay: (id.movio.app.player.PlayerRequest) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf(providerId to url) }
    var loadKey by remember { mutableIntStateOf(0) }
    var ui by remember { mutableStateOf<DetailUi>(DetailUi.Loading) }
    var selectedData by remember { mutableStateOf<String?>(null) }
    var probe by remember { mutableStateOf<ProbeUi>(ProbeUi.Idle) }
    var synopsisExpanded by remember(source) { mutableStateOf(false) }
    // Keadaan perpustakaan untuk judul yang sedang dimuat: kunci
    // identitasnya diketahui sesudah detail tiba; snapshot peluncuran
    // (dari Koleksi) memberi konteks sebelum itu.
    val launchSnapshot = remember(providerId, url) { DetailLaunchStore.matching(providerId, url) }
    var saved by remember { mutableStateOf(false) }
    var rememberedProviderId by remember { mutableStateOf<String?>(null) }
    var historyRows by remember { mutableStateOf<List<HistoryRow>>(emptyList()) }
    val libVersion by LibraryRuntime.version.collectAsState()

    fun loadLibraryState(key: String, seriesKey: String, kind: TitleKind) {
        scope.launch {
            val state = LibraryRuntime.read(context) { repo ->
                Triple(
                    repo.isWatchlisted(key),
                    repo.resolveTaste(key, seriesKey, kind).providerId,
                    repo.historyForTitle(key),
                )
            }
            saved = state.first
            rememberedProviderId = state.second
            historyRows = state.third
        }
    }

    LaunchedEffect(source, loadKey) {
        ui = DetailUi.Loading
        probe = ProbeUi.Idle
        selectedData = null
        ui = try {
            val detail = CatalogReadiness.load(
                context = context,
                deadlineMs = LoadDeadlines.forDetail(),
            ) {
                CatalogRuntime.repository(context).loadDetail(source.first, source.second)
            }
            val repo = CatalogRuntime.repository(context)
            val siblings = repo.siblingsOf(source.first, source.second)
            val providerName = siblings.firstOrNull { it.providerId == source.first }?.providerName
                ?: repo.providersInfo().firstOrNull { it.id == source.first }?.name
                ?: source.first
            selectedData = detail.dataUrl ?: detail.episodes.firstOrNull()?.data
            DetailUi.Loaded(detail, providerName, siblings)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sama seperti Beranda: kegagalan muatan memicu pemulihan
            // runtime, bukan hanya menampilkan keadaan gagal.
            id.movio.app.runtime.RuntimeRecovery.requestRecovery(context)
            // Sumber yang tidak lagi terdaftar bukanlah kegagalan muat
            // biasa: judul ini dikenal dari perpustakaan, sumbernya saja
            // yang sudah tidak aktif — tampilkan keadaan khususnya.
            val repo = CatalogRuntime.repository(context)
            val registered = runCatching {
                repo.providersInfo().any { it.id == source.first }
            }.getOrDefault(true)
            if (!registered) {
                val alternative = launchSnapshot?.let { snap ->
                    repo.groupFor(snap.titleKey)?.sources?.firstOrNull { it.providerId != source.first }
                        ?: repo.groupByName(snap.titleName)?.sources?.firstOrNull { it.providerId != source.first }
                } ?: repo.siblingsOf(source.first, source.second)
                    .firstOrNull { it.providerId != source.first }
                DetailUi.Nonaktif(alternative)
            } else {
                DetailUi.Failed(
                    reason = UserFacingError.message(e, "Detail belum bisa dimuat."),
                    empty = (e as? CompanionCallException)?.code == "EMPTY_DETAIL",
                )
            }
        }
    }

    LaunchedEffect(selectedData, source) {
        val data = selectedData ?: return@LaunchedEffect
        probe = ProbeUi.Probing
        probe = try {
            ProbeUi.Done(CatalogRuntime.repository(context).probeSubtitles(source.first, data))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            ProbeUi.Done(SubtitleProbe(SubtitleState.Unknown, linkCount = 0, failed = true))
        }
    }

    when (val s = ui) {
        DetailUi.Loading -> id.movio.app.ui.components.DetailSkeleton()
        is DetailUi.Failed -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(MovioSpacing.ScreenPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = AlertIcon,
                contentDescription = null,
                tint = MovioColors.Warning,
                modifier = Modifier.size(40.dp),
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            Text(
                text = if (s.empty) "Judul ini tidak bisa dibuka" else "Detail belum bisa dimuat",
                style = MovioType.Headline,
                color = MovioColors.TextPrimary,
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            Text(
                text = if (s.empty) {
                    "Sumber ini tidak mengembalikan detail untuk judul ini. Coba lagi sebentar lagi."
                } else {
                    s.reason
                },
                style = MovioType.Body,
                color = MovioColors.TextSecondary,
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
            Button(
                onClick = { loadKey++ },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MovioColors.Accent,
                    contentColor = MovioColors.OnAccent,
                ),
            ) {
                Text(text = "Coba lagi", style = MovioType.Label)
            }
            TextButton(onClick = onBack) {
                Text(text = "Kembali", style = MovioType.Label, color = MovioColors.TextSecondary)
            }
        }
        is DetailUi.Nonaktif -> {
            val snapshot = launchSnapshot
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = MovioSpacing.Xxl),
            ) {
                item {
                    DetailBackdrop(
                        title = snapshot?.titleName ?: title,
                        posterUrl = posterUrl,
                        year = snapshot?.year,
                        canPlay = false,
                        onBack = onBack,
                        onPlay = {},
                    )
                }
                item {
                    Column(modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding)) {
                        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                        Text(
                            text = snapshot?.titleName ?: title,
                            style = MovioType.DisplayLarge,
                            color = MovioColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOfNotNull(
                            snapshot?.year?.toString(),
                            snapshot?.let { kindLabel(it.kind).ifEmpty { null } },
                        ).joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                            Text(
                                text = meta,
                                style = MovioType.BodySmall,
                                color = MovioColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                        Text(
                            text = "Sumber terakhir judul ini sedang tidak aktif, jadi daftar episode dan " +
                                "tombol putarnya belum bisa ditampilkan. Judul ini tetap tersimpan di " +
                                "koleksimu dan bisa dibuka lagi begitu sumbernya aktif kembali.",
                            style = MovioType.Body,
                            color = MovioColors.TextSecondary,
                        )
                        if (s.alternative != null) {
                            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                            Button(
                                onClick = { source = s.alternative.providerId to s.alternative.url },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MovioColors.Accent,
                                    contentColor = MovioColors.OnAccent,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp),
                            ) {
                                Text(text = "Coba Sumber Lain", style = MovioType.Label)
                            }
                        }
                        Spacer(modifier = Modifier.height(MovioSpacing.Md))
                        TextButton(onClick = onBack) {
                            Text(text = "Kembali", style = MovioType.Label, color = MovioColors.TextSecondary)
                        }
                    }
                }
            }
        }
        is DetailUi.Loaded -> {
            val detail = s.detail
            val playData = selectedData
            val selectedIndex = detail.episodes.indexOfFirst { it.data == playData }
            val titleKey = TitleGrouper.keyFor(detail.name, detail.kind, detail.year)
            val seriesKey = TitleGrouper.seriesKeyFor(detail.name, detail.kind)
            val cleanedName = id.movio.domain.TitleNameCleaner.clean(detail.name).name
            LaunchedEffect(titleKey, libVersion) {
                loadLibraryState(titleKey, seriesKey, detail.kind)
            }
            LaunchedEffect(titleKey) {
                // Poster/nama tersimpan disegarkan dari sumber hidup yang
                // baru saja menjawab — snapshot lama tidak dibiarkan basi.
                runCatching {
                    LibraryRuntime.read(context) { it.refreshSnapshots(titleKey, cleanedName, posterUrl) }
                }
            }
            val playWith: (String) -> Unit = { data ->
                // Memutar dari sumber ini adalah pilihan sumber yang
                // eksplisit: catat ke ingatan selera judul ini.
                scope.launch(Dispatchers.IO) {
                    runCatching {
                        LibraryRuntime.repository(context).recordTasteChoice(
                            titleKey = titleKey,
                            seriesKey = seriesKey,
                            isSeries = detail.kind == TitleKind.SERIES || detail.kind == TitleKind.ANIME ||
                                detail.kind == TitleKind.ASIAN_DRAMA || detail.kind == TitleKind.CARTOON,
                            providerId = source.first,
                        )
                    }
                }
                onPlay(
                    PlayerRequestFactory.build(
                        detail = detail,
                        providerId = source.first,
                        providerName = s.providerName,
                        data = data,
                        siblings = s.siblings,
                        posterUrl = posterUrl,
                        detailUrl = source.second,
                    ),
                )
            }
            val play: () -> Unit = { if (playData != null) playWith(playData) }
            val toggleSave: () -> Unit = {
                scope.launch {
                    LibraryRuntime.read(context) { repo ->
                        if (saved) {
                            repo.removeFromWatchlist(titleKey)
                        } else {
                            repo.addToWatchlist(
                                WatchlistEntry(
                                    titleKey = titleKey,
                                    titleName = cleanedName,
                                    kind = detail.kind,
                                    year = detail.year,
                                    posterUrl = posterUrl,
                                    providerId = source.first,
                                    titleUrl = source.second,
                                    addedSeq = 0L,
                                ),
                            )
                        }
                    }
                    saved = !saved
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = MovioSpacing.Xxl),
            ) {
                item {
                    DetailBackdrop(
                        title = detail.name,
                        posterUrl = posterUrl,
                        year = detail.year,
                        canPlay = playData != null,
                        onBack = onBack,
                        onPlay = play,
                    )
                }
                item {
                    Column(modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding)) {
                        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                        Text(
                            text = id.movio.domain.TitleNameCleaner.clean(detail.name).name,
                            style = MovioType.DisplayLarge,
                            color = MovioColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOfNotNull(
                            detail.year?.toString(),
                            kindLabel(detail.kind).ifEmpty { null },
                            detail.showStatus,
                        ).joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                            Text(
                                text = meta,
                                style = MovioType.BodySmall,
                                color = MovioColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                // Baris Putar selalu mendahului sinopsis: isi sepanjang apa pun
                // tidak pernah menggeser tombol putar keluar jangkauan awal.
                item {
                    Column(modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding)) {
                        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                        if (playData != null) {
                            val playLabel = if (detail.episodes.size > 1 && selectedIndex > 0) {
                                val number = EpisodeNormalizer.display(
                                    seriesName = detail.name,
                                    episode = detail.episodes[selectedIndex],
                                    fallbackNumber = selectedIndex + 1,
                                ).number ?: (selectedIndex + 1)
                                "Putar Episode $number"
                            } else {
                                "Putar"
                            }
                            Button(
                                onClick = play,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MovioColors.Accent,
                                    contentColor = MovioColors.OnAccent,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp),
                            ) {
                                Text(text = playLabel, style = MovioType.Label)
                            }
                        } else {
                            Text(
                                text = "Sumber ini tidak menyediakan tautan putar untuk judul ini.",
                                style = MovioType.Body,
                                color = MovioColors.TextSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.height(MovioSpacing.Md))
                        Button(
                            onClick = toggleSave,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (saved) MovioColors.Accent else MovioColors.SurfaceRaised,
                                contentColor = if (saved) MovioColors.OnAccent else MovioColors.TextPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp),
                        ) {
                            Icon(
                                imageVector = BookmarkIcon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                            Text(text = if (saved) "Tersimpan" else "Simpan", style = MovioType.Label)
                        }
                    }
                }
                val plot = detail.plot
                if (!plot.isNullOrBlank()) {
                    item {
                        var overflowed by remember(source, plot) { mutableStateOf(false) }
                        Column(modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding)) {
                            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                            Text(
                                text = plot,
                                style = MovioType.Body,
                                color = MovioColors.TextPrimary,
                                maxLines = if (synopsisExpanded) Int.MAX_VALUE else 4,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = { result ->
                                    if (!synopsisExpanded) overflowed = result.hasVisualOverflow
                                },
                            )
                            if (overflowed || synopsisExpanded) {
                                TextButton(onClick = { synopsisExpanded = !synopsisExpanded }) {
                                    Text(
                                        text = if (synopsisExpanded) "Tampilkan lebih sedikit" else "Baca selengkapnya",
                                        style = MovioType.Label,
                                        color = MovioColors.Accent,
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    Column(modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding)) {
                        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
                        Text(text = "Sumber", style = MovioType.Label, color = MovioColors.TextSecondary)
                        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                        if (s.siblings.isEmpty()) {
                            Text(
                                text = s.providerName,
                                style = MovioType.Body,
                                color = MovioColors.TextPrimary,
                            )
                        }
                    }
                }
                if (s.siblings.isNotEmpty()) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = MovioSpacing.ScreenPadding),
                            horizontalArrangement = Arrangement.spacedBy(MovioSpacing.Md),
                        ) {
                            items(s.siblings, key = { "${it.providerId}|${it.url}" }) { sib ->
                                SourceCard(
                                    sibling = sib,
                                    active = sib.providerId == source.first && sib.url == source.second,
                                    remembered = sib.providerId == rememberedProviderId,
                                    onClick = { source = sib.providerId to sib.url },
                                )
                            }
                        }
                    }
                }
                item {
                    Column(modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding)) {
                        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
                        Text(text = "Subtitle", style = MovioType.Label, color = MovioColors.TextSecondary)
                        Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                        Text(
                            text = subtitleText(probe),
                            style = MovioType.Body,
                            color = MovioColors.TextPrimary,
                        )
                    }
                }
                if (detail.episodes.isNotEmpty()) {
                    item {
                        Column(modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding)) {
                            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
                            Text(
                                text = "Episode (${detail.episodes.size})",
                                style = MovioType.Headline,
                                color = MovioColors.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                            Text(
                                text = "Ketuk episode untuk langsung memutarnya.",
                                style = MovioType.Caption,
                                color = MovioColors.TextSecondary,
                            )
                            Spacer(modifier = Modifier.height(MovioSpacing.Md))
                        }
                    }
                    itemsIndexed(detail.episodes, key = { index, ep -> "$index|${ep.data}" }) { index, ep ->
                        val epNumber = EpisodeNormalizer.display(
                            seriesName = detail.name,
                            episode = ep,
                            fallbackNumber = index + 1,
                        ).number
                        val epRow = (
                            historyRows.firstOrNull { it.episodeNumber != null && it.episodeNumber == epNumber }
                                ?: historyRows.firstOrNull { it.episodeIndex == index }
                            )?.takeIf { EpisodeMatcher.positionApplies(it.episodeNumber, epNumber) }
                        val epStatus = when {
                            epRow == null -> null
                            epRow.finished -> "Selesai" to true
                            ResumePolicy.isResumable(epRow.positionMs, finished = false) ->
                                "Dilanjutkan dari ${LibraryFormat.clock(epRow.positionMs)}" to false
                            else -> null
                        }
                        EpisodeRow(
                            detail = detail,
                            episode = ep,
                            index = index,
                            selected = ep.data == selectedData,
                            seriesPosterUrl = posterUrl,
                            statusText = epStatus?.first,
                            statusDone = epStatus?.second == true,
                            onClick = {
                                selectedData = ep.data
                                playWith(ep.data)
                            },
                        )
                        if (index < detail.episodes.lastIndex) {
                            HorizontalDivider(
                                color = MovioColors.Line,
                                modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Kepala Detail: backdrop 16:9 dari poster, tombol kembali lingkaran berscrim, tombol putar koral besar di tengah. */
@Composable
private fun DetailBackdrop(
    title: String,
    posterUrl: String?,
    year: Int?,
    canPlay: Boolean,
    onBack: () -> Unit,
    onPlay: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f),
    ) {
        // Komposisi yang sama dengan hero Beranda: latar buram dari
        // sampul yang sama memenuhi bingkai, sampul utuh tampil tajam
        // di depan pada ukuran aslinya.
        PosterImage(
            title = title,
            posterUrl = posterUrl,
            year = year,
            showMachineText = false,
            modifier = Modifier
                .fillMaxSize()
                .blur(28.dp),
        )
        PosterImage(
            title = title,
            posterUrl = posterUrl,
            year = year,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        // Scrim keluarga token "detail": atas untuk keterbacaan tombol
        // kembali, bawah menyambung ke latar.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(colors = MovioScrim.Detail)),
        )
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(MovioSpacing.Md)
                .size(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MovioScrim.Card),
        ) {
            Icon(
                imageVector = ChevronLeftIcon,
                contentDescription = "Kembali",
                tint = MovioColors.TextPrimary,
            )
        }
        if (canPlay) {
            IconButton(
                onClick = onPlay,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(72.dp)
                    .clip(RoundedCornerShape(36.dp))
                    .background(MovioColors.Accent),
            ) {
                Icon(
                    imageVector = PlayIcon,
                    contentDescription = "Putar",
                    tint = MovioColors.OnAccent,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
    }
}

/** Kartu satu sumber: yang terpilih berbingkai koral dengan label "Dipakai"; ketuk = ganti sumber langsung. */
@Composable
private fun SourceCard(sibling: SourceTitle, active: Boolean, remembered: Boolean = false, onClick: () -> Unit) {
    val sourceInteraction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .width(180.dp)
            .clip(RoundedCornerShape(MovioRadius.Card))
            .background(MovioColors.Surface)
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) MovioColors.Accent else MovioColors.Line,
                shape = RoundedCornerShape(MovioRadius.Card),
            )
            .movioPressScale(sourceInteraction)
            .clickable(
                interactionSource = sourceInteraction,
                indication = LocalIndication.current,
                enabled = !active,
                onClick = onClick,
            )
            .padding(MovioSpacing.Md),
    ) {
        Text(
            text = sibling.providerName,
            style = MovioType.Body,
            color = if (active) MovioColors.Accent else MovioColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val sub = listOfNotNull(
            languageLabel(sibling.providerLang).ifEmpty { null },
            sibling.quality,
        ).joinToString(" · ")
        if (sub.isNotEmpty()) {
            Spacer(modifier = Modifier.height(MovioSpacing.Xs))
            Text(
                text = sub,
                style = MovioType.Caption,
                color = MovioColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (active) {
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            Text(text = "Dipakai", style = MovioType.Label, color = MovioColors.Accent)
        } else if (remembered) {
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            Text(text = "Terakhir dipakai", style = MovioType.Label, color = MovioColors.TextSecondary)
        }
    }
}

/**
 * Baris episode: sampul 16:9 selebar 104dp, label nomor koral, judul
 * pendek hasil [EpisodeNormalizer] maks 1 baris, lencana "Sub" bila
 * episode itu ber-subtitle Indonesia. Ketuk baris = putar langsung.
 *
 * Data episode dari provider tidak membawa gambarnya sendiri, jadi
 * sampul baris memakai poster serinya (dipotong memenuhi bingkai 16:9);
 * Poster Mesin hanya tampil bila seri pun tidak bergambar — ia adalah
 * lapisan bawah PosterImage, bukan gambar utama yang sama untuk semua
 * episode.
 */
@Composable
private fun EpisodeRow(
    detail: TitleDetailData,
    episode: id.movio.domain.EpisodeData,
    index: Int,
    selected: Boolean,
    seriesPosterUrl: String?,
    statusText: String? = null,
    statusDone: Boolean = false,
    onClick: () -> Unit,
) {
    val display = EpisodeNormalizer.display(
        seriesName = detail.name,
        episode = episode,
        fallbackNumber = index + 1,
    )
    val number = display.number ?: (index + 1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) MovioColors.SurfaceRaised else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = MovioSpacing.ScreenPadding, vertical = MovioSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PosterImage(
            title = detail.name,
            posterUrl = seriesPosterUrl,
            year = detail.year,
            modifier = Modifier
                .width(104.dp)
                .aspectRatio(16f / 9f),
            showMachineText = false,
            forceCrop = true,
        )
        Spacer(modifier = Modifier.width(MovioSpacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            if (display.title.isNotBlank()) {
                Text(
                    text = "EPISODE $number",
                    style = MovioType.Label,
                    color = MovioColors.Accent,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                Text(
                    text = display.title,
                    style = MovioType.Body,
                    color = if (selected) MovioColors.Accent else MovioColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = "Episode $number",
                    style = MovioType.Body,
                    color = if (selected) MovioColors.Accent else MovioColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (statusText != null) {
                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                Text(
                    text = statusText,
                    style = MovioType.Caption,
                    color = if (statusDone) MovioColors.Success else MovioColors.Accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (display.indonesianSub) {
            Spacer(modifier = Modifier.width(MovioSpacing.Sm))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(MovioRadius.Chip))
                    .background(MovioColors.Accent)
                    .padding(horizontal = MovioSpacing.Sm, vertical = MovioSpacing.Xs),
            ) {
                Text(text = "Sub", style = MovioType.Caption, color = MovioColors.OnAccent)
            }
        }
    }
}

private fun subtitleText(probe: ProbeUi): String = when (probe) {
    ProbeUi.Idle -> "Belum ada keterangan dari sumber ini."
    ProbeUi.Probing -> "Memeriksa dari sumber…"
    is ProbeUi.Done -> {
        val p = probe.probe
        when {
            p.failed -> "Belum bisa diperiksa saat ini — sumber tidak menjawab."
            else -> when (val st = p.state) {
                SubtitleState.Unknown -> "Belum ada keterangan dari sumber ini."
                SubtitleState.None -> "Tidak ada subtitle terpisah dari sumber ini."
                is SubtitleState.Available -> {
                    val others = st.languages.filter {
                        !id.movio.domain.SubtitleStateResolver.isIndonesian(it)
                    }
                    if (st.hasIndonesian) {
                        "Indonesia tersedia." + if (others.isNotEmpty()) " Juga: ${others.joinToString(", ")}." else ""
                    } else {
                        "Tersedia: ${st.languages.joinToString(", ")}. Indonesia tidak tersedia dari sumber ini."
                    }
                }
            }
        }
    }
}
