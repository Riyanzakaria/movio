package id.movio.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Nilai token sistem desain Movio sebagai konstanta Compose. Berkas token
 * proyek adalah sumber kebenarannya; file ini salinan runtime-nya dan
 * kesesuaiannya dijaga pemeriksaan paritas otomatis. Jangan mengubah nilai
 * di sini tanpa mengubah token sumbernya.
 */
object MovioColors {
    val Bg = Color(0xFF0A0A0E)
    val Surface = Color(0xFF121218)
    val SurfaceRaised = Color(0xFF17171F)
    /** Token "#FFFFFF14" adalah RRGGBBAA (putih 8%) -> ARGB 0x14FFFFFF. */
    val Line = Color(0x14FFFFFF)
    val Accent = Color(0xFFFF5C47)
    val AccentPressed = Color(0xFFE04A38)
    val OnAccent = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFFFAFAF8)
    val TextSecondary = Color(0xFFA7A7B3)
    val TextDisabled = Color(0xFF5C5C66)
    val Success = Color(0xFF34C759)
    val Warning = Color(0xFFFFB020)
    val Danger = Color(0xFFFF453A)
    val Info = Color(0xFF4DA3FF)
    /** Token "#000000B3" adalah RRGGBBAA (hitam 70%) -> ARGB 0xB3000000. */
    val Scrim = Color(0xB3000000)

    /** Token color.authorization — hanya untuk sudut Provider. */
    object Authorization {
        val Verified = Color(0xFF34C759)
        val Declared = Color(0xFF4DA3FF)
        val Unknown = Color(0xFFFFB020)
        val Restricted = Color(0xFFFF453A)
        val PublicRepository = Color(0xFFA7A7B3)
    }
}

/**
 * Token color.scrimFamily: keluarga gradien bernama per konteks. Teks di
 * atas gambar selalu berpijak pada salah satu gradien ini; layar tidak
 * meracik pemberhentian alfa sendiri. Nilai token RRGGBBAA -> ARGB.
 */
object MovioScrim {
    /** Hero Beranda: transparan -> bg 55% -> bg penuh. */
    val Hero = listOf(Color(0x00000000), Color(0x8C0A0A0E), Color(0xFF0A0A0E))

    /** Kepala Detail: hitam 45% -> transparan -> bg penuh. */
    val Detail = listOf(Color(0x73000000), Color(0x00000000), Color(0xFF0A0A0E))

    /** Chip di atas gambar: hitam 70% datar, sama dengan token scrim lama. */
    val Card = Color(0xB3000000)

    /** Zona atas pemutar: hitam 55% -> transparan. */
    val PlayerTop = listOf(Color(0x8C000000), Color(0x00000000))

    /** Zona bawah pemutar: transparan -> hitam 65%. */
    val PlayerBottom = listOf(Color(0x00000000), Color(0xA6000000))
}

/** Token spacing (dp). */
object MovioSpacing {
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 20.dp
    val Xxl = 24.dp
    val Huge = 32.dp
    val ScreenPadding = 16.dp
    val RailGap = 12.dp
}

/** Token radius (dp). Chip kapsul = setengah tinggi (999 di token). */
object MovioRadius {
    val Button = 12.dp
    val Card = 14.dp
    val Poster = 10.dp
    val Sheet = 20.dp
    val Chip = 999.dp
}

/** Token motion (ms) — animasi hanya transform/opacity, hormati reduced motion. */
object MovioMotion {
    const val DialogMs = 160
    const val FeedbackMs = 200
    const val MicroMs = 200
    const val EntranceMs = 240
    const val SharedElementMs = 240
    const val MaxMs = 300
    const val ShimmerMs = 1200
    const val EntranceTranslateYdp = 8

    /** Token motion.easingStandard: kurva Material standard untuk transisi & gerak mikro. */
    val EasingStandard = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
}

/** Token touch: target sentuh minimum. */
object MovioTouch {
    val MinTarget = 48.dp
}
