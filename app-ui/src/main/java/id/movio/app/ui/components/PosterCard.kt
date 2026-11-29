package id.movio.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import id.movio.app.data.PosterLoader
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

/**
 * Poster judul: gambar dari sumbernya bila berhasil dimuat; Poster Mesin
 * selalu menjadi lapisan bawahnya, jadi poster yang hilang atau gagal dimuat
 * tidak pernah meninggalkan kotak kosong.
 */
@Composable
fun PosterImage(title: String, posterUrl: String?, year: Int?, modifier: Modifier = Modifier) {
    Box(modifier = modifier.clip(RoundedCornerShape(MovioRadius.Poster))) {
        PosterMachineView(
            spec = PosterMachine.spec(title, PosterMachine.DEFAULT_GENRE, year ?: 0),
            modifier = Modifier.fillMaxSize(),
        )
        if (posterUrl != null) {
            var bitmap by remember(posterUrl) { mutableStateOf<android.graphics.Bitmap?>(null) }
            LaunchedEffect(posterUrl) { bitmap = PosterLoader.load(posterUrl) }
            bitmap?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** Kartu judul dari satu sumber (rel Beranda). */
@Composable
fun TitleCard(item: SourceTitle, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.clickable(onClick = onClick)) {
        Box {
            PosterImage(
                title = item.name,
                posterUrl = item.posterUrl,
                year = item.year,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f),
            )
            if (item.isAdult) AdultChip(modifier = Modifier.align(Alignment.TopStart).padding(MovioSpacing.Xs))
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
            )
        }
    }
}

/** Kartu judul hasil gabungan banyak sumber (hasil Cari). */
@Composable
fun GroupedTitleCard(group: GroupedTitle, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val item = group.primary
    Column(modifier = modifier.clickable(onClick = onClick)) {
        Box {
            PosterImage(
                title = item.name,
                posterUrl = item.posterUrl,
                year = item.year,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f),
            )
            if (item.isAdult) AdultChip(modifier = Modifier.align(Alignment.TopStart).padding(MovioSpacing.Xs))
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
        ).joinToString(" · ")
        if (meta.isNotEmpty()) {
            Text(
                text = meta,
                style = MovioType.Caption,
                color = MovioColors.TextSecondary,
                maxLines = 1,
            )
        }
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
