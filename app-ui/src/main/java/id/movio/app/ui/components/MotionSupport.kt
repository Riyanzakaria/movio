@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package id.movio.app.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import id.movio.app.ui.theme.MovioMotion
import kotlinx.coroutines.delay

/** Ruang transisi elemen bersama + ruang visibilitas tujuan navigasi aktif. */
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Gerak dikurangi sistem (skala animator 0) — entrance & shimmer dimatikan. */
@Composable
fun movioReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}

/**
 * Entrance daftar sesuai token gerak: fade + naik 8dp, pegas sheet token
 * (redaman 0,9, kekakuan 380), berjenjang ringan per indeks. Hanya
 * transform/opacity; reduced-motion sistem mematikan efek ini.
 */
@Composable
fun Modifier.movioEntrance(index: Int = 0): Modifier {
    if (movioReducedMotion()) return this
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index.coerceIn(0, 10) * 45L)
        shown = true
    }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 380f),
        label = "entrance",
    )
    val shiftPx = with(LocalDensity.current) { MovioMotion.EntranceTranslateYdp.dp.toPx() }
    return graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * shiftPx
    }
}

/** Umpan balik tekan kartu: skala 0,97 selama ditekan (token DS). */
@Composable
fun Modifier.movioPressScale(interactionSource: MutableInteractionSource): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(MovioMotion.FeedbackMs),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Elemen bersama poster antar layar (Beranda/Cari -> Detail) bila kedua
 * ruang transisinya tersedia; tanpa ruang, modifier dikembalikan apa adanya.
 */
@Composable
fun Modifier.posterSharedElement(key: String?): Modifier {
    if (key == null) return this
    val shared = LocalSharedTransitionScope.current ?: return this
    val animated = LocalAnimatedVisibilityScope.current ?: return this
    return with(shared) {
        this@posterSharedElement.sharedElement(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = animated,
        )
    }
}

/** Kunci elemen bersama sebuah judul: unik per provider + URL detailnya. */
fun posterSharedKey(providerId: String, url: String): String = "poster:$providerId|$url"
