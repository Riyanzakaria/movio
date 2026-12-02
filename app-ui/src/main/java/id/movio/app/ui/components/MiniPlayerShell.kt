package id.movio.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.data.EpisodeFrameStore
import id.movio.app.player.PlayerSession
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioType
import id.movio.domain.LibraryFormat

/**
 * Mini-player mengambang di atas pil navigasi (sesuai spesimen.html):
 * hanya muncul bila ada sesi aktif di PlayerSession, kartu 14dp (#17171F),
 * gambar mini 16:9 64×36dp, judul 13sp bold, status 11.5sp, tombol buka bulat 40dp putih, tombol tutup 36dp.
 */
@Composable
fun MiniPlayerShell(
    title: String,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val request = PlayerSession.request?.takeIf { it.title == title }
    val sessionResumeMs = request?.let {
        PlayerSession.positions.get(
            PlayerSession.positions.key(it.title, it.positionKeySeed, it.data),
        )
    } ?: 0L
    val resumeMs = sessionResumeMs
    val subtitle = when {
        resumeMs > 0L -> listOfNotNull(
            request?.episodeLabel,
            "Lanjutkan dari ${LibraryFormat.clock(resumeMs)}",
        ).joinToString(" • ")
        !request?.episodeLabel.isNullOrBlank() -> request.episodeLabel.orEmpty()
        else -> "Siap dilanjutkan"
    }
    val localFramePath = request?.let { req ->
        EpisodeFrameStore.framePathFor(
            context = context,
            titleKey = req.titleKey.ifEmpty { req.title },
            episodeNumber = req.episodeNumberAt(req.episodeIndex),
            episodeIndex = req.episodeIndex.coerceAtLeast(0),
        )
    }

    val shape = RoundedCornerShape(MovioRadius.Card)
    val rowInteraction = remember { MutableInteractionSource() }
    val openInteraction = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(16.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(MovioColors.SurfaceRaised)
            .border(1.dp, MovioColors.LineStrong, shape)
            .movioPressScale(rowInteraction)
            .clickable(interactionSource = rowInteraction, onClick = onOpen)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PosterImage(
            title = title,
            posterUrl = request?.posterUrl,
            localFilePath = localFramePath,
            year = request?.year,
            showMachineText = false,
            forceCrop = true,
            cornerRadius = 8.dp,
            modifier = Modifier.size(width = 64.dp, height = 36.dp),
        )
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MovioType.Label,
                color = MovioColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MovioType.CardState,
                color = MovioColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MovioColors.Accent)
                .movioPressScale(openInteraction)
                .clickable(interactionSource = openInteraction, onClick = onOpen),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = PlayIcon,
                contentDescription = "Lanjutkan memutar",
                tint = MovioColors.OnAccent,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = CloseIcon,
                contentDescription = "Tutup pemutar mini",
                tint = MovioColors.TextSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
