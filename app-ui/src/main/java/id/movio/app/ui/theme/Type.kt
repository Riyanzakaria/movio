package id.movio.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import id.movio.app.R

/**
 * Tangga tipografi Movio (§0.2):
 * Display pakai Inter Tight (W900 memetakan berkas inter_tight_800 karena
 * bobot 900 tidak dibundel terpisah agar tidak jatuh ke font sistem);
 * isi dan keterangan memakai Inter.
 */
val InterTightFamily = FontFamily(
    Font(R.font.inter_tight_600, FontWeight.SemiBold),
    Font(R.font.inter_tight_700, FontWeight.Bold),
    Font(R.font.inter_tight_800, FontWeight.ExtraBold),
    Font(R.font.inter_tight_800, FontWeight.Black),
)

val InterFamily = FontFamily(
    Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold),
    Font(R.font.inter_700, FontWeight.Bold),
)

object MovioType {
    val Wordmark = TextStyle(fontFamily = InterTightFamily, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp)
    val DisplayHero = TextStyle(fontFamily = InterTightFamily, fontWeight = FontWeight.Black, fontSize = 36.sp, lineHeight = 39.sp, letterSpacing = (-0.72).sp)
    val DisplayLarge = TextStyle(fontFamily = InterTightFamily, fontWeight = FontWeight.Black, fontSize = 32.sp, lineHeight = 35.sp, letterSpacing = (-0.64).sp)
    val Display = TextStyle(fontFamily = InterTightFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.4).sp)
    val TitleHeader = TextStyle(fontFamily = InterTightFamily, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp)
    val TitleSection = TextStyle(fontFamily = InterTightFamily, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.3).sp)
    val Title = TextStyle(fontFamily = InterTightFamily, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.3).sp)
    val Headline = TextStyle(fontFamily = InterTightFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.2).sp)

    val ActionLabel = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp)
    val CardTitle = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.2.sp)
    val Body = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp)
    val HeroMeta = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, lineHeight = 18.sp)
    val BodySmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp)
    val SectionSub = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp)
    val Label = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 18.sp)
    val CardState = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
    val Caption = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
    val BadgeLabel = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.3.sp)
    val NavLabel = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 13.sp)
    val CaptionMicro = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = 0.5.sp)
    val CoverTitle = TextStyle(fontFamily = InterTightFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, lineHeight = 17.sp)
    val Top10Numeral = TextStyle(fontFamily = InterTightFamily, fontWeight = FontWeight.Black, fontSize = 96.sp, lineHeight = 76.sp, letterSpacing = (-4.8).sp)
}

val MovioMaterialTypography = Typography(
    displayLarge = MovioType.DisplayHero,
    displaySmall = MovioType.Display,
    headlineLarge = MovioType.TitleHeader,
    headlineMedium = MovioType.Title,
    headlineSmall = MovioType.Headline,
    bodyLarge = MovioType.Body,
    bodyMedium = MovioType.BodySmall,
    labelLarge = MovioType.ActionLabel,
    labelSmall = MovioType.Caption,
)
