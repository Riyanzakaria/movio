package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeroArtResolverTest {

    private val backdrop = "https://img.test/backdrop.jpg"
    private val poster = "https://img.test/poster.jpg"

    @Test
    fun sharpBackdropStaysBackdrop() {
        val initial = HeroArtResolver.initialChoice(backdrop, poster)
        assertEquals(HeroArtKind.BACKDROP, initial.kind)
        assertEquals(backdrop, initial.url)

        val measured = HeroArtResolver.onBackdropMeasured(initial, 1280, 720, poster)
        assertEquals(HeroArtKind.BACKDROP, measured.kind)
        assertEquals(backdrop, measured.url)
    }

    @Test
    fun backdropExactlyAtThresholdStaysBackdrop() {
        val initial = HeroArtResolver.initialChoice(backdrop, poster)
        val measured = HeroArtResolver.onBackdropMeasured(
            initial,
            HeroArtResolver.MIN_SHARP_BACKDROP_WIDTH_PX,
            360,
            poster,
        )
        assertEquals(HeroArtKind.BACKDROP, measured.kind)
    }

    @Test
    fun backdropBelowThresholdFallsBackToPosterCropFill() {
        val initial = HeroArtResolver.initialChoice(backdrop, poster)
        val measured = HeroArtResolver.onBackdropMeasured(initial, 500, 281, poster)
        assertEquals(HeroArtKind.POSTER, measured.kind)
        assertEquals(poster, measured.url)
    }

    @Test
    fun portraitBackdropFallsBackToPosterCropFill() {
        val initial = HeroArtResolver.initialChoice(backdrop, poster)
        val measured = HeroArtResolver.onBackdropMeasured(initial, 780, 1170, poster)
        assertEquals(HeroArtKind.POSTER, measured.kind)
        assertEquals(poster, measured.url)
    }

    @Test
    fun noBackdropUsesPortraitPosterCropFill() {
        val choice = HeroArtResolver.initialChoice(null, poster)
        assertEquals(HeroArtKind.POSTER, choice.kind)
        assertEquals(poster, choice.url)
    }

    @Test
    fun noArtAtAllUsesMachinePoster() {
        val choice = HeroArtResolver.initialChoice(null, null)
        assertEquals(HeroArtKind.MACHINE, choice.kind)
        assertNull(choice.url)
    }

    @Test
    fun blankUrlsAreTreatedAsMissing() {
        assertEquals(HeroArtKind.POSTER, HeroArtResolver.initialChoice("  ", poster).kind)
        assertEquals(HeroArtKind.MACHINE, HeroArtResolver.initialChoice("", " ").kind)
        assertEquals(HeroArtKind.MACHINE, HeroArtResolver.initialChoice(null, "").kind)
    }

    @Test
    fun failedBackdropFallsBackToPoster() {
        val initial = HeroArtResolver.initialChoice(backdrop, poster)
        val afterFailure = HeroArtResolver.onLoadFailed(initial, poster)
        assertEquals(HeroArtKind.POSTER, afterFailure.kind)
        assertEquals(poster, afterFailure.url)
    }

    @Test
    fun failedBackdropWithoutPosterFallsBackToMachine() {
        val initial = HeroArtResolver.initialChoice(backdrop, null)
        val afterFailure = HeroArtResolver.onLoadFailed(initial, null)
        assertEquals(HeroArtKind.MACHINE, afterFailure.kind)
        assertNull(afterFailure.url)
    }

    @Test
    fun failedPosterFallsBackToMachine() {
        val initial = HeroArtResolver.initialChoice(null, poster)
        val afterFailure = HeroArtResolver.onLoadFailed(initial, poster)
        assertEquals(HeroArtKind.MACHINE, afterFailure.kind)
        assertNull(afterFailure.url)
    }

    @Test
    fun machineIsTerminalAndNeverProducesUrl() {
        val machine = HeroArtResolver.initialChoice(null, null)
        val afterFailure = HeroArtResolver.onLoadFailed(machine, poster)
        assertEquals(HeroArtKind.MACHINE, afterFailure.kind)
        assertNull(afterFailure.url)
    }

    @Test
    fun unsharpBackdropWithoutPosterFallsBackToMachine() {
        val initial = HeroArtResolver.initialChoice(backdrop, null)
        val measured = HeroArtResolver.onBackdropMeasured(initial, 320, 180, null)
        assertEquals(HeroArtKind.MACHINE, measured.kind)
        assertNull(measured.url)
    }

    @Test
    fun measuringDoesNotChangePosterOrMachineChoices() {
        val posterChoice = HeroArtResolver.initialChoice(null, poster)
        assertEquals(posterChoice, HeroArtResolver.onBackdropMeasured(posterChoice, 100, 100, poster))

        val machineChoice = HeroArtResolver.initialChoice(null, null)
        assertEquals(machineChoice, HeroArtResolver.onBackdropMeasured(machineChoice, 100, 100, null))
    }

    @Test
    fun sharpLandscapeRuleRequiresWidthAndLandscape() {
        assertTrue(HeroArtResolver.isSharpLandscape(1920, 1080))
        assertTrue(HeroArtResolver.isSharpLandscape(640, 640))
        assertTrue(!HeroArtResolver.isSharpLandscape(639, 360))
        assertTrue(!HeroArtResolver.isSharpLandscape(1280, 1281))
    }
}
