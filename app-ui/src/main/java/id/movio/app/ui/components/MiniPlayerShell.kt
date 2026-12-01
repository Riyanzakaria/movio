package id.movio.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.data.LibraryRuntime
import id.movio.app.player.PlayerSession
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.LibraryFormat

/**
 * Bar mini-player di atas bilah navigasi. Komponen ini hanya dipasang oleh
 * pemanggil saat ada sesi putar (PlayerSession.sessionTitle != null); tanpa
 * sesi tidak ada bar sama sekali — logika itu milik pemanggil dan tidak
 * berubah di sini.
 *
 * Isi bar diambil dari sesi yang nyata: thumbnail poster judul sesi, judul
 * (maks 1 baris), dan keterangan lanjut putar "Dilanjutkan dari mm:ss" dari
 * posisi tersimpan sesi bila ada (selain itu label episode sesi, lalu ajakan
 * membuka pemutar). Tidak ada tombol jeda di bar ini: belum ada putar latar
 * yang nyata untuk dijeda dari cangkang, jadi kontrol semacam itu tidak
 * dipalsukan. Mengetuk bar membuka kembali pemutar; tombol tutup mengakhiri
 * sesi.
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
    // Label posisi membaca posisi persisten perpustakaan bila sesi tidak
    // menyimpannya (mis. proses baru saja lahir kembali): yang tampil
    // adalah posisi yang benar-benar akan dilanjutkan.
    var persistentResumeMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(request?.titleKey, request?.episodeIndex) {
        val req = request ?: return@LaunchedEffect
        if (req.titleKey.isEmpty()) return@LaunchedEffect
        persistentResumeMs = LibraryRuntime.read(context) {
            it.resumePositionMs(req.titleKey, req.episodeNumberAt(req.episodeIndex), req.episodeIndex)
        }
    }
    val resumeMs = if (sessionResumeMs > 0L) sessionResumeMs else persistentResumeMs
    val subtitle = when {
        resumeMs > 0L -> "Dilanjutkan dari ${LibraryFormat.clock(resumeMs)}"
        request?.episodeLabel != null -> request.episodeLabel
        else -> "Ketuk untuk membuka pemutar"
    }
    Surface(
        color = MovioColors.SurfaceRaised,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onOpen)
                .padding(
                    horizontal = MovioSpacing.ScreenPadding,
                    vertical = MovioSpacing.Sm,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PosterImage(
                title = title,
                posterUrl = request?.posterUrl,
                year = null,
                showMachineText = false,
                modifier = Modifier
                    .width(40.dp)
                    .height(60.dp),
            )
            Spacer(modifier = Modifier.width(MovioSpacing.Md))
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
                    style = MovioType.Caption,
                    color = if (resumeMs > 0L) MovioColors.Accent else MovioColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = CloseIcon,
                    contentDescription = "Tutup sesi putar",
                    tint = MovioColors.TextSecondary,
                )
            }
        }
    }
}
