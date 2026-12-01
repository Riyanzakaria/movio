package id.movio.app.data

import id.movio.domain.HistoryRow
import id.movio.domain.TastePref
import id.movio.domain.WatchlistEntry

/**
 * Kontrak penyimpanan perpustakaan lokal (watchlist, riwayat, selera).
 * Seluruh keputusan kebijakan hidup di [LibraryRepository]; kontrak ini
 * hanya menyimpan dan membaca baris apa adanya, selalu di dalam
 * transaksi yang diminta pemanggil. Baris riwayat yang terhapus lunak
 * (deletedAtMs != null) tidak terlihat oleh semua pembacaan biasa.
 */
interface LibraryStore {

    /** Jalankan [block] dalam satu transaksi: gagal di tengah = seluruhnya batal. */
    fun <T> inTransaction(block: () -> T): T

    /** Penghitung monoton untuk urutan; hanya sah dipanggil di dalam transaksi. */
    fun nextSeq(): Long

    fun upsertWatchlist(entry: WatchlistEntry)
    fun deleteWatchlist(titleKey: String)
    fun watchlistEntry(titleKey: String): WatchlistEntry?
    fun watchlistAll(): List<WatchlistEntry>

    fun upsertHistory(row: HistoryRow)
    fun deleteHistoryRow(titleKey: String, episodeIndex: Int)
    fun deleteTitleHistory(titleKey: String)
    fun historyRow(titleKey: String, episodeIndex: Int): HistoryRow?
    fun historyRowByNumber(titleKey: String, episodeNumber: Int): HistoryRow?
    fun historyForTitle(titleKey: String): List<HistoryRow>

    /** Baris dengan seq terbesar per judul (hidup saja), satu per judul. */
    fun latestRowPerTitle(): List<HistoryRow>

    /** Peta judul -> seq terbesar (hidup saja), untuk keputusan retensi. */
    fun latestSeqPerTitle(): Map<String, Long>

    fun softDeleteTitle(titleKey: String, deletedAtMs: Long)
    fun undeleteTitle(titleKey: String)
    fun purgeDeletedBefore(cutoffMs: Long)

    /** Segarkan snapshot tampilan (nama + poster) pada watchlist dan riwayat judul ini. */
    fun refreshSnapshots(titleKey: String, titleName: String, posterUrl: String?)

    fun tastePref(scope: String, scopeKey: String): TastePref?
    fun upsertTastePref(pref: TastePref)
    fun tasteAll(): List<TastePref>
}

/**
 * Implementasi memori untuk uji unit repositori: transaksinya adalah
 * salinan bayangan yang dipulihkan bila blok melempar — perilaku
 * batal-total yang sama dengan transaksi basis data sungguhan.
 */
class InMemoryLibraryStore : LibraryStore {

    private var watchlist = LinkedHashMap<String, WatchlistEntry>()
    private var history = LinkedHashMap<Pair<String, Int>, HistoryRow>()
    private var tastes = LinkedHashMap<Pair<String, String>, TastePref>()
    private var seq = 0L

    override fun <T> inTransaction(block: () -> T): T {
        val watchlistCopy = LinkedHashMap(watchlist)
        val historyCopy = LinkedHashMap(history)
        val tastesCopy = LinkedHashMap(tastes)
        val seqCopy = seq
        return try {
            block()
        } catch (e: Throwable) {
            watchlist = watchlistCopy
            history = historyCopy
            tastes = tastesCopy
            seq = seqCopy
            throw e
        }
    }

    override fun nextSeq(): Long {
        seq += 1
        return seq
    }

    override fun upsertWatchlist(entry: WatchlistEntry) {
        watchlist[entry.titleKey] = entry
    }

    override fun deleteWatchlist(titleKey: String) {
        watchlist.remove(titleKey)
    }

    override fun watchlistEntry(titleKey: String): WatchlistEntry? = watchlist[titleKey]

    override fun watchlistAll(): List<WatchlistEntry> = watchlist.values.toList()

    override fun upsertHistory(row: HistoryRow) {
        history[row.titleKey to row.episodeIndex] = row
    }

    override fun deleteHistoryRow(titleKey: String, episodeIndex: Int) {
        history.remove(titleKey to episodeIndex)
    }

    override fun deleteTitleHistory(titleKey: String) {
        history.keys.removeAll { it.first == titleKey }
    }

    override fun historyRow(titleKey: String, episodeIndex: Int): HistoryRow? =
        history[titleKey to episodeIndex]?.takeIf { it.deletedAtMs == null }

    override fun historyRowByNumber(titleKey: String, episodeNumber: Int): HistoryRow? =
        history.values.firstOrNull {
            it.titleKey == titleKey && it.episodeNumber == episodeNumber && it.deletedAtMs == null
        }

    override fun historyForTitle(titleKey: String): List<HistoryRow> =
        history.values.filter { it.titleKey == titleKey && it.deletedAtMs == null }

    override fun latestRowPerTitle(): List<HistoryRow> =
        history.values.filter { it.deletedAtMs == null }
            .groupBy { it.titleKey }
            .values.mapNotNull { rows -> rows.maxByOrNull { it.seq } }

    override fun latestSeqPerTitle(): Map<String, Long> =
        history.values.filter { it.deletedAtMs == null }
            .groupBy { it.titleKey }
            .mapValues { (_, rows) -> rows.maxOf { it.seq } }

    override fun softDeleteTitle(titleKey: String, deletedAtMs: Long) {
        for ((key, row) in history.entries.toList()) {
            if (row.titleKey == titleKey && row.deletedAtMs == null) {
                history[key] = row.copy(deletedAtMs = deletedAtMs)
            }
        }
    }

    override fun undeleteTitle(titleKey: String) {
        for ((key, row) in history.entries.toList()) {
            if (row.titleKey == titleKey && row.deletedAtMs != null) {
                history[key] = row.copy(deletedAtMs = null)
            }
        }
    }

    override fun purgeDeletedBefore(cutoffMs: Long) {
        history.entries.removeAll { (_, row) ->
            row.deletedAtMs?.let { it < cutoffMs } == true
        }
    }

    override fun refreshSnapshots(titleKey: String, titleName: String, posterUrl: String?) {
        watchlist[titleKey]?.let { current ->
            watchlist[titleKey] = current.copy(
                titleName = titleName,
                posterUrl = posterUrl ?: current.posterUrl,
            )
        }
        for ((key, row) in history.entries.toList()) {
            if (row.titleKey == titleKey) {
                history[key] = row.copy(
                    titleName = titleName,
                    posterUrl = posterUrl ?: row.posterUrl,
                )
            }
        }
    }

    override fun tastePref(scope: String, scopeKey: String): TastePref? = tastes[scope to scopeKey]

    override fun upsertTastePref(pref: TastePref) {
        tastes[pref.scope to pref.scopeKey] = pref
    }

    override fun tasteAll(): List<TastePref> = tastes.values.toList()
}
