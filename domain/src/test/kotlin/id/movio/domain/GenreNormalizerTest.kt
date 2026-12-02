package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GenreNormalizerTest {

    @Test
    fun mapsEnglishAndTmdbGenresToIndonesian() {
        assertEquals("Aksi & Petualangan", GenreNormalizer.normalize("Action & Adventure"))
        assertEquals("Animasi", GenreNormalizer.normalize("Animation"))
        assertEquals("Sci-Fi & Fantasi", GenreNormalizer.normalize("Sci-Fi & Fantasy"))
        assertEquals("Romansa", GenreNormalizer.normalize("romance"))
        assertEquals("Horor", GenreNormalizer.normalize("Horror"))
        assertEquals("Kehidupan", GenreNormalizer.normalize("Slice of Life"))
        assertEquals("Bela Diri", GenreNormalizer.normalize("Martial Arts"))
    }

    @Test
    fun stripsTechnicalNoiseTokensAndYears() {
        assertNull(GenreNormalizer.normalize("Sub Indo"))
        assertNull(GenreNormalizer.normalize("Ongoing"))
        assertNull(GenreNormalizer.normalize("2025"))
        assertNull(GenreNormalizer.normalize("Batch"))
        assertNull(GenreNormalizer.normalize("   "))
    }

    @Test
    fun deduplicatesNormalizedListCaseInsensitively() {
        val result = GenreNormalizer.normalizeList(
            listOf("Action", "aksi", "Sub Indo", "Comedy", "Komedi", "2024", "Fantasy"),
            maxCount = 4,
        )
        assertEquals(listOf("Aksi", "Komedi", "Fantasi"), result)
    }

    @Test
    fun translatesTmdbGenreIds() {
        val genres = GenreNormalizer.fromTmdbGenreIds(listOf(10759, 16, 10765))
        assertEquals(listOf("Aksi & Petualangan", "Animasi", "Sci-Fi & Fantasi"), genres)
    }
}
