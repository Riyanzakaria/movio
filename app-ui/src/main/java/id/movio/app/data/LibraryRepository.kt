package id.movio.app.data

import id.movio.domain.EpisodeMatcher
import id.movio.domain.HistoryRow
import id.movio.domain.HomeTitleNormalizer
import id.movio.domain.RetentionPolicy
import id.movio.domain.ResumePolicy
import id.movio.domain.TasteResolver
import id.movio.domain.TasteScopes
import id.movio.domain.TitleKind
import id.movio.domain.WatchStatus
import id.movio.domain.WatchStatusResolver
import id.movio.domain.WatchlistEntry
import id.movio.domain.ResolvedTaste

/**
 * Kebijakan perpustakaan lokal di atas [LibraryStore]: pencatatan
 * posisi dengan retensi, resume yang jujur, hapus lunak dengan
 * Urungkan, dan ingatan selera. Semua fungsi sinkron dan memblokir;
 * pemanggil wajib menjalankannya di luar utas utama.
 */
class LibraryRepository(
    private val store: LibraryStore,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val onChanged: () -> Unit = {},
) {

    /** Data satu penulisan posisi dari pemutar. */
    data class PlayRecord(
        val titleKey: String,
        val titleName: String,
        val kind: TitleKind,
        val year: Int?,
        val posterUrl: String?,
        val episodeIndex: Int,
        val episodeNumber: Int?,
        val episodeCount: Int?,
        val providerId: String,
        val providerName: String,
        val titleUrl: String?,
        val episodeData: String?,
        val positionMs: Long,
        val durationMs: Long,
        /** Selesai paksa (kejadian ENDED), lepas dari hitungan ambang. */
        val forceFinished: Boolean = false,
    )

    // ---------- pencatatan ----------

    /**
     * Tulis posisi terakhir satu episode dalam satu transaksi, lalu
     * jalankan retensi. Baris lama untuk episode bernomor sama pada
     * indeks berbeda (sumber berganti urutan) dipindah, bukan
     * digandakan.
     */
    fun recordPosition(record: PlayRecord) {
        store.inTransaction {
            val seq = store.nextSeq()
            val finished = record.forceFinished ||
                ResumePolicy.isFinished(record.positionMs, record.durationMs)
            val sameEpisode = record.episodeNumber?.let { store.historyRowByNumber(record.titleKey, it) }
                ?: store.historyRow(record.titleKey, record.episodeIndex)
            if (sameEpisode != null && sameEpisode.episodeIndex != record.episodeIndex) {
                store.deleteHistoryRow(record.titleKey, sameEpisode.episodeIndex)
            }
            store.upsertHistory(
                HistoryRow(
                    titleKey = record.titleKey,
                    episodeIndex = record.episodeIndex,
                    episodeNumber = record.episodeNumber,
                    // Nama yang tersimpan di riwayat selalu hasil normalisasi
                    // domain, jadi rel Lanjutkan dan tab Riwayat tidak pernah
                    // mewarisi embel-embel mentah provider dari jalur putar mana pun.
                    titleName = HomeTitleNormalizer.parse(record.titleName).cleanTitle,
                    kind = record.kind,
                    year = record.year,
                    posterUrl = record.posterUrl,
                    episodeCount = record.episodeCount,
                    providerId = record.providerId,
                    providerName = record.providerName,
                    titleUrl = record.titleUrl,
                    episodeData = record.episodeData,
                    positionMs = record.positionMs.coerceAtLeast(0L),
                    durationMs = record.durationMs.coerceAtLeast(0L),
                    finished = finished,
                    seq = seq,
                    deletedAtMs = null,
                ),
            )
            purgeRetentionLocked(record.titleKey)
        }
        onChanged()
    }

    private fun purgeRetentionLocked(writtenTitleKey: String) {
        val watchlistKeys = store.watchlistAll().map { it.titleKey }.toSet()
        val purgeTitles = RetentionPolicy.titlesToPurge(store.latestSeqPerTitle(), watchlistKeys)
        purgeTitles.forEach { store.deleteTitleHistory(it) }
        if (writtenTitleKey !in purgeTitles) {
            val rows = store.historyForTitle(writtenTitleKey)
            RetentionPolicy.episodeRowsBeyondCap(rows).forEach {
                store.deleteHistoryRow(it.titleKey, it.episodeIndex)
            }
        }
    }

    // ---------- resume & pembacaan ----------

    /**
     * Posisi resume untuk episode yang akan diputar, atau 0. Penjaga
     * nomor: posisi milik episode bernomor lain tidak pernah dipakai.
     */
    fun resumePositionMs(titleKey: String, episodeNumber: Int?, episodeIndex: Int): Long {
        val row = episodeNumber?.let { store.historyRowByNumber(titleKey, it) }
            ?: store.historyRow(titleKey, storedIndex(episodeIndex))
            ?: return 0L
        if (!EpisodeMatcher.positionApplies(row.episodeNumber, episodeNumber)) return 0L
        return if (ResumePolicy.isResumable(row.positionMs, row.finished)) row.positionMs else 0L
    }

    /** Baris persis untuk (nomor, indeks) episode ini, untuk label di Detail. */
    fun historyRowFor(titleKey: String, episodeNumber: Int?, episodeIndex: Int): HistoryRow? {
        val row = episodeNumber?.let { store.historyRowByNumber(titleKey, it) }
            ?: store.historyRow(titleKey, storedIndex(episodeIndex))
        return row?.takeIf { EpisodeMatcher.positionApplies(it.episodeNumber, episodeNumber) }
    }

    /**
     * Indeks tersimpan untuk indeks permintaan: pemutar menyebut film
     * dengan indeks -1 (tidak ada daftar episode), sementara pencatatan
     * menyimpannya di indeks 0. Pembacaan menormalkan dengan cara yang
     * sama, supaya film yang tercatat bisa dilanjutkan lagi.
     */
    private fun storedIndex(episodeIndex: Int): Int = if (episodeIndex < 0) 0 else episodeIndex

    /** Judul yang sedang ditonton untuk rel Lanjutkan: baris belum-selesai terbaru per judul. */
    fun continueWatching(limit: Int): List<HistoryRow> =
        store.latestRowPerTitle()
            .filter { ResumePolicy.isResumable(it.positionMs, it.finished) }
            .sortedByDescending { it.seq }
            .take(limit)

    /**
     * Baris terbaru per judul untuk tab Riwayat. continueWatching
     * memakai baris terbaru apa adanya: judul yang episode terbarunya
     * selesai tidak tampil walau episode lamanya tertinggal setengah —
     * aktivitas terakhir judul itulah keadaannya.
     */
    fun historyTitles(): List<HistoryRow> =
        store.latestRowPerTitle().sortedByDescending { it.seq }

    fun historyForTitle(titleKey: String): List<HistoryRow> = store.historyForTitle(titleKey)

    // ---------- watchlist ----------

    fun isWatchlisted(titleKey: String): Boolean = store.watchlistEntry(titleKey) != null

    fun addToWatchlist(entry: WatchlistEntry) {
        store.inTransaction {
            val existing = store.watchlistEntry(entry.titleKey)
            if (existing == null) {
                store.upsertWatchlist(entry.copy(addedSeq = store.nextSeq()))
            } else {
                // Sudah tersimpan: segarkan snapshot tanpa mengubah urutan simpan.
                store.upsertWatchlist(
                    existing.copy(
                        titleName = entry.titleName,
                        kind = entry.kind,
                        year = entry.year,
                        posterUrl = entry.posterUrl ?: existing.posterUrl,
                        providerId = entry.providerId ?: existing.providerId,
                        titleUrl = entry.titleUrl ?: existing.titleUrl,
                    ),
                )
            }
        }
        onChanged()
    }

    fun removeFromWatchlist(titleKey: String) {
        store.inTransaction { store.deleteWatchlist(titleKey) }
        onChanged()
    }

    /** Kembalikan entri watchlist apa adanya (jalur Urungkan: urutan simpan ikut pulih). */
    fun restoreWatchlistEntry(entry: WatchlistEntry) {
        store.inTransaction { store.upsertWatchlist(entry) }
        onChanged()
    }

    fun watchlist(): List<WatchlistEntry> =
        store.watchlistAll().sortedByDescending { it.addedSeq }

    fun watchStatus(titleKey: String): WatchStatus =
        WatchStatusResolver.resolve(store.historyForTitle(titleKey))

    // ---------- hapus & urungkan ----------

    fun deleteHistoryTitle(titleKey: String) {
        store.inTransaction { store.softDeleteTitle(titleKey, nowMs()) }
        onChanged()
    }

    fun undoDeleteHistoryTitle(titleKey: String) {
        store.inTransaction { store.undeleteTitle(titleKey) }
        onChanged()
    }

    /** Hapus permanen baris yang sudah melewati masa urungkan; dipanggil pada mulai dingin. */
    fun purgeExpiredDeletes() {
        store.inTransaction { store.purgeDeletedBefore(nowMs() - UNDO_RETENTION_MS) }
    }

    // ---------- snapshot ----------

    /** Segarkan nama + poster tersimpan saat sumber hidup memberi yang lebih segar. */
    fun refreshSnapshots(titleKey: String, titleName: String, posterUrl: String?) {
        store.inTransaction { store.refreshSnapshots(titleKey, titleName, posterUrl) }
        onChanged()
    }

    // ---------- selera ----------

    fun resolveTaste(titleKey: String, seriesKey: String, kind: TitleKind): ResolvedTaste =
        TasteResolver.resolve(store.tasteAll(), titleKey, seriesKey, kind)

    /**
     * Catat pilihan eksplisit pengguna ke tingkat judul, dan ke tingkat
     * serial bila judulnya serial. Sumbu yang tidak disentuh pilihan ini
     * (null) mempertahankan nilai lama di tingkat itu. Pilihan yang
     * datang dari fallback otomatis TIDAK pernah melewati fungsi ini.
     */
    fun recordTasteChoice(
        titleKey: String,
        seriesKey: String,
        isSeries: Boolean,
        subtitleLang: String? = null,
        quality: Int? = null,
        providerId: String? = null,
    ) {
        if (subtitleLang == null && quality == null && providerId == null) return
        store.inTransaction {
            val seq = store.nextSeq()
            fun merge(scope: String, scopeKey: String) {
                val current = store.tastePref(scope, scopeKey)
                store.upsertTastePref(
                    id.movio.domain.TastePref(
                        scope = scope,
                        scopeKey = scopeKey,
                        subtitleLang = subtitleLang ?: current?.subtitleLang,
                        quality = quality ?: current?.quality,
                        providerId = providerId ?: current?.providerId,
                        updatedSeq = seq,
                    ),
                )
            }
            merge(TasteScopes.TITLE, titleKey)
            if (isSeries) merge(TasteScopes.SERIES, seriesKey)
        }
        onChanged()
    }

    companion object {
        /** Masa simpan baris terhapus lunak sebelum dibersihkan permanen. */
        const val UNDO_RETENTION_MS = 7L * 24 * 60 * 60 * 1000
    }
}
