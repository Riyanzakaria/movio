package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeMarkerParserTest {

    @Test
    fun compactSeasonEpisodeMarkersAreRemovedAndReported() {
        val spaced = EpisodeMarkerParser.parse("House Of Guinness S1 E7")
        assertEquals("House Of Guinness", spaced.cleanedTitle)
        assertEquals(1, spaced.seasonNumber)
        assertEquals(7, spaced.episodeNumber)

        val compact = EpisodeMarkerParser.parse("house of guinness s02e0012")
        assertEquals("house of guinness", compact.cleanedTitle)
        assertEquals(2, compact.seasonNumber)
        assertEquals(12, compact.episodeNumber)
    }

    @Test
    fun bareReleaseTagsWithDashedNumbersAreStrongEpisodeMarkers() {
        for (tagged in listOf("Sailor Moon BD - 18", "Sailor Moon HD-18", "Sailor Moon Batch – 18")) {
            val parsed = HomeTitleNormalizer.parse(tagged)
            assertEquals("Sailor Moon", parsed.cleanTitle)
            assertEquals("Ep. 18", parsed.episodeBadge)
        }
    }

    @Test
    fun bareTrailingNumberRemainsWeakAndIsNotStrippedByNormalizer() {
        val parsed = EpisodeMarkerParser.parse("Apollo 13")
        assertEquals("Apollo 13", parsed.cleanedTitle)
        assertNull(parsed.weakTrailingNumber)

        val weak = EpisodeMarkerParser.parse("Series Name - 12")
        assertEquals("Series Name - 12", weak.cleanedTitle)
        assertEquals(12, weak.weakTrailingNumber)
        assertEquals("Series Name - 12", HomeTitleNormalizer.parse("Series Name - 12").cleanTitle)
    }

    @Test
    fun legitimateNumericTitlesRemainByteIdenticalAlone() {
        for (title in listOf("Apollo 13", "Studio 666")) {
            assertEquals(title, HomeTitleNormalizer.parse(title).cleanTitle)
        }
    }

    @Test
    fun existingWordFormsAndBracketReleaseTagsRemainRecognized() {
        val wordForm = HomeTitleNormalizer.parse("One Piece Episode 1122 Subtitle Indonesia", "id")
        assertEquals("One Piece", wordForm.cleanTitle)
        assertEquals("Ep. 1122", wordForm.episodeBadge)

        assertEquals("Kuroneko to Majo", HomeTitleNormalizer.parse("Kuroneko to Majo Episode 1-24 [BATCH]").cleanTitle)
        assertEquals("Sailor Moon", HomeTitleNormalizer.parse("Sailor Moon [BD]").cleanTitle)
    }

    @Test
    fun episodeAndPartMarkersUseEpisodeNumberAndRemovePartSuffix() {
        for (raw in listOf("Some Series EP18_part1", "Some Series EP18_part2", "Some Series Episode 18 Part 1")) {
            val parsed = HomeTitleNormalizer.parse(raw)
            assertEquals("Some Series", parsed.cleanTitle)
            assertEquals("Ep. 18", parsed.episodeBadge)
        }
    }

    @Test
    fun barePartNumberIsOnlyAWeakCandidate() {
        val parsed = EpisodeMarkerParser.parse("Some Series Part 1")
        assertEquals("Some Series Part 1", parsed.cleanedTitle)
        assertNull(parsed.episodeNumber)
        val weak = EpisodeMarkerParser.weakSeriesNameOf("Some Series Part 1")
        assertEquals("Some Series", weak?.seriesName)
        assertEquals(1, weak?.number)
        assertEquals(true, weak?.isPart)
        assertEquals("Some Series Part 1", HomeTitleNormalizer.parse("Some Series Part 1").cleanTitle)
    }
}
