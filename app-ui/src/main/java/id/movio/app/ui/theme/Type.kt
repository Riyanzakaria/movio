package id.movio.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import id.movio.app.R

/** Inter Tight — display (token typography.fontDisplay). Bobot terpasang: 600/700/800. */
val InterTightFamily = FontFamily(
    Font(R.font.inter_tight_600, FontWeight.W600),
    Font(R.font.inter_tight_700, FontWeight.W700),
    Font(R.font.inter_tight_800, FontWeight.W800),
)

/** Inter — isi (token typography.fontBody). Bobot terpasang: 400/500/600/700. */
val InterFamily = FontFamily(
    Font(R.font.inter_400, FontWeight.W400),
    Font(R.font.inter_500, FontWeight.W500),
    Font(R.font.inter_600, FontWeight.W600),
    Font(R.font.inter_700, FontWeight.W700),
)

/**
 * Skala tipografi token persis (size/lineHeight/weight):
 * displayHero 40/46 w800, displayLarge 32/38 w800, display 28/34 w700,
 * title 22/28 w700, headline 18/24 w600, body 15/22 w400,
 * bodySmall 13/19 w400, label 12/16 w600, caption 11/15 w500,
 * captionMicro 10/14 w500.
 * Wordmark: Inter Tight 800 huruf kecil (token identity.wordmark).
 */
object MovioType {
    val Display = TextStyle(
        fontFamily = InterTightFamily, fontWeight = FontWeight.W700,
        fontSize = 28.sp, lineHeight = 34.sp,
    )
    val DisplayHero = TextStyle(
        fontFamily = InterTightFamily, fontWeight = FontWeight.W800,
        fontSize = 40.sp, lineHeight = 46.sp,
    )
    val DisplayLarge = TextStyle(
        fontFamily = InterTightFamily, fontWeight = FontWeight.W800,
        fontSize = 32.sp, lineHeight = 38.sp,
    )
    val Title = TextStyle(
        fontFamily = InterTightFamily, fontWeight = FontWeight.W700,
        fontSize = 22.sp, lineHeight = 28.sp,
    )
    val Headline = TextStyle(
        fontFamily = InterTightFamily, fontWeight = FontWeight.W600,
        fontSize = 18.sp, lineHeight = 24.sp,
    )
    val Body = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.W400,
        fontSize = 15.sp, lineHeight = 22.sp,
    )
    val BodySmall = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.W400,
        fontSize = 13.sp, lineHeight = 19.sp,
    )
    val Label = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.W600,
        fontSize = 12.sp, lineHeight = 16.sp,
    )
    val Caption = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.W500,
        fontSize = 11.sp, lineHeight = 15.sp,
    )
    val CaptionMicro = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.W500,
        fontSize = 10.sp, lineHeight = 14.sp,
    )
    val Wordmark = TextStyle(
        fontFamily = InterTightFamily, fontWeight = FontWeight.W800,
        fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.5).sp,
    )
}

/**
 * Pemetaan ke slot Material 3 (dipakai komponen Material di bawah token):
 * display->displaySmall, title->titleLarge, headline->titleMedium,
 * body->bodyLarge, bodySmall->bodyMedium, label->labelLarge, caption->labelSmall.
 */
val MovioMaterialTypography = Typography(
    displaySmall = MovioType.Display,
    titleLarge = MovioType.Title,
    titleMedium = MovioType.Headline,
    bodyLarge = MovioType.Body,
    bodyMedium = MovioType.BodySmall,
    labelLarge = MovioType.Label,
    labelSmall = MovioType.Caption,
)
