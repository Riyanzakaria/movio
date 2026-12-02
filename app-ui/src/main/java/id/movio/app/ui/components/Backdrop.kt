package id.movio.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioScrim
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.PosterMachine
import id.movio.domain.SourceTitle

/** Fraksi rona ambient hero dari token ambient.homeHeroGlowOpacityPct (12%). */
private const val HERO_GLOW_ALPHA = 0.12f

/** Warna palet Poster Mesin sebuah judul, untuk rona ambient hero. */
private fun paletteColor(hex: String): Color =
    Color(hex.removePrefix("#").toLong(16) or 0xFF000000L)

/**
 * Hero Beranda sinematik: panggung lebar (rasio ±3:2) dari poster judul itu
 * sendiri — tidak ada URL backdrop di data, jadi poster dibesarkan di
 * belakang scrim gradasi ke warna latar token, dengan rona ambient dari
 * palet Poster Mesin judul pada 12%. Isi: chip "UNGGULAN", judul gaya
 * Display (maks 2 baris + elipsis), meta (maks 1 baris), tombol Putar koral
 * dan tombol Detail gelap. Keduanya aksi nyata dari pemanggil.
 */
@Composable
fun BackdropHero(
    item: SourceTitle,
    onPlay: () -> Unit,
    onDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = PosterMachine.spec(item.name, PosterMachine.DEFAULT_GENRE, item.year ?: 0)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(3f / 2f)
            .clip(RoundedCornerShape(MovioRadius.Card))
            .background(MovioColors.Bg),
    ) {
        // Latar: sampul yang sama diburamkan memenuhi bingkai; depan:
        // sampul utuh pada ketajaman aslinya. Gambar sumber umumnya
        // potret kecil — meregangkannya memenuhi bingkai lebar membuat
        // gambar lembek, sedangkan komposisi ini menampilkannya apa
        // adanya dan tetap sinematik.
        PosterImage(
            title = item.name,
            posterUrl = item.posterUrl,
            year = item.year,
            showMachineText = false,
            modifier = Modifier
                .fillMaxSize()
                .blur(28.dp),
        )
        PosterImage(
            title = item.name,
            posterUrl = item.posterUrl,
            year = item.year,
            showMachineText = false,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        // Rona ambient palet Poster Mesin pada 12% (token ambient hero).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(paletteColor(spec.paletteTop).copy(alpha = HERO_GLOW_ALPHA)),
        )
        // Scrim keluarga token "hero": gradasi ke warna latar supaya teks selalu terbaca.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(colors = MovioScrim.Hero)),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(MovioSpacing.Lg),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(MovioRadius.Chip))
                    .background(MovioColors.Accent)
                    .padding(horizontal = MovioSpacing.Sm, vertical = MovioSpacing.Xs),
            ) {
                Text(text = "UNGGULAN", style = MovioType.Caption, color = MovioColors.OnAccent)
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            Text(
                text = id.movio.domain.TitleNameCleaner.clean(item.name).name,
                style = MovioType.DisplayHero,
                color = MovioColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                item.year?.toString(),
                kindLabel(item.kind).ifEmpty { null },
                item.quality ?: id.movio.domain.TitleNameCleaner.clean(item.name).quality,
                item.providerName,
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
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            Row(horizontalArrangement = Arrangement.spacedBy(MovioSpacing.Sm)) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MovioColors.Accent,
                        contentColor = MovioColors.OnAccent,
                    ),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(
                        imageVector = PlayIcon,
                        contentDescription = null,
                        tint = MovioColors.OnAccent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(MovioSpacing.Xs))
                    Text(text = "Putar", style = MovioType.Label)
                }
                Button(
                    onClick = onDetail,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MovioColors.SurfaceRaised,
                        contentColor = MovioColors.TextPrimary,
                    ),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(text = "Detail", style = MovioType.Label)
                }
            }
        }
        if (item.isAdult) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(MovioSpacing.Md)
                    .clip(RoundedCornerShape(MovioRadius.Chip))
                    .background(MovioColors.Danger)
                    .padding(horizontal = MovioSpacing.Sm, vertical = MovioSpacing.Xs),
            ) {
                Text(text = "Dewasa", style = MovioType.Caption, color = MovioColors.OnAccent)
            }
        }
    }
}

/**
 * Backdrop Detail (16:9): poster judul dibesarkan di belakang scrim gradasi
 * ke warna latar. Bila [onPlay] diberikan, tombol putar lingkaran koral
 * besar tampil di tengah — selalu terjangkau tanpa menggulir melewati isi.
 */
@Composable
fun BackdropImage(
    title: String,
    posterUrl: String?,
    year: Int?,
    modifier: Modifier = Modifier,
    onPlay: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(MovioColors.Bg),
    ) {
        PosterImage(
            title = title,
            posterUrl = posterUrl,
            year = year,
            showMachineText = false,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            MovioColors.Bg.copy(alpha = 0.45f),
                            MovioColors.Bg,
                        ),
                    ),
                ),
        )
        if (onPlay != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MovioColors.Accent)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = PlayIcon,
                    contentDescription = "Putar",
                    tint = MovioColors.OnAccent,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}
