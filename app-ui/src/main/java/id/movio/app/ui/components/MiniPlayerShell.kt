package id.movio.app.ui.components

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
 * Cangkang mini-player WP0: struktur baris putar di atas bilah navigasi,
 * dalam keadaan kosong yang jujur ("Belum ada sesi putar") dengan kontrol
 * nonaktif. Pada WP4 komponen ini menjadi kondisional mengikuti sesi putar
 * (dok. 20: mini-player tampil saat ada sesi) dan terhubung ke Media3.
 */
@Composable
fun MiniPlayerShell(modifier: Modifier = Modifier) {
    Surface(
        color = MovioColors.SurfaceRaised,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = MovioSpacing.ScreenPadding,
                vertical = MovioSpacing.Md,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MovioMark(modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(MovioSpacing.Md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Belum ada sesi putar",
                    style = MovioType.Label,
                    color = MovioColors.TextPrimary,
                )
                Text(
                    text = "Mini-player aktif saat ada putar",
                    style = MovioType.Caption,
                    color = MovioColors.TextSecondary,
                )
            }
            IconButton(onClick = {}, enabled = false, modifier = Modifier.size(MovioSpacing.Xxl + MovioSpacing.Xxl)) {
                Icon(
                    imageVector = PlayIcon,
                    contentDescription = "Putar (belum ada sesi)",
                    tint = MovioColors.Accent.copy(alpha = 0.4f),
                )
            }
            IconButton(onClick = {}, enabled = false, modifier = Modifier.size(MovioSpacing.Xxl + MovioSpacing.Xxl)) {
                Icon(
                    imageVector = NextIcon,
                    contentDescription = "Berikutnya (belum ada sesi)",
                    tint = MovioColors.TextDisabled,
                )
            }
        }
    }
}
