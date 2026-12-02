package id.movio.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val MovioDarkColors = darkColorScheme(
    primary = MovioColors.Accent,
    onPrimary = MovioColors.OnAccent,
    background = MovioColors.Bg,
    onBackground = MovioColors.TextPrimary,
    surface = MovioColors.Surface,
    onSurface = MovioColors.TextPrimary,
    surfaceVariant = MovioColors.SurfaceRaised,
    onSurfaceVariant = MovioColors.TextSecondary,
    outline = MovioColors.LineStrong,
    error = MovioColors.Destructive,
    onError = MovioColors.TextPrimary,
)

@Composable
fun MovioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MovioDarkColors,
        typography = MovioMaterialTypography,
        content = content,
    )
}
