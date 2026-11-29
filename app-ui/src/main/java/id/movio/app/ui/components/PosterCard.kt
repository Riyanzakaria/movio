package id.movio.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioMotion
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.GroupedTitle
import id.movio.domain.PosterMachine
import id.movio.domain.SourceTitle
import id.movio.domain.TitleKind

/** Label jenis dalam Bahasa Indonesia untuk kartu dan Detail. */
fun kindLabel(kind: TitleKind): String = when (kind) {
    TitleKind.MOVIE -> "Film"
    TitleKind.SERIES -> "Serial"
    TitleKind.ANIME -> "Anime"
    TitleKind.ASIAN_DRAMA -> "Drama Asia"
    TitleKind.LIVE -> "Live"
    TitleKind.CARTOON -> "Kartun"
    TitleKind.TORRENT -> "Torrent"
    TitleKind.ADULT -> "Dewasa"
    TitleKind.OTHER -> ""
}

/** Batas rasio sadar aspek: gambar lebih lebar dari ini dianggap lanskap. */
private const val LANDSCAPE_RATIO = 1.15f

/**
 * Poster judul: gambar dari sumbernya (Coil, crossfade, cache cakram Coil)
 * di atas Poster Mesin yang selalu menjadi lapisan bawah/placeholder, jadi
 * poster yang hilang atau gagal dimuat tidak pernah meninggalkan kotak
 * kosong.
 *
 * Aturan gambar per slot: gambar lanskap (rasio
 * intrinsik > 1,15 — misalnya cuplikan episode beresolusi rendah) dirender
 * UTUH dengan ContentScale.Fit di atas Poster Mesin, tidak pernah
 * dipotong-zum ke bingkai poster; gambar potret/2:3 memakai Crop.
 * [showMachineText] mematikan teks bawaan Poster Mesin untuk slot yang
 * sudah membawa teksnya sendiri (hero, backdrop, thumbnail mini-player).
 */
@Composable
fun PosterImage(
    title: String,
    posterUrl: String?,
    year: Int?,
    modifier: Modifier = Modifier,
    showMachineText: Boolean = true,
) {
    Box(modifier = modifier.clip(RoundedCornerShape(MovioRadius.Poster))) {
        PosterMachineView(
            spec = PosterMachine.spec(title, PosterMachine.DEFAULT_GENRE, year ?: 0),
            modifier = Modifier.fillMaxSize(),
            showText = showMachineText,
        )
        if (posterUrl != null) {
            val context = LocalContext.current
            val request = remember(posterUrl) {
                ImageRequest.Builder(context)
                    .data(posterUrl)
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                loading = { /* Poster Mesin di bawah sudah menjadi placeholder. */ },
                error = { /* Gagal muat: Poster Mesin tetap tampil, tanpa kotak kosong. */ },
                success = {
                    val size = painter.intrinsicSize
                    val ratio = if (size.width > 0f && size.height > 0f &&
                        size.width.isFinite() && size.height.isFinite()
                    ) {
                        size.width / size.height
                    } else {
                        0f
                    }
                    if (ratio > LANDSCAPE_RATIO) {
                        // Gambar lanskap tampil utuh di tengah slot; pita atas
                        // dan bawahnya diisi Poster Mesin TANPA teks, supaya
                        // teks mesin tidak bertabrakan dengan gambar asli.
                        PosterMachineView(
                            spec = PosterMachine.spec(title, PosterMachine.DEFAULT_GENRE, year ?: 0),
                            modifier = Modifier.fillMaxSize(),
                            showText = false,
                        )
                    }
                    Image(
                        painter = painter,
                        contentDescription = title,
                        contentScale = if (ratio > LANDSCAPE_RATIO) {
                            ContentScale.Fit
                        } else {
                            ContentScale.Crop
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                },
            )
        }
    }
}

/** Lencana kualitas — hanya dari field quality nyata milik judul itu. */
@Composable
private fun QualityChip(quality: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(MovioRadius.Chip))
            .background(MovioColors.Scrim)
            .padding(horizontal = MovioSpacing.Sm, vertical = MovioSpacing.Xs),
    ) {
        Text(text = quality, style = MovioType.Caption, color = MovioColors.TextPrimary)
    }
}

@Composable
private fun AdultChip(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(MovioRadius.Chip))
            .background(MovioColors.Danger)
            .padding(horizontal = MovioSpacing.Sm, vertical = MovioSpacing.Xs),
    ) {
        Text(text = "Dewasa", style = MovioType.Caption, color = MovioColors.OnAccent)
    }
}

/**
 * Kartu judul dari satu sumber (rel Beranda). Anggaran tampilan keras:
 * judul maks 2 baris + elipsis, meta maks 1 baris + elipsis. Masuk dengan
 * koreografi token (fade + naik), membalas tekan dengan skala, dan poster
 * menjadi elemen bersama menuju Detail.
 */
@Composable
fun TitleCard(item: SourceTitle, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .movioEntrance()
            .movioPressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        Box {
            PosterImage(
                title = item.name,
                posterUrl = item.posterUrl,
                year = item.year,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .posterSharedElement(posterSharedKey(item.providerId, item.url)),
            )
            if (item.isAdult) {
                AdultChip(modifier = Modifier.align(Alignment.TopStart).padding(MovioSpacing.Xs))
            }
            item.quality?.takeIf { it.isNotBlank() }?.let { quality ->
                QualityChip(
                    quality = quality,
                    modifier = Modifier.align(Alignment.TopEnd).padding(MovioSpacing.Xs),
                )
            }
        }
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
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

/** Kartu judul hasil gabungan banyak sumber (hasil Cari). Anggaran sama. */
@Composable
fun GroupedTitleCard(group: GroupedTitle, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val item = group.primary
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .movioEntrance()
            .movioPressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        Box {
            PosterImage(
                title = item.name,
                posterUrl = item.posterUrl,
                year = item.year,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .posterSharedElement(posterSharedKey(item.providerId, item.url)),
            )
            if (item.isAdult) {
                AdultChip(modifier = Modifier.align(Alignment.TopStart).padding(MovioSpacing.Xs))
            }
            item.quality?.takeIf { it.isNotBlank() }?.let { quality ->
                QualityChip(
                    quality = quality,
                    modifier = Modifier.align(Alignment.TopEnd).padding(MovioSpacing.Xs),
                )
            }
            if (group.sources.size > 1) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(MovioSpacing.Xs)
                        .clip(RoundedCornerShape(MovioRadius.Chip))
                        .background(MovioColors.Scrim)
                        .padding(horizontal = MovioSpacing.Sm, vertical = MovioSpacing.Xs),
                ) {
                    Text(
                        text = "${group.sources.size} sumber",
                        style = MovioType.Caption,
                        color = MovioColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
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

/** Kotak skeleton poster saat katalog dimuat. */
@Composable
fun PosterSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(MovioMotion.ShimmerMs),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "shimmerAlpha",
    )
    Box(
        modifier = modifier
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(MovioRadius.Poster))
            .background(MovioColors.SurfaceRaised.copy(alpha = alpha)),
    )
}
