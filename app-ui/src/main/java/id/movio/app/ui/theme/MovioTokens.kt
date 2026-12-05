package id.movio.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Token visual Movio (DS v1.4 netral sinematik): palet gelap panggung film
 * dengan kontras netral hangat/terang tanpa warna aksen mencolok yang
 * bersaing dengan poster dan backdrop. Satu-satunya warna semantik bernada
 * merah hanyalah [Destructive] untuk tombol konfirmasi berisiko.
 */
object MovioColors {
    val Bg = Color(0xFF0A0A0E)
    val Surface = Color(0xFF121218)
    val SurfaceRaised = Color(0xFF17171F)
    val SurfaceChip = Color(0xFF1D1D26)

    val Line = Color(0x14FFFFFF)
    val LineSubtle = Color(0x0FFFFFFF)
    val LineStrong = Color(0xFF26262F)
    val LineSheet = Color(0xFF2A2A35)

    // DS v1.4 netral: pil utama putih kertas, kapsul aktif putih hangat, tanpa koral.
    val Accent = Color(0xFFF4F4F6)
    val AccentPressed = Color(0xFFDCDCE2)
    val OnAccent = Color(0xFF0A0A0E)
    val ActivePill = Color(0xFFEDEDF2)
    val OnActivePill = Color(0xFF0A0A0E)

    val SwitchOffTrack = Color(0xFF26262F)
    val SwitchOffThumb = Color(0xFF9A9AA6)

    val TextPrimary = Color(0xFFF4F4F6)
    val TextValue = Color(0xFFDCDCE2)
    val TextSecondary = Color(0xFFA9A9B4)
    val TextMuted = Color(0xFF9A9AA6)
    val TextDisabled = Color(0xFF5C5C66)

    val Destructive = Color(0xFF9E3D34)
    val Success = Color(0xFFDCDCE2)
    val Warning = Color(0xFFA9A9B4)
    val Danger = Color(0xFFDCDCE2)
    val Info = Color(0xFF9A9AA6)

    val Scrim = Color(0xB3000000)
    val Top10Stroke = Color(0xFF43434F)

    // Penanda status verifikasi provider: netral DS v1.4 tanpa aksen warna bersaing.
    val Verified = Color(0xFFF4F4F6)
    val Declared = Color(0xFFA9A9B4)
    val Unknown = Color(0xFF9A9AA6)
    val Restricted = Color(0xFFDCDCE2)
    val PublicRepository = Color(0xFFA9A9B4)

    object Authorization {
        val Verified = MovioColors.Verified
        val Declared = MovioColors.Declared
        val Unknown = MovioColors.Unknown
        val Restricted = MovioColors.Restricted
        val PublicRepository = MovioColors.PublicRepository
    }
}

/**
 * Gradien overlay pada poster, hero, backdrop detail, dan jubin kategori.
 */
object MovioScrim {
    val Modal = Color(0xA3040407)
    val Hero = listOf(
        Color(0x570A0A0E),
        Color(0x000A0A0E),
        Color(0x000A0A0E),
        Color(0x8C0A0A0E),
        Color(0xFF0A0A0E),
    )
    val Detail = listOf(
        Color(0x660A0A0E),
        Color(0x000A0A0E),
        Color(0xA60A0A0E),
        Color(0xFF0A0A0E),
    )
    val Card = Color(0xB80A0A0E)
    val BadgeGlass = Color(0xB80A0A0E)
    val CategoryMosaic = listOf(Color(0x000A0A0E), Color(0xE00A0A0E))
    val PlayerTop = listOf(Color(0x8C000000), Color(0x00000000))
    val PlayerBottom = listOf(Color(0x00000000), Color(0xA6000000))
}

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

object MovioRadius {
    val Badge = 7.dp
    val EpisodeThumb = 10.dp
    val Poster = 12.dp
    val Button = 12.dp
    val Card = 14.dp
    val TileMosaic = 14.dp
    val Sheet = 20.dp
    val Chip = 999.dp
}

object MovioMotion {
    const val DialogMs = 160
    const val FeedbackMs = 200
    const val MicroMs = 200
    const val EntranceMs = 240
    const val SharedElementMs = 240
    const val MaxMs = 300
    const val ShimmerMs = 1200
    const val EntranceTranslateYdp = 8

    val EasingStandard = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
}

object MovioTouch {
    val MinTarget = 48.dp
}
