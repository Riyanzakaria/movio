package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {

    // ---------- TitleGrouper.keyFor ----------

    @Test
    fun keyForConsistentWithGroup() {
        val items = listOf(
            SourceTitle("p1", "Satu", "id", "Boruto Subtitle Indonesia", "u1", "anime", null, 2017, null),
            SourceTitle("p2", "Dua", "id", "Boruto Sub Indo", "u2", "anime", null, 2017, null),
        )
        val groups = TitleGrouper.group(items)
        assertEquals(1, groups.size)
        assertEquals(
            TitleGrouper.keyFor("Boruto Subtitle Indonesia", TitleKind.ANIME, 2017),
            groups.single().key,
        )
    }

    @Test
    fun seriesKeyHasNoYearSegmentButTitleKeyDoes() {
        assertEquals("seri a|SERIES", TitleGrouper.seriesKeyFor("Seri A", TitleKind.SERIES))
        assertEquals("seri a|SERIES|2019", TitleGrouper.keyFor("Seri A", TitleKind.SERIES, 2019))
        assertTrue(
            TitleGrouper.keyFor("Seri A", TitleKind.SERIES, 2019) !=
                TitleGrouper.keyFor("Seri A", TitleKind.SERIES, 2020),
        )
    }

    // ---------- ResumePolicy ----------

    @Test
    fun belowTenSecondsIsNotResumable() {
        assertFalse(ResumePolicy.isResumable(9_999L, finished = false))
        assertTrue(ResumePolicy.isResumable(10_000L, finished = false))
        assertFalse(ResumePolicy.isResumable(60_000L, finished = true))
    }

    @Test
    fun finishedByRemainingSixtySeconds() {
        assertTrue(ResumePolicy.isFinished(541_000L, 600_000L)) // sisa 59 dtk
        assertFalse(ResumePolicy.isFinished(539_000L, 600_000L)) // sisa 61 dtk, 89.8%
    }

    @Test
    fun finishedByNinetyFivePercent() {
        // Durasi panjang: 95% tercapai jauh sebelum sisa 60 detik.
        assertTrue(ResumePolicy.isFinished(3_420_000L, 3_600_000L)) // tepat 95%
        assertFalse(ResumePolicy.isFinished(3_400_000L, 3_600_000L)) // 94.4%, sisa 200 dtk
    }

    @Test
    fun unknownDurationNeverFinished() {
        assertFalse(ResumePolicy.isFinished(999_999_999L, 0L))
        assertFalse(ResumePolicy.isFinished(999_999_999L, -1L))
        assertFalse(ResumePolicy.isFinished(0L, 600_000L))
    }

    // ---------- LibraryFormat ----------

    @Test
    fun clockFormats() {
        assertEquals("00:00", LibraryFormat.clock(0L))
        assertEquals("05:10", LibraryFormat.clock(310_000L))
        assertEquals("59:59", LibraryFormat.clock(3_599_000L))
        assertEquals("1:00:00", LibraryFormat.clock(3_600_000L))
        assertEquals("1:05:09", LibraryFormat.clock(3_909_000L))
    }

    @Test
    fun remainingLabelRoundsUpAndNeverZero() {
        assertEquals("Tersisa 1 mnt", LibraryFormat.remainingLabel(570_000L, 600_000L))
        assertEquals("Tersisa 2 mnt", LibraryFormat.remainingLabel(480_000L, 600_000L))
        assertEquals("Tersisa 1 mnt", LibraryFormat.remainingLabel(599_000L, 600_000L))
        assertNull(LibraryFormat.remainingLabel(100_000L, 0L))
        assertNull(LibraryFormat.remainingLabel(600_000L, 600_000L))
    }

    // ---------- EpisodeMatcher ----------

    @Test
    fun matchByNumberAcrossShiftedNumbering() {
        // Sumber tujuan menyisipkan episode spesial di depan: nomor 2 ada di indeks 2.
        val target = listOf(null, 1, 2, 4)
        assertEquals(2, EpisodeMatcher.matchIndex(savedNumber = 2, savedIndex = 1, target))
        assertEquals(3, EpisodeMatcher.matchIndex(savedNumber = 4, savedIndex = 3, target))
    }

    @Test
    fun knownNumberMissingIsNotFound_neverFallsBackToIndex() {
        val target = listOf(null, 1, 2, 4)
        assertEquals(-1, EpisodeMatcher.matchIndex(savedNumber = 3, savedIndex = 2, target))
    }

    @Test
    fun unknownNumberFallsBackToIndex() {
        val target = listOf(null, null, null)
        assertEquals(2, EpisodeMatcher.matchIndex(savedNumber = null, savedIndex = 2, target))
        assertEquals(-1, EpisodeMatcher.matchIndex(savedNumber = null, savedIndex = 7, target))
    }

    @Test
    fun positionGuardBlocksDifferentEpisode() {
        assertFalse(EpisodeMatcher.positionApplies(savedNumber = 3, targetNumber = 4))
        assertTrue(EpisodeMatcher.positionApplies(savedNumber = 3, targetNumber = 3))
        assertTrue(EpisodeMatcher.positionApplies(savedNumber = null, targetNumber = 4))
        assertTrue(EpisodeMatcher.positionApplies(savedNumber = 3, targetNumber = null))
    }

    // ---------- TasteResolver ----------

    private fun pref(scope: String, key: String, sub: String? = null, q: Int? = null, p: String? = null) =
        TastePref(scope, key, sub, q, p)

    @Test
    fun resolvePerAxisAcrossScopes() {
        val titleKey = "judul|ANIME|2024"
        val seriesKey = "judul|ANIME"
        val prefs = listOf(
            pref(TasteScopes.GLOBAL, "", sub = "English", q = 480, p = "global-provider"),
            pref(TasteScopes.GENRE, "ANIME", sub = "Indonesian"),
            pref(TasteScopes.SERIES, seriesKey, p = "series-provider"),
            pref(TasteScopes.TITLE, titleKey, sub = TasteValues.SUBTITLE_OFF),
        )
        val resolved = TasteResolver.resolve(prefs, titleKey, seriesKey, TitleKind.ANIME)
        // Subtitle dari judul (OFF eksplisit menang atas genre & global),
        // kualitas jatuh ke global, sumber berhenti di serial.
        assertEquals(TasteValues.SUBTITLE_OFF, resolved.subtitleLang)
        assertEquals(480, resolved.quality)
        assertEquals("series-provider", resolved.providerId)
    }

    @Test
    fun resolveEmptyWhenNoPrefs() {
        val resolved = TasteResolver.resolve(emptyList(), "k", "s", TitleKind.MOVIE)
        assertNull(resolved.subtitleLang)
        assertNull(resolved.quality)
        assertNull(resolved.providerId)
    }

    @Test
    fun subtitleMatchingByHumanLanguageName() {
        assertTrue(TasteResolver.subtitleMatches("Indonesian", "id"))
        assertTrue(TasteResolver.subtitleMatches("en", "English"))
        assertFalse(TasteResolver.subtitleMatches("Indonesian", "English"))
        assertFalse(TasteResolver.subtitleMatches("Indonesian", TasteValues.SUBTITLE_OFF))
    }

    // ---------- RetentionPolicy ----------

    @Test
    fun purgeOldestNonWatchlistOnly() {
        val latest = (1..305).associate { "judul-$it" to it.toLong() }
        val watchlist = setOf("judul-1", "judul-2")
        val purge = RetentionPolicy.titlesToPurge(latest, watchlist)
        assertEquals(listOf("judul-3", "judul-4", "judul-5", "judul-6", "judul-7"), purge)
    }

    @Test
    fun purgeNothingUnderCap() {
        val latest = (1..300).associate { "judul-$it" to it.toLong() }
        assertTrue(RetentionPolicy.titlesToPurge(latest, emptySet()).isEmpty())
    }

    @Test
    fun episodeCapDropsOldest() {
        val rows = (1..515).map { i ->
            HistoryRow(
                titleKey = "k", episodeIndex = i, episodeNumber = i, titleName = "Judul",
                kind = TitleKind.SERIES, year = null, posterUrl = null, episodeCount = 600,
                providerId = "p", providerName = "P", titleUrl = null, episodeData = "d$i",
                positionMs = 0L, durationMs = 0L, finished = false, seq = i.toLong(), deletedAtMs = null,
            )
        }
        val beyond = RetentionPolicy.episodeRowsBeyondCap(rows)
        assertEquals(3, beyond.size)
        assertEquals(listOf(1L, 2L, 3L), beyond.map { it.seq })
    }

    // ---------- WatchStatusResolver ----------

    private fun row(seq: Long, number: Int?, index: Int, count: Int?, finished: Boolean) = HistoryRow(
        titleKey = "k", episodeIndex = index, episodeNumber = number, titleName = "Judul",
        kind = TitleKind.SERIES, year = null, posterUrl = null, episodeCount = count,
        providerId = "p", providerName = "P", titleUrl = null, episodeData = "d",
        positionMs = 0L, durationMs = 0L, finished = finished, seq = seq, deletedAtMs = null,
    )

    @Test
    fun watchStatusStates() {
        assertEquals(WatchStatus.NotWatched, WatchStatusResolver.resolve(emptyList()))
        assertEquals(
            WatchStatus.Watching("Episode 3 dari 12"),
            WatchStatusResolver.resolve(listOf(row(1L, 3, 2, 12, finished = false))),
        )
        assertEquals(
            WatchStatus.Finished,
            WatchStatusResolver.resolve(listOf(row(1L, 12, 11, 12, finished = true))),
        )
        // Episode terakhir belum selesai: masih sedang ditonton.
        assertEquals(
            WatchStatus.Watching("Episode 12 dari 12"),
            WatchStatusResolver.resolve(listOf(row(1L, 12, 11, 12, finished = false))),
        )
        // Film (satu baris, tanpa hitungan episode) yang selesai = Selesai.
        assertEquals(
            WatchStatus.Finished,
            WatchStatusResolver.resolve(listOf(row(1L, null, 0, null, finished = true))),
        )
    }
}
