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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.data.CatalogReadiness
import id.movio.app.data.CatalogRuntime
import id.movio.app.data.CompanionCallException
import id.movio.app.data.SubtitleProbe
import id.movio.app.data.UserFacingError
import id.movio.app.player.PlayerRequestFactory
import id.movio.app.ui.components.AlertIcon
import id.movio.app.ui.components.ChevronLeftIcon
import id.movio.app.ui.components.PlayIcon
import id.movio.app.ui.components.PosterImage
import id.movio.app.ui.components.kindLabel
import id.movio.app.ui.components.languageLabel
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.EpisodeNormalizer
import id.movio.domain.LoadDeadlines
import id.movio.domain.SourceTitle
import id.movio.domain.SubtitleState
import id.movio.domain.TitleDetailData

private sealed interface DetailUi {
    data object Loading : DetailUi
    data class Loaded(
        val detail: TitleDetailData,
        val providerName: String,
        val siblings: List<SourceTitle>,
    ) : DetailUi
    data class Failed(val reason: String, val empty: Boolean) : DetailUi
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
    var source by remember { mutableStateOf(providerId to url) }
    var loadKey by remember { mutableIntStateOf(0) }
    var ui by remember { mutableStateOf<DetailUi>(DetailUi.Loading) }
    var selectedData by remember { mutableStateOf<String?>(null) }
    var probe by remember { mutableStateOf<ProbeUi>(ProbeUi.Idle) }
    var synopsisExpanded by remember(source) { mutableStateOf(false) }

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
            DetailUi.Failed(
                reason = UserFacingError.message(e, "Detail belum bisa dimuat."),
                empty = (e as? CompanionCallException)?.code == "EMPTY_DETAIL",
            )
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
        is DetailUi.Loaded -> {
            val detail = s.detail
            val playData = selectedData
            val selectedIndex = detail.episodes.indexOfFirst { it.data == playData }
            val playWith: (String) -> Unit = { data ->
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
                            style = MovioType.Display,
                            color = MovioColors.TextPrimary,
                            maxLines = 3,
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
                        EpisodeRow(
                            detail = detail,
                            episode = ep,
                            index = index,
                            selected = ep.data == selectedData,
                            seriesPosterUrl = posterUrl,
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
        PosterImage(
            title = title,
            posterUrl = posterUrl,
            year = year,
            modifier = Modifier.fillMaxSize(),
        )
        // Scrim atas untuk keterbacaan tombol kembali, scrim bawah menyambung ke latar.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.45f),
                            Color.Transparent,
                            MovioColors.Bg,
                        ),
                        startY = 0f,
                        endY = Float.POSITIVE_INFINITY,
                    ),
                ),
        )
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(MovioSpacing.Md)
                .size(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MovioColors.Scrim),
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
private fun SourceCard(sibling: SourceTitle, active: Boolean, onClick: () -> Unit) {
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
            .clickable(enabled = !active, onClick = onClick)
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
