package id.movio.app.data

import id.movio.domain.TasteScopes
import id.movio.domain.TasteValues
import id.movio.domain.TitleKind
import id.movio.domain.WatchStatus
import id.movio.domain.WatchlistEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryRepositoryTest {

    private var clockMs = 1_000_000L
    private val store = InMemoryLibraryStore()
    private val repo = LibraryRepository(store, nowMs = { clockMs })

    private fun record(
        titleKey: String = "judul|ANIME|2024",
        titleName: String = "Judul",
        kind: TitleKind = TitleKind.ANIME,
        episodeIndex: Int = 0,
        episodeNumber: Int? = 1,
        episodeCount: Int? = 12,
        positionMs: Long = 300_000L,
        durationMs: Long = 1_400_000L,
        forceFinished: Boolean = false,
        providerId: String = "sumber-a",
    ) = LibraryRepository.PlayRecord(
        titleKey = titleKey,
        titleName = titleName,
        kind = kind,
        year = 2024,
        posterUrl = null,
        episodeIndex = episodeIndex,
        episodeNumber = episodeNumber,
        episodeCount = episodeCount,
        providerId = providerId,
        providerName = "Sumber A",
        titleUrl = "https://contoh.invalid/judul",
        episodeData = "data-$episodeIndex",
        positionMs = positionMs,
        durationMs = durationMs,
        forceFinished = forceFinished,
    )

    @Test
    fun positionRoundTripsToResume() {
        repo.recordPosition(record(positionMs = 300_000L))
        assertEquals(300_000L, repo.resumePositionMs("judul|ANIME|2024", 1, 0))
    }

    @Test
    fun filmResumeFromNegativeIndex() {
        // Pemutar menyebut film dengan indeks -1 (tidak ada daftar
        // episode); pencatatan menyimpannya di indeks 0. Pembacaan
        // harus menemukan baris yang sama.
        repo.recordPosition(
            record(episodeIndex = 0, episodeNumber = null, episodeCount = null, positionMs = 300_000L),
        )
        assertEquals(300_000L, repo.resumePositionMs("judul|ANIME|2024", null, -1))
        assertTrue(repo.historyRowFor("judul|ANIME|2024", null, -1) != null)
    }

    @Test
    fun filmFinishedDoesNotResumeFromNegativeIndex() {
        repo.recordPosition(
            record(
                episodeIndex = 0, episodeNumber = null, episodeCount = null,
                positionMs = 1_350_000L, durationMs = 1_400_000L,
            ),
        )
        assertEquals(0L, repo.resumePositionMs("judul|ANIME|2024", null, -1))
    }

    @Test
    fun belowThresholdPositionDoesNotResume() {
        repo.recordPosition(record(positionMs = 5_000L))
        assertEquals(0L, repo.resumePositionMs("judul|ANIME|2024", 1, 0))
        assertTrue(repo.continueWatching(10).isEmpty())
    }

    @Test
    fun finishedByThresholdLeavesContinueWatching() {
        repo.recordPosition(record(positionMs = 1_350_000L, durationMs = 1_400_000L)) // sisa 50 dtk
        assertEquals(0L, repo.resumePositionMs("judul|ANIME|2024", 1, 0))
        assertTrue(repo.continueWatching(10).isEmpty())
        assertEquals(1, repo.historyTitles().size)
        assertTrue(repo.historyTitles().single().finished)
    }

    @Test
    fun endedEventForcesFinishedEvenMidEpisode() {
        repo.recordPosition(record(positionMs = 100_000L, forceFinished = true))
        assertTrue(repo.historyTitles().single().finished)
        assertEquals(0L, repo.resumePositionMs("judul|ANIME|2024", 1, 0))
    }

    @Test
    fun unknownDurationNeverFinishedByPosition() {
        repo.recordPosition(record(positionMs = 900_000L, durationMs = 0L))
        assertFalse(repo.historyTitles().single().finished)
        assertEquals(900_000L, repo.resumePositionMs("judul|ANIME|2024", 1, 0))
    }

    @Test
    fun resumeGuardRejectsOtherEpisodeNumber() {
        repo.recordPosition(record(episodeIndex = 2, episodeNumber = 3, positionMs = 400_000L))
        // Episode 4 kebetulan berada di indeks yang sama pada sumber lain:
        // posisi episode 3 tidak boleh dipakai.
        assertEquals(0L, repo.resumePositionMs("judul|ANIME|2024", 4, 2))
        assertNull(repo.historyRowFor("judul|ANIME|2024", 4, 2))
        assertEquals(400_000L, repo.resumePositionMs("judul|ANIME|2024", 3, 5))
    }

    @Test
    fun sameEpisodeNewIndexMovesRowInsteadOfDuplicating() {
        repo.recordPosition(record(episodeIndex = 1, episodeNumber = 2, positionMs = 100_000L))
        repo.recordPosition(record(episodeIndex = 2, episodeNumber = 2, positionMs = 200_000L))
        val rows = repo.historyForTitle("judul|ANIME|2024")
        assertEquals(1, rows.size)
        assertEquals(2, rows.single().episodeIndex)
        assertEquals(200_000L, rows.single().positionMs)
    }

    @Test
    fun continueWatchingOrdersByLatestActivityAndSkipsFinished() {
        repo.recordPosition(record(titleKey = "a|MOVIE|null", titleName = "Film A", kind = TitleKind.MOVIE, episodeNumber = null, episodeCount = null))
        repo.recordPosition(record(titleKey = "b|SERIES|2020", titleName = "Seri B", kind = TitleKind.SERIES))
        repo.recordPosition(record(titleKey = "a|MOVIE|null", titleName = "Film A", kind = TitleKind.MOVIE, episodeNumber = null, episodeCount = null, positionMs = 500_000L))
        val rail = repo.continueWatching(10)
        assertEquals(listOf("a|MOVIE|null", "b|SERIES|2020"), rail.map { it.titleKey })
        // Selesaikan film A: hilang dari Lanjutkan, tetap ada di Riwayat.
        repo.recordPosition(record(titleKey = "a|MOVIE|null", titleName = "Film A", kind = TitleKind.MOVIE, episodeNumber = null, episodeCount = null, forceFinished = true))
        assertEquals(listOf("b|SERIES|2020"), repo.continueWatching(10).map { it.titleKey })
        assertEquals(2, repo.historyTitles().size)
    }

    @Test
    fun retentionPurgesBeyond300OldestFirst() {
        for (i in 1..301) {
            repo.recordPosition(
                record(titleKey = "judul-$i|MOVIE|null", titleName = "Film $i", kind = TitleKind.MOVIE, episodeNumber = null, episodeCount = null),
            )
        }
        val titles = repo.historyTitles().map { it.titleKey }
        assertEquals(300, titles.size)
        assertFalse(titles.contains("judul-1|MOVIE|null"))
        assertTrue(titles.contains("judul-301|MOVIE|null"))
    }

    @Test
    fun retentionNeverPurgesWatchlistedTitle() {
        repo.addToWatchlist(
            WatchlistEntry("judul-1|MOVIE|null", "Film 1", TitleKind.MOVIE, null, null, "sumber-a", "u", 0L),
        )
        for (i in 1..302) {
            repo.recordPosition(
                record(titleKey = "judul-$i|MOVIE|null", titleName = "Film $i", kind = TitleKind.MOVIE, episodeNumber = null, episodeCount = null),
            )
        }
        val titles = repo.historyTitles().map { it.titleKey }
        assertTrue(titles.contains("judul-1|MOVIE|null"))
        assertEquals(300, titles.size)
    }

    @Test
    fun episodeCapKeepsNewest512() {
        for (i in 0 until 513) {
            repo.recordPosition(record(episodeIndex = i, episodeNumber = i + 1, episodeCount = 600))
        }
        val rows = repo.historyForTitle("judul|ANIME|2024")
        assertEquals(512, rows.size)
        assertEquals(2, rows.minOf { it.episodeNumber ?: -1 })
        assertEquals(513, rows.maxOf { it.episodeNumber ?: -1 })
    }

    @Test
    fun softDeleteHidesAndUndoRestores() {
        repo.recordPosition(record())
        repo.deleteHistoryTitle("judul|ANIME|2024")
        assertTrue(repo.historyTitles().isEmpty())
        assertEquals(0L, repo.resumePositionMs("judul|ANIME|2024", 1, 0))
        repo.undoDeleteHistoryTitle("judul|ANIME|2024")
        assertEquals(1, repo.historyTitles().size)
        assertEquals(300_000L, repo.resumePositionMs("judul|ANIME|2024", 1, 0))
    }

    @Test
    fun expiredDeletesArePurgedPermanently() {
        repo.recordPosition(record())
        repo.deleteHistoryTitle("judul|ANIME|2024")
        clockMs += LibraryRepository.UNDO_RETENTION_MS + 1
        repo.purgeExpiredDeletes()
        repo.undoDeleteHistoryTitle("judul|ANIME|2024")
        assertTrue(repo.historyTitles().isEmpty())
    }

    @Test
    fun watchlistAddIsIdempotentAndKeepsOrder() {
        val first = WatchlistEntry("a|MOVIE|null", "Film A", TitleKind.MOVIE, null, null, "sumber-a", "u-a", 0L)
        val second = WatchlistEntry("b|MOVIE|null", "Film B", TitleKind.MOVIE, null, null, "sumber-a", "u-b", 0L)
        repo.addToWatchlist(first)
        repo.addToWatchlist(second)
        repo.addToWatchlist(first.copy(titleName = "Film A (Baru)"))
        val list = repo.watchlist()
        assertEquals(listOf("b|MOVIE|null", "a|MOVIE|null"), list.map { it.titleKey })
        assertEquals("Film A (Baru)", list.last().titleName)
        repo.removeFromWatchlist("a|MOVIE|null")
        assertFalse(repo.isWatchlisted("a|MOVIE|null"))
    }

    @Test
    fun watchStatusFollowsHistory() {
        val key = "judul|ANIME|2024"
        assertEquals(WatchStatus.NotWatched, repo.watchStatus(key))
        repo.recordPosition(record(episodeIndex = 2, episodeNumber = 3))
        assertEquals(WatchStatus.Watching("Episode 3 dari 12"), repo.watchStatus(key))
        repo.recordPosition(record(episodeIndex = 11, episodeNumber = 12, forceFinished = true))
        assertEquals(WatchStatus.Finished, repo.watchStatus(key))
    }

    @Test
    fun tasteChoiceMergesPerAxisAndWritesSeries() {
        val titleKey = "judul|ANIME|2024"
        val seriesKey = "judul|ANIME"
        repo.recordTasteChoice(titleKey, seriesKey, isSeries = true, subtitleLang = "Indonesian")
        repo.recordTasteChoice(titleKey, seriesKey, isSeries = true, quality = 720)
        val resolved = repo.resolveTaste(titleKey, seriesKey, TitleKind.ANIME)
        assertEquals("Indonesian", resolved.subtitleLang)
        assertEquals(720, resolved.quality)
        // Pilihan OFF eksplisit adalah nilai, bukan ketiadaan nilai.
        repo.recordTasteChoice(titleKey, seriesKey, isSeries = true, subtitleLang = TasteValues.SUBTITLE_OFF)
        assertEquals(TasteValues.SUBTITLE_OFF, repo.resolveTaste(titleKey, seriesKey, TitleKind.ANIME).subtitleLang)
        // Judul lain dalam serial yang sama mewarisi dari tingkat serial.
        val other = repo.resolveTaste("judul|ANIME|2025", seriesKey, TitleKind.ANIME)
        assertEquals(TasteValues.SUBTITLE_OFF, other.subtitleLang)
        assertEquals(720, other.quality)
        // Film (bukan serial) tidak menulis tingkat serial.
        repo.recordTasteChoice("film|MOVIE|null", "film|MOVIE", isSeries = false, quality = 360)
        assertNull(store.tastePref(TasteScopes.SERIES, "film|MOVIE"))
    }

    @Test
    fun refreshSnapshotsUpdatesStoredRows() {
        repo.recordPosition(record())
        repo.addToWatchlist(WatchlistEntry("judul|ANIME|2024", "Judul", TitleKind.ANIME, 2024, null, "sumber-a", "u", 0L))
        repo.refreshSnapshots("judul|ANIME|2024", "Judul Baru", "https://contoh.invalid/poster.jpg")
        assertEquals("Judul Baru", repo.historyTitles().single().titleName)
        assertEquals("https://contoh.invalid/poster.jpg", repo.watchlist().single().posterUrl)
    }
}
