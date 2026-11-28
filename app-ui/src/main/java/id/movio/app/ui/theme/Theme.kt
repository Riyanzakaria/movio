package id.movio.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/**
 * Tema Movio: dark-first sinematik (dok. 20). Tema terang bukan scope MVP;
 * struktur token menyisakan tempatnya. Material 3 hidup DI BAWAH token ini —
 * tidak ada warna/font di luar token.
 */
private val MovioDarkColors = darkColorScheme(
    primary = MovioColors.Accent,
    onPrimary = MovioColors.OnAccent,
    background = MovioColors.Bg,
    onBackground = MovioColors.TextPrimary,
    surface = MovioColors.Surface,
    onSurface = MovioColors.TextPrimary,
    surfaceVariant = MovioColors.SurfaceRaised,
    onSurfaceVariant = MovioColors.TextSecondary,
    outline = MovioColors.Line,
    error = MovioColors.Danger,
    onError = MovioColors.OnAccent,
)

@Composable
fun MovioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MovioDarkColors,
        typography = MovioMaterialTypography,
        content = content,
    )
}
