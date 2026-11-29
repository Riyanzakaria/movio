package id.movio.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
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
import id.movio.app.data.CompanionCallException
import id.movio.app.data.UserFacingError
import id.movio.app.data.SubtitleProbe
import id.movio.app.ui.components.PosterImage
import id.movio.app.ui.components.kindLabel
import id.movio.app.ui.components.languageLabel
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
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
 * Detail judul: metadata, baris senyap sumber, Sheet Ganti Sumber untuk
 * judul multi-sumber, daftar episode, dan keadaan subtitle yang dibuktikan
 * dari sumbernya sebelum memutar.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    var showSources by remember { mutableStateOf(false) }
    var selectedData by remember { mutableStateOf<String?>(null) }
    var probe by remember { mutableStateOf<ProbeUi>(ProbeUi.Idle) }

    LaunchedEffect(source, loadKey) {
        ui = DetailUi.Loading
        probe = ProbeUi.Idle
        selectedData = null
        ui = try {
            val repo = CatalogRuntime.repository(context)
            val detail = repo.loadDetail(source.first, source.second)
            val siblings = repo.siblingsOf(source.first, source.second)
            val providerName = siblings.firstOrNull { it.providerId == source.first }?.providerName
                ?: repo.providersInfo().firstOrNull { it.id == source.first }?.name
                ?: source.first
            selectedData = detail.dataUrl ?: detail.episodes.firstOrNull()?.data
            DetailUi.Loaded(detail, providerName, siblings)
        } catch (e: Exception) {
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
        } catch (e: Exception) {
            ProbeUi.Done(SubtitleProbe(SubtitleState.Unknown, linkCount = 0, failed = true))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TextButton(onClick = onBack) {
            Text(text = "‹ Kembali", style = MovioType.Label, color = MovioColors.TextPrimary)
        }
        when (val s = ui) {
            DetailUi.Loading -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(MovioSpacing.ScreenPadding),
            ) {
                Row {
                    PosterImage(
                        title = title,
                        posterUrl = posterUrl,
                        year = null,
                        modifier = Modifier
                            .width(110.dp)
                            .height(165.dp),
                    )
                    Spacer(modifier = Modifier.width(MovioSpacing.Lg))
                    Text(text = title, style = MovioType.Title, color = MovioColors.TextPrimary)
                }
                Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
                Text(text = "Memuat detail…", style = MovioType.Body, color = MovioColors.TextSecondary)
            }
            is DetailUi.Failed -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(MovioSpacing.ScreenPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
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
            }
            is DetailUi.Loaded -> {
                val detail = s.detail
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(MovioSpacing.ScreenPadding),
                ) {
                    Row {
                        PosterImage(
                            title = detail.name,
                            posterUrl = posterUrl,
                            year = detail.year,
                            modifier = Modifier
                                .width(110.dp)
                                .height(165.dp),
                        )
                        Spacer(modifier = Modifier.width(MovioSpacing.Lg))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = detail.name, style = MovioType.Title, color = MovioColors.TextPrimary)
                            val meta = listOfNotNull(
                                detail.year?.toString(),
                                kindLabel(detail.kind).ifEmpty { null },
                                detail.showStatus,
                            ).joinToString(" · ")
                            if (meta.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                                Text(text = meta, style = MovioType.BodySmall, color = MovioColors.TextSecondary)
                            }
                            Spacer(modifier = Modifier.height(MovioSpacing.Md))
                            Text(
                                text = "Sumber: ${s.providerName}",
                                style = MovioType.Caption,
                                color = MovioColors.TextSecondary,
                            )
                            if (s.siblings.size > 1) {
                                TextButton(onClick = { showSources = true }) {
                                    Text(
                                        text = "Ganti sumber (${s.siblings.size})",
                                        style = MovioType.Label,
                                        color = MovioColors.Accent,
                                    )
                                }
                            }
                        }
                    }
                    val plot = detail.plot
                    if (!plot.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                        Text(text = plot, style = MovioType.Body, color = MovioColors.TextPrimary)
                    }

                    val playData = selectedData
                    if (playData == null) {
                        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
                        Text(
                            text = "Sumber ini tidak menyediakan tautan putar untuk judul ini.",
                            style = MovioType.Body,
                            color = MovioColors.TextSecondary,
                        )
                    }
                    if (playData != null) {
                        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
                        Button(
                            onClick = {
                                val epIndex = detail.episodes.indexOfFirst { it.data == playData }
                                onPlay(
                                    id.movio.app.player.PlayerRequest(
                                        title = detail.name,
                                        providerId = source.first,
                                        providerName = s.providerName,
                                        data = playData,
                                        episodeLabel = if (epIndex >= 0) {
                                            episodeLabel(detail.episodes[epIndex])
                                        } else {
                                            null
                                        },
                                        episodes = detail.episodes,
                                        episodeIndex = epIndex,
                                        siblings = s.siblings,
                                        posterUrl = posterUrl,
                                        detailUrl = source.second,
                                    ),
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MovioColors.Accent,
                                contentColor = MovioColors.OnAccent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp),
                        ) {
                            Text(text = "Putar", style = MovioType.Label)
                        }
                    }

                    Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
                    Text(text = "Subtitle", style = MovioType.Label, color = MovioColors.TextSecondary)
                    Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                    Text(
                        text = subtitleText(probe),
                        style = MovioType.Body,
                        color = MovioColors.TextPrimary,
                    )

                    if (detail.episodes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
                        Text(
                            text = "Episode (${detail.episodes.size})",
                            style = MovioType.Headline,
                            color = MovioColors.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                        Text(
                            text = "Ketuk episode untuk memilihnya — keterangan subtitle mengikuti pilihan, lalu ketuk Putar.",
                            style = MovioType.Caption,
                            color = MovioColors.TextSecondary,
                        )
                        Spacer(modifier = Modifier.height(MovioSpacing.Md))
                        for (ep in detail.episodes) {
                            val selected = ep.data == selectedData
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = MovioSpacing.Xxl + MovioSpacing.Xxl)
                                    .clip(RoundedCornerShape(MovioRadius.Button))
                                    .background(if (selected) MovioColors.SurfaceRaised else MovioColors.Surface)
                                    .clickable { selectedData = ep.data }
                                    .padding(horizontal = MovioSpacing.Md, vertical = MovioSpacing.Sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = episodeLabel(ep),
                                    style = MovioType.Body,
                                    color = if (selected) MovioColors.Accent else MovioColors.TextPrimary,
                                )
                            }
                            Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                        }
                    }
                    Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
                }

                if (showSources) {
                    ModalBottomSheet(
                        onDismissRequest = { showSources = false },
                        containerColor = MovioColors.Surface,
                    ) {
                        Column(modifier = Modifier.padding(MovioSpacing.ScreenPadding)) {
                            Text(text = "Ganti sumber", style = MovioType.Title, color = MovioColors.TextPrimary)
                            Spacer(modifier = Modifier.height(MovioSpacing.Md))
                            for (sib in s.siblings) {
                                val active = sib.providerId == source.first && sib.url == source.second
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = MovioSpacing.Xxl + MovioSpacing.Xxl)
                                        .clip(RoundedCornerShape(MovioRadius.Button))
                                        .background(if (active) MovioColors.SurfaceRaised else MovioColors.Surface)
                                        .clickable {
                                            showSources = false
                                            if (!active) source = sib.providerId to sib.url
                                        }
                                        .padding(MovioSpacing.Md),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text(
                                            text = sib.providerName,
                                            style = MovioType.Body,
                                            color = if (active) MovioColors.Accent else MovioColors.TextPrimary,
                                        )
                                        val sub = listOfNotNull(
                                            languageLabel(sib.providerLang).ifEmpty { null },
                                            sib.quality,
                                        ).joinToString(" · ")
                                        if (sub.isNotEmpty()) {
                                            Text(text = sub, style = MovioType.Caption, color = MovioColors.TextSecondary)
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                            }
                            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
                        }
                    }
                }
            }
        }
    }
}

private fun episodeLabel(ep: id.movio.domain.EpisodeData): String {
    val name = ep.name?.takeIf { it.isNotBlank() }
    return when {
        ep.season != null && ep.episode != null -> "S${ep.season} · E${ep.episode}" + (name?.let { " — $it" } ?: "")
        ep.episode != null -> "Episode ${ep.episode}" + (name?.let { " — $it" } ?: "")
        name != null -> name
        else -> "Episode"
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
