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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import id.movio.app.ui.theme.MovioScrim
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.GroupedTitle
import id.movio.domain.PosterMachine
import id.movio.domain.SourceTitle
import id.movio.domain.TitleKind
import id.movio.domain.TitleNameCleaner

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

/** Jumlah percobaan muat satu sampul sebelum menyerah ke Poster Mesin. */
private const val POSTER_MAX_ATTEMPTS = 3

/** Jeda antar percobaan muat sampul (mili detik), naik bertingkat. */
private val POSTER_RETRY_DELAYS_MS = longArrayOf(2_000L, 5_000L)

/**
 * Poster judul: gambar dari sumbernya (Coil, crossfade, cache cakram Coil)
 * di atas Poster Mesin yang selalu menjadi lapisan bawah/placeholder, jadi
 * poster yang hilang atau gagal dimuat tidak pernah meninggalkan kotak
 * kosong.
 *
 * Keadaan muat dibuat jujur. Selama gambar masih di jalan — termasuk
 * selama percobaan ulang — Poster Mesin tampil TANPA teks judulnya,
 * supaya satu rel yang sedang memuat tidak terbaca sebagai rel yang
 * memang tidak punya sampul. Teks Poster Mesin hanya muncul bila
 * sampul sungguh menyerah: URL kosong, atau semua percobaan gagal.
 * Percobaan ulang itu perlu karena sebagian host sampul lambat saat
 * dingin (rantai alih + transkode), dan kegagalan sesaat tidak boleh
 * menjadi wajah permanen satu judul selama sesi.
 *
 * Gambar yang berhasil selalu memenuhi bingkai (Crop). Rel Beranda
 * menghindari potongan gambar lanskap dengan beralih ke kartu lanskap
 * begitu rasio isi diketahui lewat [onRatioKnown]; di kisi tetap
 * (hasil Cari, Koleksi), gambar lanskap terpotong tengah — terbaca
 * sebagai pilihan bingkai, bukan kerusakan. [forceCrop] dipertahankan
 * untuk kompatibilitas pemanggil lama; perilakunya kini bawaan.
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
    forceCrop: Boolean = false,
    onRatioKnown: ((Float) -> Unit)? = null,
    contentScale: ContentScale = ContentScale.Crop,
) {
    var attempt by remember(posterUrl) { mutableIntStateOf(0) }
    var retryPending by remember(posterUrl) { mutableStateOf(false) }
    var gaveUp by remember(posterUrl) { mutableStateOf(false) }
    LaunchedEffect(retryPending) {
        if (retryPending) {
            kotlinx.coroutines.delay(POSTER_RETRY_DELAYS_MS[attempt.coerceIn(0, POSTER_RETRY_DELAYS_MS.lastIndex)])
            retryPending = false
            attempt++
        }
    }
    Box(modifier = modifier.clip(RoundedCornerShape(MovioRadius.Poster))) {
        PosterMachineView(
            spec = PosterMachine.spec(title, PosterMachine.DEFAULT_GENRE, year ?: 0),
            modifier = Modifier.fillMaxSize(),
            showText = showMachineText && (posterUrl == null || gaveUp),
        )
        if (posterUrl != null && !gaveUp) {
            val context = LocalContext.current
            // Percobaan pertama memakai varian terbesar dari alamat
            // berpola ukuran kecil bila ada; kegagalannya jatuh ke
            // alamat asal pada percobaan berikutnya, jadi sampul tidak
            // pernah hilang hanya karena varian besar tidak disimpan
            // situs sumbernya.
            val effectiveUrl = if (attempt == 0) {
                id.movio.app.data.PosterRequests.upgradedUrl(posterUrl) ?: posterUrl
            } else {
                posterUrl
            }
            val request = remember(effectiveUrl, attempt) {
                id.movio.app.data.PosterRequests.builder(context, effectiveUrl)
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                loading = { /* Poster Mesin tanpa teks di bawah menjadi placeholder. */ },
                error = {
                    // Gagal sesaat bukan vonis akhir: jadwalkan percobaan
                    // berikutnya; menyerah hanya sesudah percobaan terakhir.
                    if (attempt < POSTER_MAX_ATTEMPTS - 1) {
                        retryPending = true
                    } else {
                        gaveUp = true
                    }
                },
                success = {
                    val size = painter.intrinsicSize
                    val ratio = if (size.width > 0f && size.height > 0f &&
                        size.width.isFinite() && size.height.isFinite()
                    ) {
                        size.width / size.height
                    } else {
                        0f
                    }
                    if (ratio > 0f) onRatioKnown?.invoke(ratio)
                    Image(
                        painter = painter,
                        contentDescription = title,
                        contentScale = contentScale,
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
            .background(MovioScrim.Card)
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
 *
 * Dua bentuk mengikuti isi rel: kartu poster 2:3 bawaan, dan kartu
 * lanskap 16:9 ([landscape]) untuk rel berisi cuplikan lanskap — gambar
 * lanskap di bingkai potret hanya tampil sebagai pita tipis mengambang
 * di atas pengisi, jadi rel seperti itu digambar melebar dan gambarnya
 * memenuhi bingkai. Nama tampil adalah nama bersih dari
 * [TitleNameCleaner]; token kualitas yang terambil darinya menjadi
 * lencana bila provider tidak menyediakan field kualitas sendiri.
 */
@Composable
fun TitleCard(
    item: SourceTitle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    landscape: Boolean = false,
    onPosterRatio: ((Float) -> Unit)? = null,
) {
    val cleaned = remember(item.name) { TitleNameCleaner.clean(item.name) }
    val badge = item.quality?.takeIf { it.isNotBlank() } ?: cleaned.quality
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
                title = cleaned.name,
                posterUrl = item.posterUrl,
                year = item.year,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (landscape) 16f / 9f else 2f / 3f)
                    .posterSharedElement(posterSharedKey(item.providerId, item.url)),
                forceCrop = landscape,
                onRatioKnown = onPosterRatio,
            )
            if (item.isAdult) {
                AdultChip(modifier = Modifier.align(Alignment.TopStart).padding(MovioSpacing.Xs))
            }
            badge?.let { quality ->
                QualityChip(
                    quality = quality,
                    modifier = Modifier.align(Alignment.TopEnd).padding(MovioSpacing.Xs),
                )
            }
        }
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        Text(
            text = cleaned.name,
            style = MovioType.Label,
            color = MovioColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val meta = listOfNotNull(
            item.year?.toString(),
            kindLabel(item.kind).ifEmpty { null },
            cleaned.language,
            badge,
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
    val cleaned = remember(item.name) { TitleNameCleaner.clean(item.name) }
    val badge = item.quality?.takeIf { it.isNotBlank() } ?: cleaned.quality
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
                title = cleaned.name,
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
            badge?.let { quality ->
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
                        .background(MovioScrim.Card)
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
            text = cleaned.name,
            style = MovioType.Label,
            color = MovioColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val meta = listOfNotNull(
            item.year?.toString(),
            kindLabel(item.kind).ifEmpty { null },
            cleaned.language,
            badge,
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
