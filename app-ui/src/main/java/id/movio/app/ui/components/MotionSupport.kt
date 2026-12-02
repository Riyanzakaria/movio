package id.movio.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import android.provider.Settings
import id.movio.app.ui.theme.MovioMotion

/** Kembalikan true jika sistem meminta pengurangan animasi. */
@Composable
fun movioReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

/**
 * Pembantu gerak ringan: membuang SharedTransitionLayout & posterSharedElement
 * karena menyebabkan kunci duplikat & kedipan/mantul saat gulir di Beranda.
 * Hanya menyediakan umpan balik tekan mikro yang halus tanpa mengubah tata letak.
 */
fun posterSharedKey(providerId: String, url: String): String =
    "$providerId|$url"

fun Modifier.movioEntrance(): Modifier = this

fun Modifier.movioListItem(
    index: Int,
    stepDelayMs: Int = 24,
    capIndex: Int = 6,
): Modifier = this

fun Modifier.movioPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f,
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = tween(durationMillis = 120, easing = MovioMotion.EasingStandard),
        label = "movio-press",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
