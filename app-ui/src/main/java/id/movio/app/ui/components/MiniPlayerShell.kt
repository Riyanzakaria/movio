package id.movio.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType

/**
 * Bar mini-player di atas bilah navigasi. Komponen ini hanya dipasang saat
 * ada sesi putar; tanpa sesi tidak ada bar sama sekali. Mengetuk bar
 * membuka kembali pemutar, tombol tutup mengakhiri sesi.
 */
@Composable
fun MiniPlayerShell(
    title: String,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MovioColors.SurfaceRaised,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onOpen)
                .padding(
                    horizontal = MovioSpacing.ScreenPadding,
                    vertical = MovioSpacing.Md,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MovioMark(modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(MovioSpacing.Md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MovioType.Label,
                    color = MovioColors.TextPrimary,
                    maxLines = 1,
                )
                Text(
                    text = "Ketuk untuk membuka pemutar",
                    style = MovioType.Caption,
                    color = MovioColors.TextSecondary,
                )
            }
            IconButton(onClick = onOpen, modifier = Modifier.size(MovioSpacing.Xxl + MovioSpacing.Xxl)) {
                Icon(
                    imageVector = PlayIcon,
                    contentDescription = "Buka pemutar",
                    tint = MovioColors.Accent,
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(MovioSpacing.Xxl + MovioSpacing.Xxl)) {
                Icon(
                    imageVector = CloseIcon,
                    contentDescription = "Tutup sesi putar",
                    tint = MovioColors.TextSecondary,
                )
            }
        }
    }
}
