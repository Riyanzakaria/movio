@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package id.movio.app.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import id.movio.app.data.CatalogReadiness
import id.movio.app.data.CatalogRuntime
import id.movio.app.data.CompanionCallException
import id.movio.app.data.EpisodeFrameStore
import id.movio.app.data.LibraryRepository
import id.movio.app.data.LibraryRuntime
import id.movio.app.data.SapuanLogic
import id.movio.app.data.SubtitleProbe
import id.movio.app.data.TabStateStore
import id.movio.app.data.TmdbRepository
import id.movio.app.data.UserFacingError
import id.movio.app.player.DetailLaunchStore
import id.movio.app.player.PlayerRequest
import id.movio.app.player.PlayerRequestFactory
import id.movio.app.player.PlayerSession
import id.movio.app.runtime.RuntimeRecovery
import id.movio.app.ui.components.BookmarkFilledIcon
import id.movio.app.ui.components.movioTopInsetPadding
import id.movio.app.ui.components.BookmarkIcon
import id.movio.app.ui.components.CheckIcon
import id.movio.app.ui.components.ChevronLeftIcon
import id.movio.app.ui.components.ChevronRightIcon
import id.movio.app.ui.components.CloseIcon
import id.movio.app.ui.components.DetailSkeleton
import id.movio.app.ui.components.EmptyState
import id.movio.app.ui.components.LayersIcon
import id.movio.app.ui.components.MoreHorizIcon
import id.movio.app.ui.components.PlayIcon
import id.movio.app.ui.components.PosterImage
import id.movio.app.ui.components.SapuanPrimaryButton
import id.movio.app.ui.components.SapuanSecondaryButton
import id.movio.app.ui.components.SapuanSheet
import id.movio.app.ui.components.ShareIcon
import id.movio.app.ui.components.SmartBackdropImage
import id.movio.app.ui.components.StarIcon
import id.movio.app.ui.components.kindLabel
import id.movio.app.ui.components.languageLabel
import id.movio.app.ui.components.movioPressScale
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioScrim
import id.movio.app.ui.theme.MovioType
import id.movio.domain.EpisodeCoverChain
import id.movio.domain.EpisodeData
import id.movio.domain.EpisodeMatcher
import id.movio.domain.EpisodeNormalizer
import id.movio.domain.GenreNormalizer
import id.movio.domain.HistoryRow
import id.movio.domain.HomeTitleNormalizer
import id.movio.domain.LibraryFormat
import id.movio.domain.LoadDeadlines
import id.movio.domain.ResumePolicy
import id.movio.domain.SourceTitle
import id.movio.domain.SubtitleState
import id.movio.domain.SubtitleStateResolver
import id.movio.domain.TitleDetailData
import id.movio.domain.TitleGrouper
import id.movio.domain.TitleKind
import id.movio.domain.TmdbCastMember
import id.movio.domain.TmdbEnrichment
import id.movio.domain.TmdbSeasonExtractor
import id.movio.domain.WatchlistEntry
import kotlinx.coroutines.CancellationException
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
    data class Nonaktif(val alternative: SourceTitle?) : DetailUi
}

private sealed interface ProbeUi {
    data object Idle : ProbeUi
    data object Probing : ProbeUi
    data class Done(val probe: SubtitleProbe) : ProbeUi
}

@Composable
fun DetailScreen(
    providerId: String,
    url: String,
    title: String,
    posterUrl: String?,
    onBack: () -> Unit,
    onPlay: (PlayerRequest) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var source by remember { mutableStateOf(providerId to url) }
    var loadKey by remember { mutableIntStateOf(0) }
    var ui by remember { mutableStateOf<DetailUi>(DetailUi.Loading) }
    var selectedData by remember { mutableStateOf<String?>(null) }
    var probe by remember { mutableStateOf<ProbeUi>(ProbeUi.Idle) }
    var synopsisExpanded by remember(source) { mutableStateOf(false) }
    var tmdbData by remember(source) { mutableStateOf<TmdbEnrichment?>(null) }

    var showMoreSheet by remember { mutableStateOf(false) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var showTrailerModal by remember { mutableStateOf(false) }
    var episodeMenuTarget by remember { mutableStateOf<Pair<Int, EpisodeData>?>(null) }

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
        tmdbData = null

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

            val cleanTitleForKey = HomeTitleNormalizer.parse(detail.name).cleanTitle
            val titleKeyForGenres = TitleGrouper.keyFor(cleanTitleForKey, detail.kind, detail.year)
            if (detail.genres.isNotEmpty()) {
                launch(Dispatchers.IO) {
                    TmdbRepository.recordLearnedGenres(context, titleKeyForGenres, detail.genres)
                }
            }
            val firstEpSeason = detail.episodes.firstOrNull()?.let { ep ->
                TmdbSeasonExtractor.seasonNumber(detail.name, ep)
            } ?: 1
            val refSeasons = TmdbSeasonExtractor.referencedSeasons(detail.name, detail.episodes)
            val maxEpNumber = detail.episodes.mapIndexed { idx, ep ->
                EpisodeNormalizer.display(detail.name, ep, idx + 1).number ?: (idx + 1)
            }.maxOrNull() ?: 0
            if (TmdbRepository.isAvailable()) {
                launch {
                    val enriched = TmdbRepository.enrichDetail(
                        context = context,
                        title = detail.name,
                        year = detail.year,
                        kind = detail.kind,
                        preferredSeason = firstEpSeason,
                        preferredSeasons = refSeasons,
                        maxEpisodeNumber = maxEpNumber,
                    )
                    tmdbData = enriched
                    if (enriched != null) {
                        TabStateStore.homeTmdbHintsState.value = TmdbRepository.cachedCatalogHints(context)
                    }
                }
            }

            selectedData = detail.dataUrl ?: detail.episodes.firstOrNull()?.data
            DetailUi.Loaded(detail, providerName, siblings)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RuntimeRecovery.requestRecovery(context)
            val repo = CatalogRuntime.repository(context)
            val registered = runCatching {
                repo.providersInfo().any { it.id == source.first }
            }.getOrDefault(true)
            if (!registered) {
                val alternative = launchSnapshot?.let { snap ->
                    repo.groupFor(snap.titleKey)?.sources?.firstOrNull { it.providerId != source.first }
                        ?: repo.groupByName(snap.titleName)?.sources?.firstOrNull { it.providerId != source.first }
                } ?: repo.siblingsOf(source.first, source.second).firstOrNull { it.providerId != source.first }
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProbeUi.Done(SubtitleProbe(SubtitleState.Unknown, linkCount = 0, failed = true))
        }
    }

    when (val s = ui) {
        DetailUi.Loading -> {
            val cleanedTitle = remember(title) { HomeTitleNormalizer.parse(title).cleanTitle }
            Box(modifier = Modifier.fillMaxSize().background(MovioColors.Bg)) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        DetailStageBackdrop(
                            title = cleanedTitle,
                            backdropUrl = null,
                            fallbackPosterUrl = posterUrl,
                            isKnownLandscape = false,
                            year = launchSnapshot?.year,
                            genres = emptyList(),
                            canPlay = false,
                            playLabel = "Putar",
                            trailerUrl = null,
                            onBack = onBack,
                            onPlay = {},
                            onOpenTrailer = {},
                            onOpenMore = {},
                        )
                    }
                    item { DetailSkeleton() }
                }
            }
        }

        is DetailUi.Failed -> {
            Box(modifier = Modifier.fillMaxSize().background(MovioColors.Bg)) {
                EmptyState(
                    title = if (s.empty) "Sumber belum memberi data" else "Detail belum termuat",
                    message = if (s.empty) {
                        "Sumber menjawab tanpa rincian judul untuk saat ini."
                    } else {
                        s.reason
                    },
                    actionLabel = "Coba Lagi",
                    onAction = { loadKey += 1 },
                )
                DetailBackCircle(
                    onBack = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .movioTopInsetPadding()
                        .padding(start = 16.dp, top = 12.dp),
                )
            }
        }

        is DetailUi.Nonaktif -> {
            val snapshot = launchSnapshot
            val titleKey = snapshot?.titleKey ?: TitleGrouper.keyFor(title, TitleKind.OTHER, null)
            LaunchedEffect(titleKey, libVersion) {
                loadLibraryState(titleKey, TitleGrouper.seriesKeyFor(title, TitleKind.OTHER), TitleKind.OTHER)
            }
            Box(modifier = Modifier.fillMaxSize().background(MovioColors.Bg)) {
                EmptyState(
                    title = HomeTitleNormalizer.parse(snapshot?.titleName ?: title).cleanTitle,
                    message = "Sumber asal sedang dinonaktifkan atau dihapus. Aktifkan kembali di tab Provider untuk membuka judul ini.",
                    actionLabel = if (s.alternative != null) "Ganti ke ${s.alternative.providerName}" else "Kembali",
                    onAction = {
                        val alt = s.alternative
                        if (alt != null) {
                            source = alt.providerId to alt.url
                        } else {
                            onBack()
                        }
                    },
                )
                DetailBackCircle(
                    onBack = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .movioTopInsetPadding()
                        .padding(start = 16.dp, top = 12.dp),
                )
            }
        }

        is DetailUi.Loaded -> {
            val detail = s.detail
            val titleKey = TitleGrouper.keyFor(detail.name, detail.kind, detail.year)
            val seriesKey = TitleGrouper.seriesKeyFor(detail.name, detail.kind)
            val cleanedName = HomeTitleNormalizer.parse(detail.name).cleanTitle
            val resolvedPoster = posterUrl ?: detail.posterUrl ?: tmdbData?.posterUrl
            val tmdbBackdrop = tmdbData?.backdropUrl
            val providerBackdrop = detail.backgroundPosterUrl?.takeIf {
                it.isNotBlank() && it != resolvedPoster
            }
            val resolvedBackdrop = tmdbBackdrop ?: providerBackdrop

            LaunchedEffect(titleKey, libVersion) {
                loadLibraryState(titleKey, seriesKey, detail.kind)
            }
            LaunchedEffect(titleKey) {
                runCatching {
                    LibraryRuntime.read(context) { it.refreshSnapshots(titleKey, cleanedName, resolvedPoster) }
                }
            }

            // Pilih episode teratas untuk tombol Putar kontekstual: lanjutkan bila ada progres.
            val resumeRow = remember(historyRows) {
                historyRows
                    .filter { !it.finished && ResumePolicy.isResumable(it.positionMs, false) }
                    .maxByOrNull { it.seq }
            }
            val resumeEpisodeIndex = remember(resumeRow, detail.episodes) {
                if (resumeRow == null || detail.episodes.isEmpty()) -1
                else {
                    detail.episodes.indexOfFirst { ep ->
                        val n = EpisodeNormalizer.display(detail.name, ep).number
                        EpisodeMatcher.positionApplies(resumeRow.episodeNumber, n)
                    }.takeIf { it >= 0 } ?: resumeRow.episodeIndex.coerceIn(0, detail.episodes.lastIndex)
                }
            }

            val playData = if (resumeEpisodeIndex >= 0) {
                detail.episodes[resumeEpisodeIndex].data
            } else {
                selectedData
            }
            val activeIndex = detail.episodes.indexOfFirst { it.data == playData }
            val playLabel = when {
                detail.episodes.isEmpty() -> {
                    val movieRow = historyRows.firstOrNull()
                    when {
                        movieRow != null && !movieRow.finished && ResumePolicy.isResumable(movieRow.positionMs, false) -> "Lanjutkan"
                        movieRow?.finished == true -> "Putar Ulang"
                        else -> "Putar"
                    }
                }
                resumeRow != null && resumeEpisodeIndex >= 0 -> {
                    val num = EpisodeNormalizer.display(detail.name, detail.episodes[resumeEpisodeIndex], resumeEpisodeIndex + 1).number ?: (resumeEpisodeIndex + 1)
                    "Lanjutkan Ep. $num"
                }
                else -> {
                    val targetIdx = activeIndex.coerceAtLeast(0)
                    val num = EpisodeNormalizer.display(detail.name, detail.episodes[targetIdx], targetIdx + 1).number ?: (targetIdx + 1)
                    "Putar Ep. $num"
                }
            }

            val playWith: (String) -> Unit = { data ->
                scope.launch(Dispatchers.IO) {
                    runCatching {
                        LibraryRuntime.repository(context).recordTasteChoice(
                            titleKey = titleKey,
                            seriesKey = seriesKey,
                            isSeries = detail.kind in setOf(TitleKind.SERIES, TitleKind.ANIME, TitleKind.ASIAN_DRAMA, TitleKind.CARTOON),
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
                        posterUrl = resolvedPoster,
                        detailUrl = source.second,
                        backdropUrl = resolvedBackdrop,
                    ),
                )
            }
            val playAction: () -> Unit = { if (playData != null) playWith(playData) }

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
                                    year = detail.year ?: tmdbData?.releaseYear,
                                    posterUrl = resolvedPoster,
                                    providerId = source.first,
                                    titleUrl = source.second,
                                    addedSeq = System.currentTimeMillis(),
                                ),
                            )
                        }
                    }
                }
            }

            val markFinished: (EpisodeData?, Int) -> Unit = { ep, idx ->
                scope.launch {
                    LibraryRuntime.read(context) { repo ->
                        val epNum = ep?.let { EpisodeNormalizer.display(detail.name, it, idx + 1).number }
                        repo.recordPosition(
                            LibraryRepository.PlayRecord(
                                titleKey = titleKey,
                                titleName = cleanedName,
                                kind = detail.kind,
                                year = detail.year ?: tmdbData?.releaseYear,
                                posterUrl = resolvedPoster,
                                episodeIndex = if (ep == null) 0 else idx,
                                episodeNumber = epNum,
                                episodeCount = detail.episodes.size.takeIf { it > 0 },
                                providerId = source.first,
                                providerName = s.providerName,
                                titleUrl = source.second,
                                episodeData = ep?.data ?: detail.dataUrl,
                                positionMs = 0L,
                                durationMs = 0L,
                                forceFinished = true,
                            ),
                        )
                    }
                }
            }

            val shareTitle: () -> Unit = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "$cleanedName — ${detail.url}")
                }
                runCatching {
                    context.startActivity(Intent.createChooser(send, "Bagikan judul"))
                }
            }

            val mergedGenres = remember(detail.genres, tmdbData) {
                GenreNormalizer.normalizeList(detail.genres + tmdbData?.genres.orEmpty(), maxCount = 4)
            }
            val resolvedScore = detail.score ?: tmdbData?.voteAverage
            val resolvedYear = detail.year ?: tmdbData?.releaseYear
            val resolvedPlot = detail.plot?.takeIf { it.isNotBlank() } ?: tmdbData?.overview
            val mergedCast: List<TmdbCastMember> = remember(detail.cast, tmdbData) {
                tmdbData?.cast?.takeIf { it.isNotEmpty() } ?: detail.cast
            }
            val trailerUrl = tmdbData?.youtubeTrailerUrl
            val siblingQuality = remember(s.siblings, source.first) {
                s.siblings.firstOrNull { it.providerId == source.first }?.quality?.takeIf { it.isNotBlank() } ?: "HD"
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MovioColors.Bg),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    item(key = "detail_stage") {
                        DetailStageBackdrop(
                            title = cleanedName,
                            backdropUrl = resolvedBackdrop,
                            fallbackPosterUrl = resolvedPoster,
                            isKnownLandscape = tmdbBackdrop != null,
                            year = resolvedYear,
                            genres = mergedGenres,
                            canPlay = playData != null,
                            playLabel = playLabel,
                            trailerUrl = trailerUrl,
                            onBack = onBack,
                            onPlay = playAction,
                            onOpenTrailer = { showTrailerModal = true },
                            onOpenMore = { showMoreSheet = true },
                        )
                    }

                    // Meta rata kiri (bintang rating, tahun, lencana kualitas HD, episode/jenis) + fakta subtitle.
                    // Sesuai brief & spesimen-detail.html: TANPA baris sutradara/kru.
                    item(key = "detail_facts") {
                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                SapuanLogic.formatScore(resolvedScore)?.let { starLabel ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = StarIcon,
                                            contentDescription = null,
                                            tint = MovioColors.TextPrimary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = starLabel.removePrefix("★ ").trim(),
                                            style = MovioType.HeroMeta,
                                            color = MovioColors.TextPrimary,
                                        )
                                    }
                                }
                                resolvedYear?.let { yr ->
                                    Text(
                                        text = yr.toString(),
                                        style = MovioType.HeroMeta,
                                        color = MovioColors.TextValue,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .border(1.dp, Color.White.copy(alpha = 0.40f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = siblingQuality.uppercase(),
                                        style = MovioType.BadgeLabel,
                                        color = MovioColors.TextPrimary,
                                    )
                                }
                                val tailFact = when {
                                    detail.episodes.isNotEmpty() -> "${detail.episodes.size} Episode"
                                    kindLabel(detail.kind).isNotEmpty() -> kindLabel(detail.kind)
                                    else -> detail.showStatus
                                }
                                if (!tailFact.isNullOrBlank()) {
                                    Text(
                                        text = tailFact,
                                        style = MovioType.HeroMeta,
                                        color = MovioColors.TextValue,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = subtitleFactLine(probe),
                                style = MovioType.Caption,
                                color = MovioColors.TextSecondary,
                            )

                            if (playData == null) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Sumber aktif ini belum menyediakan tautan putar langsung.",
                                    style = MovioType.BodySmall,
                                    color = MovioColors.TextSecondary,
                                )
                            }
                        }
                    }

                    // Sinopsis dapat diluaskan 4 baris.
                    if (!resolvedPlot.isNullOrBlank()) {
                        item(key = "synopsis") {
                            var overflowed by remember(source, resolvedPlot) { mutableStateOf(false) }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Text(
                                    text = resolvedPlot,
                                    style = MovioType.Body,
                                    color = Color(0xFFD8D8DE),
                                    maxLines = if (synopsisExpanded) Int.MAX_VALUE else 4,
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = { res ->
                                        if (!synopsisExpanded) overflowed = res.hasVisualOverflow
                                    },
                                )
                                if (overflowed || synopsisExpanded) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = if (synopsisExpanded) "Lebih sedikit" else "Selengkapnya",
                                        style = MovioType.Label,
                                        color = MovioColors.TextPrimary,
                                        modifier = Modifier
                                            .clickable { synopsisExpanded = !synopsisExpanded }
                                            .padding(vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Baris Pemeran (hanya tampil bila data nyata dari TMDB/provider tersedia).
                    if (mergedCast.isNotEmpty()) {
                        item(key = "cast_section") {
                            Column(modifier = Modifier.padding(top = 12.dp)) {
                                Text(
                                    text = "Pemeran",
                                    style = MovioType.TitleSection,
                                    color = MovioColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    items(mergedCast, key = { it.name }) { member ->
                                        CastAvatarItem(member = member)
                                    }
                                }
                            }
                        }
                    }

                    // Daftar Episode bersih: "Episode N" + rantai sampul 5 lapis, tanpa spam judul panjang provider.
                    if (detail.episodes.isNotEmpty()) {
                        item(key = "ep_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Text(
                                    text = "Episode",
                                    style = MovioType.TitleSection,
                                    color = MovioColors.TextPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${detail.episodes.size} episode",
                                    style = MovioType.Caption,
                                    color = MovioColors.TextSecondary,
                                )
                            }
                        }

                        itemsIndexed(detail.episodes, key = { index, ep -> "$index|${ep.data}" }) { index, ep ->
                            val epDisplay = EpisodeNormalizer.display(detail.name, ep, index + 1)
                            val epNumber = epDisplay.number ?: (index + 1)
                            val epRow = (
                                historyRows.firstOrNull { it.episodeNumber != null && it.episodeNumber == epNumber }
                                    ?: historyRows.firstOrNull { it.episodeIndex == index }
                                )?.takeIf { EpisodeMatcher.positionApplies(it.episodeNumber, epNumber) }

                            val tmdbStill = remember(tmdbData, detail.name, ep, epNumber) {
                                TmdbSeasonExtractor.findEpisodeInfo(tmdbData, detail.name, ep, epNumber)?.stillUrl
                            }
                            val localFrame = remember(titleKey, epNumber, index) {
                                EpisodeFrameStore.framePathFor(context, titleKey, epNumber, index)
                            }
                            val coverChoice = remember(tmdbStill, localFrame, ep.posterUrl, resolvedPoster) {
                                EpisodeCoverChain.resolve(
                                    tmdbStillUrl = tmdbStill,
                                    localFramePath = localFrame,
                                    providerEpisodePosterUrl = ep.posterUrl,
                                    seriesPosterUrl = resolvedPoster,
                                )
                            }

                            DetailEpisodeRow(
                                episodeNumber = epNumber,
                                seriesName = cleanedName,
                                year = resolvedYear,
                                coverUrl = coverChoice.imageUrl,
                                localFramePath = coverChoice.localFilePath,
                                crop16x9 = coverChoice.crop16x9,
                                indonesianSub = epDisplay.indonesianSub,
                                historyRow = epRow,
                                selected = ep.data == playData,
                                onClick = {
                                    selectedData = ep.data
                                    playWith(ep.data)
                                },
                                onLongClick = { episodeMenuTarget = index to ep },
                            )
                            if (index < detail.episodes.lastIndex) {
                                HorizontalDivider(
                                    color = MovioColors.LineSubtle,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }

                    item(key = "nav_pad") {
                        Spacer(modifier = Modifier.navigationBarsPadding())
                    }
                }
            }

            // Sheet ••• utama: Simpan, Pilih Sumber, Tandai Selesai, Bagikan (tanpa membocorkan nama provider).
            if (showMoreSheet) {
                val activeSourceLang = s.siblings.firstOrNull { it.providerId == source.first }?.providerLang ?: "id"
                val activeAudioSummary = when (val p = (probe as? ProbeUi.Done)?.probe?.state) {
                    is SubtitleState.Available -> if (p.hasIndonesian) "Sub Indo" else languageLabel(activeSourceLang)
                    SubtitleState.None -> "Tanpa subtitle"
                    else -> if (activeSourceLang.equals("id", ignoreCase = true)) "Sub Indo" else languageLabel(activeSourceLang)
                }
                val sourceFactSummary = "$activeAudioSummary · hingga $siblingQuality"
                SapuanSheet(onDismissRequest = { showMoreSheet = false }, title = null) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                        DetailSheetActionRow(
                            label = if (saved) "Hapus dari Tersimpan" else "Simpan ke Koleksi",
                            icon = if (saved) BookmarkFilledIcon else BookmarkIcon,
                            onClick = {
                                showMoreSheet = false
                                toggleSave()
                            },
                        )
                        DetailSheetActionRow(
                            label = "Pilih Sumber",
                            subLabel = sourceFactSummary,
                            icon = LayersIcon,
                            showChevron = true,
                            onClick = {
                                showMoreSheet = false
                                showSourceSheet = true
                            },
                        )
                        DetailSheetActionRow(
                            label = "Tandai Selesai",
                            icon = CheckIcon,
                            onClick = {
                                showMoreSheet = false
                                val targetIndex = activeIndex.coerceAtLeast(0)
                                markFinished(detail.episodes.getOrNull(targetIndex), targetIndex)
                            },
                        )
                        DetailSheetActionRow(
                            label = "Bagikan",
                            icon = ShareIcon,
                            onClick = {
                                showMoreSheet = false
                                shareTitle()
                            },
                        )
                    }
                }
            }

            // Sheet Pilih Sumber radio (satu-satunya tempat nama provider tampil di Detail).
            if (showSourceSheet) {
                val sources = s.siblings.ifEmpty {
                    listOf(
                        SourceTitle(
                            providerId = source.first,
                            providerName = s.providerName,
                            providerLang = "id",
                            name = cleanedName,
                            url = source.second,
                            typeRaw = detail.typeRaw,
                            posterUrl = resolvedPoster,
                            year = resolvedYear,
                            quality = siblingQuality,
                            genres = mergedGenres,
                        ),
                    )
                }
                SapuanSheet(onDismissRequest = { showSourceSheet = false }, title = "Pilih Sumber") {
                    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                        Text(
                            text = "Sumber terpilih berlaku untuk tombol Putar dan semua episode judul ini.",
                            style = MovioType.BodySmall,
                            color = MovioColors.TextSecondary,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        for (sib in sources) {
                            val active = sib.providerId == source.first && sib.url == source.second
                            val wasRemembered = sib.providerId == rememberedProviderId && !active
                            val langText = if (sib.providerLang.equals("id", ignoreCase = true)) {
                                "Sub Indo"
                            } else {
                                languageLabel(sib.providerLang)
                            }
                            val qualityText = sib.quality?.takeIf { it.isNotBlank() }?.let { "hingga $it" }
                            val probeSubText = if (active) {
                                when (val st = (probe as? ProbeUi.Done)?.probe?.state) {
                                    is SubtitleState.Available -> if (st.hasIndonesian) "Subtitle Indonesia tersedia" else "Subtitle: ${st.languages.firstOrNull().orEmpty()}"
                                    SubtitleState.None -> "Tanpa subtitle"
                                    else -> null
                                }
                            } else {
                                null
                            }
                            val metaText = listOfNotNull(
                                langText.ifEmpty { null },
                                qualityText,
                                probeSubText,
                                if (wasRemembered) "Terakhir dipakai" else null,
                            ).joinToString(" · ")

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .clip(RoundedCornerShape(MovioRadius.Card))
                                    .background(if (active) Color(0x0DFFFFFF) else MovioColors.Surface)
                                    .border(
                                        1.dp,
                                        if (active) Color(0x3DFFFFFF) else MovioColors.Line,
                                        RoundedCornerShape(MovioRadius.Card),
                                    )
                                    .clickable {
                                        showSourceSheet = false
                                        if (!active) source = sib.providerId to sib.url
                                    }
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Indikator radio DS v1.4.
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .border(
                                            2.dp,
                                            if (active) MovioColors.Accent else Color(0xFF55555F),
                                            CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (active) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(MovioColors.Accent),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sib.providerName,
                                        style = MovioType.CardTitle,
                                        color = MovioColors.TextPrimary,
                                    )
                                    if (metaText.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = metaText,
                                            style = MovioType.CardState,
                                            color = MovioColors.TextSecondary,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Keadaan subtitle ditampilkan apa adanya sebelum kamu memutar — sumber tanpa subtitle menyebutkannya di sini, bukan mengejutkanmu di tengah putar.",
                            style = MovioType.CardState,
                            color = MovioColors.TextMuted,
                        )
                    }
                }
            }

            // Menu per episode (dari tekan-tahan).
            episodeMenuTarget?.let { (epIdx, ep) ->
                val epNum = EpisodeNormalizer.display(detail.name, ep, epIdx + 1).number ?: (epIdx + 1)
                SapuanSheet(onDismissRequest = { episodeMenuTarget = null }, title = "Episode $epNum") {
                    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                        Text(
                            text = cleanedName,
                            style = MovioType.BodySmall,
                            color = MovioColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        DetailSheetActionRow(
                            label = "Putar dari Awal",
                            icon = PlayIcon,
                            tileIcon = true,
                            onClick = {
                                episodeMenuTarget = null
                                selectedData = ep.data
                                playWith(ep.data)
                            },
                        )
                        DetailSheetActionRow(
                            label = "Tandai Sudah Ditonton",
                            icon = CheckIcon,
                            tileIcon = true,
                            onClick = {
                                episodeMenuTarget = null
                                markFinished(ep, epIdx)
                            },
                        )
                        DetailSheetActionRow(
                            label = if (saved) "Hapus dari Koleksi" else "Simpan Judul ke Koleksi",
                            icon = if (saved) BookmarkFilledIcon else BookmarkIcon,
                            tileIcon = true,
                            onClick = {
                                episodeMenuTarget = null
                                toggleSave()
                            },
                        )
                    }
                }
            }

            if (showTrailerModal && !trailerUrl.isNullOrBlank()) {
                TrailerModalDialog(
                    trailerUrl = trailerUrl,
                    title = cleanedName,
                    onDismiss = { showTrailerModal = false },
                )
            }
        }
    }
}

@Composable
private fun DetailStageBackdrop(
    title: String,
    backdropUrl: String?,
    fallbackPosterUrl: String?,
    isKnownLandscape: Boolean,
    year: Int?,
    genres: List<String>,
    canPlay: Boolean,
    playLabel: String,
    trailerUrl: String?,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onOpenTrailer: () -> Unit,
    onOpenMore: () -> Unit,
) {
    val screenH = LocalConfiguration.current.screenHeightDp.dp
    // Band adaptif ±65% tinggi layar (batas aman agar gugus kepala tidak terpotong di HP pendek maupun kelewat tinggi).
    val targetStageHeight = (screenH * 0.64f).coerceIn(420.dp, (screenH - 168.dp).coerceAtLeast(420.dp))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(targetStageHeight)
            .background(MovioColors.Bg),
    ) {
        SmartBackdropImage(
            title = title,
            backdropUrl = backdropUrl,
            fallbackPosterUrl = fallbackPosterUrl,
            year = year,
            isKnownLandscape = isKnownLandscape,
            blurRadius = 26.dp,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(MovioScrim.Detail)),
        )

        DetailBackCircle(
            onBack = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .movioTopInsetPadding()
                .padding(start = 16.dp, top = 12.dp),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                style = MovioType.DisplayLarge,
                color = MovioColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (genres.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = genres.joinToString(" • "),
                    style = MovioType.HeroMeta,
                    color = MovioColors.TextValue,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val playInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onPlay,
                    enabled = canPlay,
                    interactionSource = playInteraction,
                    shape = RoundedCornerShape(MovioRadius.Chip),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MovioColors.Accent,
                        contentColor = MovioColors.OnAccent,
                        disabledContainerColor = MovioColors.SurfaceChip,
                        disabledContentColor = MovioColors.TextDisabled,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .movioPressScale(playInteraction),
                ) {
                    Icon(
                        imageVector = PlayIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = playLabel,
                        style = MovioType.ActionLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!trailerUrl.isNullOrBlank()) {
                    val trInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .height(50.dp)
                            .clip(RoundedCornerShape(MovioRadius.Chip))
                            .background(Color(0xD117171F))
                            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(MovioRadius.Chip))
                            .movioPressScale(trInteraction)
                            .clickable(interactionSource = trInteraction, onClick = onOpenTrailer)
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = PlayIcon,
                            contentDescription = null,
                            tint = MovioColors.TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = "Trailer",
                            style = MovioType.ActionLabel,
                            color = MovioColors.TextPrimary,
                            maxLines = 1,
                        )
                    }
                }

                val moreInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(Color(0xD117171F))
                        .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
                        .movioPressScale(moreInteraction)
                        .clickable(interactionSource = moreInteraction, onClick = onOpenMore),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MoreHorizIcon,
                        contentDescription = "Pilihan lainnya",
                        tint = MovioColors.TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailBackCircle(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color(0x8C0A0A0E))
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = ChevronLeftIcon,
            contentDescription = "Kembali",
            tint = MovioColors.TextPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun CastAvatarItem(member: TmdbCastMember) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.width(64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(MovioColors.SurfaceChip)
                .border(1.dp, MovioColors.Line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = SapuanLogic.castInitials(member.name),
                style = MovioType.ActionLabel,
                color = Color(0xFFC9C9D2),
            )
            if (!member.profileUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(member.profileUrl).build(),
                    contentDescription = member.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = member.name,
            style = MovioType.CardState,
            color = Color(0xFFD8D8DE),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DetailEpisodeRow(
    episodeNumber: Int,
    seriesName: String,
    year: Int?,
    coverUrl: String?,
    localFramePath: String?,
    crop16x9: Boolean,
    indonesianSub: Boolean,
    historyRow: HistoryRow?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val statusLine = when {
        historyRow == null -> null
        historyRow.finished -> "Selesai ditonton"
        ResumePolicy.isResumable(historyRow.positionMs, false) ->
            "Dilanjutkan dari ${LibraryFormat.clock(historyRow.positionMs)}"
        else -> null
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) MovioColors.SurfaceRaised else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 112.dp, height = 63.dp)
                .clip(RoundedCornerShape(MovioRadius.EpisodeThumb))
                .border(0.5.dp, MovioColors.Line, RoundedCornerShape(MovioRadius.EpisodeThumb)),
        ) {
            PosterImage(
                title = seriesName,
                posterUrl = coverUrl,
                localFilePath = localFramePath,
                year = year,
                showMachineText = false,
                forceCrop = crop16x9,
                cornerRadius = MovioRadius.EpisodeThumb,
                modifier = Modifier.fillMaxSize(),
            )
            if (indonesianSub) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(MovioColors.Accent)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "SUB",
                        style = MovioType.CaptionMicro,
                        color = MovioColors.OnAccent,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Episode $episodeNumber",
                style = MovioType.HeroMeta,
                color = MovioColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!statusLine.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = statusLine,
                    style = MovioType.CardState,
                    color = if (historyRow?.finished == true) MovioColors.TextMuted else MovioColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = PlayIcon,
                contentDescription = "Putar episode $episodeNumber",
                tint = MovioColors.TextPrimary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun DetailSheetActionRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    subLabel: String? = null,
    showChevron: Boolean = false,
    tileIcon: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(MovioRadius.Button))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tileIcon) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MovioColors.SurfaceChip),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MovioColors.TextPrimary,
                    modifier = Modifier.size(19.dp),
                )
            }
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MovioColors.TextPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MovioType.ActionLabel,
                color = MovioColors.TextPrimary,
            )
            if (!subLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subLabel,
                    style = MovioType.Caption,
                    color = MovioColors.TextSecondary,
                )
            }
        }
        if (showChevron) {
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TrailerModalDialog(
    trailerUrl: String,
    title: String,
    onDismiss: () -> Unit,
) {
    var loadError by remember { mutableStateOf(false) }
    var reloadAttempt by remember { mutableIntStateOf(0) }

    // Jeda pemutar mini saat trailer diputar; posisi terhenti tetap terjaga.
    DisposableEffect(Unit) {
        val prevActive = PlayerSession.playbackActive
        PlayerSession.playbackActive = false
        onDispose {
            PlayerSession.playbackActive = prevActive
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MovioColors.Bg)
                .movioTopInsetPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MovioColors.SurfaceRaised)
                        .border(1.dp, MovioColors.Line, CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = CloseIcon,
                        contentDescription = "Tutup trailer",
                        tint = MovioColors.TextPrimary,
                        modifier = Modifier.size(17.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Trailer — $title",
                    style = MovioType.Headline,
                    color = MovioColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (!loadError) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(MovioRadius.Poster))
                                .border(1.dp, MovioColors.Line, RoundedCornerShape(MovioRadius.Poster))
                                .background(Color.Black),
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        setBackgroundColor(AndroidColor.BLACK)
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        )
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.mediaPlaybackRequiresUserGesture = false
                                        webChromeClient = WebChromeClient()
                                        webViewClient = object : WebViewClient() {
                                            override fun onReceivedError(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                                error: WebResourceError?,
                                            ) {
                                                if (request?.isForMainFrame == true) {
                                                    loadError = true
                                                }
                                            }
                                        }
                                        loadUrl(trailerUrl)
                                    }
                                },
                                update = { webView ->
                                    if (reloadAttempt > 0 && !loadError) {
                                        webView.loadUrl(trailerUrl)
                                    }
                                },
                                onRelease = { webView -> webView.destroy() },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Trailer resmi dari data TMDB, diputar tanpa keluar aplikasi. Menutup pemutar ini mengembalikanmu ke Detail; sesi putar utama tidak berubah.",
                            style = MovioType.CardState,
                            color = MovioColors.TextSecondary,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .clip(RoundedCornerShape(MovioRadius.Card))
                            .background(MovioColors.SurfaceRaised)
                            .border(1.dp, MovioColors.Line, RoundedCornerShape(MovioRadius.Card))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Trailernya belum bisa dimuat",
                            style = MovioType.Headline,
                            color = MovioColors.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Trailernya belum bisa dimuat. Periksa koneksimu, lalu coba lagi.",
                            style = MovioType.BodySmall,
                            color = MovioColors.TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SapuanSecondaryButton(
                                text = "Tutup",
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f),
                            )
                            SapuanPrimaryButton(
                                text = "Coba Lagi",
                                onClick = {
                                    loadError = false
                                    reloadAttempt += 1
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun subtitleFactLine(probe: ProbeUi): String = when (probe) {
    ProbeUi.Idle -> "Subtitle: belum diperiksa"
    ProbeUi.Probing -> "Subtitle: memeriksa dari sumber..."
    is ProbeUi.Done -> {
        val p = probe.probe
        when {
            p.failed -> "Subtitle: belum bisa diperiksa saat ini"
            else -> when (val st = p.state) {
                SubtitleState.Unknown -> "Subtitle: belum ada keterangan dari sumber"
                SubtitleState.None -> "Tanpa subtitle"
                is SubtitleState.Available -> {
                    val others = st.languages.filter { !SubtitleStateResolver.isIndonesian(it) }
                    if (st.hasIndonesian) {
                        "Subtitle: Indonesia" + if (others.isNotEmpty()) " (+${others.joinToString(", ")})" else ""
                    } else {
                        "Subtitle: ${st.languages.joinToString(", ")}"
                    }
                }
            }
        }
    }
}
