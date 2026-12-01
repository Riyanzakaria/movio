package id.movio.domain

import kotlin.math.ceil

/** Satu judul tersimpan di watchlist, berkunci identitas judul lintas sumber. */
data class WatchlistEntry(
    val titleKey: String,
    val titleName: String,
    val kind: TitleKind,
    val year: Int?,
    val posterUrl: String?,
    // Petunjuk sumber terakhir: untuk membuka Detail lagi, bukan identitas.
    val providerId: String?,
    val titleUrl: String?,
    val addedSeq: Long,
)

/**
 * Satu catatan tontonan: posisi terakhir satu episode (atau film) dari
 * satu judul. Identitas episode utama adalah nomor hasil normalisasi;
 * indeks adalah cadangan dan petunjuk resolusi milik sumber terakhir.
 */
data class HistoryRow(
    val titleKey: String,
    val episodeIndex: Int,
    val episodeNumber: Int?,
    val titleName: String,
    val kind: TitleKind,
    val year: Int?,
    val posterUrl: String?,
    val episodeCount: Int?,
    val providerId: String,
    val providerName: String,
    val titleUrl: String?,
    val episodeData: String?,
    val positionMs: Long,
    val durationMs: Long,
    val finished: Boolean,
    val seq: Long,
    val deletedAtMs: Long?,
)

/** Satu baris ingatan selera pada satu tingkat cakupan. */
data class TastePref(
    val scope: String,
    val scopeKey: String,
    val subtitleLang: String?,
    val quality: Int?,
    val providerId: String?,
    val updatedSeq: Long = 0,
)

/** Hasil resolusi ingatan selera: tiap sumbu bisa datang dari tingkat berbeda. */
data class ResolvedTaste(
    val subtitleLang: String?,
    val quality: Int?,
    val providerId: String?,
)

object TasteScopes {
    const val TITLE = "TITLE"
    const val SERIES = "SERIES"
    const val GENRE = "GENRE"
    const val GLOBAL = "GLOBAL"
}

object TasteValues {
    /** Pilihan subtitle mati disimpan sebagai nilai eksplisit, dibedakan dari tidak ada ingatan (null). */
    const val SUBTITLE_OFF = "OFF"
}

/**
 * Ambang mulai & selesai untuk posisi tonton. Posisi di bawah
 * [MIN_RESUME_MS] dianggap belum mulai dan tidak ditawarkan sebagai
 * resume; selesai adalah sisa paling banyak [FINISH_REMAINING_MS] atau
 * posisi mencapai [FINISH_FRACTION] durasi. Durasi yang tidak diketahui
 * tidak pernah menghasilkan keadaan selesai — sistem tidak menebak.
 */
object ResumePolicy {
    const val MIN_RESUME_MS = 10_000L
    const val FINISH_REMAINING_MS = 60_000L
    const val FINISH_FRACTION = 0.95

    fun isFinished(positionMs: Long, durationMs: Long): Boolean {
        if (durationMs <= 0L || positionMs <= 0L) return false
        if (durationMs - positionMs <= FINISH_REMAINING_MS) return true
        return positionMs.toDouble() >= FINISH_FRACTION * durationMs.toDouble()
    }

    fun isResumable(positionMs: Long, finished: Boolean): Boolean =
        !finished && positionMs >= MIN_RESUME_MS
}

/** Format teks posisi & sisa waktu, satu-satunya bentuk yang digambar UI. */
object LibraryFormat {

    /** mm:ss di bawah satu jam, j:mm:ss di atasnya. */
    fun clock(positionMs: Long): String {
        val totalSeconds = (positionMs / 1000).coerceAtLeast(0)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    /**
     * "Tersisa X mnt" dengan X dibulatkan ke atas; null bila durasi
     * tidak diketahui atau tidak ada sisa — teks tidak menebak.
     * Nilai terkecil yang tampil adalah 1 mnt: sisa di bawah itu sudah
     * berkeadaan selesai menurut [ResumePolicy].
     */
    fun remainingLabel(positionMs: Long, durationMs: Long): String? {
        if (durationMs <= 0L) return null
        val remainingMs = durationMs - positionMs
        if (remainingMs <= 0L) return null
        val minutes = ceil(remainingMs / 60_000.0).toLong().coerceAtLeast(1L)
        return "Tersisa $minutes mnt"
    }
}

/**
 * Pencocokan episode lintas sumber. Nomor episode hasil normalisasi
 * adalah identitas utama: nomor yang dikenal tetapi tidak ada di
 * sumber tujuan berarti TIDAK ditemukan — jatuh ke indeks pada keadaan
 * itu bisa memutar episode yang salah secara diam-diam, jadi indeks
 * hanya dipakai bila nomor memang tidak terbaca sejak awal.
 */
object EpisodeMatcher {

    /** Indeks episode tujuan yang sepadan, atau -1 bila tidak ditemukan. */
    fun matchIndex(savedNumber: Int?, savedIndex: Int, targetNumbers: List<Int?>): Int {
        if (savedNumber != null) {
            return targetNumbers.indexOfFirst { it == savedNumber }
        }
        return if (savedIndex in targetNumbers.indices) savedIndex else -1
    }

    /**
     * Apakah posisi tersimpan boleh dipakai untuk episode yang akan
     * diputar: bila kedua sisi punya nomor dan nomornya berbeda, posisi
     * itu milik episode lain.
     */
    fun positionApplies(savedNumber: Int?, targetNumber: Int?): Boolean =
        savedNumber == null || targetNumber == null || savedNumber == targetNumber
}

/**
 * Resolusi ingatan selera per sumbu: judul > serial > genre > global.
 * Satu sumbu boleh jatuh ke tingkat yang lebih umum sementara sumbu
 * lain berhenti di tingkat judul — tidak ada resolusi satu paket.
 */
object TasteResolver {

    fun resolve(
        prefs: List<TastePref>,
        titleKey: String,
        seriesKey: String,
        kind: TitleKind,
    ): ResolvedTaste {
        val ordered = listOf(
            TasteScopes.TITLE to titleKey,
            TasteScopes.SERIES to seriesKey,
            TasteScopes.GENRE to kind.name,
            TasteScopes.GLOBAL to "",
        )
        fun <T> pick(selector: (TastePref) -> T?): T? {
            for ((scope, key) in ordered) {
                val pref = prefs.firstOrNull { it.scope == scope && it.scopeKey == key } ?: continue
                selector(pref)?.let { return it }
            }
            return null
        }
        return ResolvedTaste(
            subtitleLang = pick { it.subtitleLang },
            quality = pick { it.quality },
            providerId = pick { it.providerId },
        )
    }

    /** Apakah trek subtitle ini adalah bahasa yang diingat (dibandingkan sebagai nama bahasa manusia). */
    fun subtitleMatches(trackLang: String, rememberedLang: String): Boolean {
        if (rememberedLang == TasteValues.SUBTITLE_OFF) return false
        return LanguageNames.displayName(trackLang) == LanguageNames.displayName(rememberedLang)
    }
}

/**
 * Batas retensi riwayat: urutan memakai penghitung monoton internal,
 * bukan jam dinding, supaya lompatan jam perangkat tidak mengacak
 * urutan. Anggota watchlist tidak pernah dibersihkan otomatis.
 */
object RetentionPolicy {
    const val MAX_TITLES = 300
    const val MAX_EPISODES_PER_TITLE = 512

    /**
     * Judul yang harus dibersihkan agar jumlah judul tidak melebihi
     * [maxTitles]: yang paling lama tidak ditonton lebih dulu.
     * Mengembalikan daftar lebih pendek dari kelebihan bila sisanya
     * anggota watchlist — watchlist tidak dikorbankan demi batas.
     */
    fun titlesToPurge(
        latestSeqPerTitle: Map<String, Long>,
        watchlistKeys: Set<String>,
        maxTitles: Int = MAX_TITLES,
    ): List<String> {
        if (latestSeqPerTitle.size <= maxTitles) return emptyList()
        val excess = latestSeqPerTitle.size - maxTitles
        return latestSeqPerTitle.entries
            .filter { it.key !in watchlistKeys }
            .sortedBy { it.value }
            .take(excess)
            .map { it.key }
    }

    /** Baris episode satu judul yang melebihi batas per judul: yang tertua lebih dulu. */
    fun episodeRowsBeyondCap(rows: List<HistoryRow>, maxPerTitle: Int = MAX_EPISODES_PER_TITLE): List<HistoryRow> {
        if (rows.size <= maxPerTitle) return emptyList()
        return rows.sortedBy { it.seq }.take(rows.size - maxPerTitle)
    }
}

/** Keadaan tonton ringkas satu judul untuk baris watchlist. */
sealed interface WatchStatus {
    data object NotWatched : WatchStatus

    /** Label episode terakhir ("Episode 3 dari 12"); null bila tidak terbaca (mis. film). */
    data class Watching(val episodeLabel: String?) : WatchStatus
    data object Finished : WatchStatus
}

object WatchStatusResolver {

    /**
     * Status dari baris riwayat judul itu: belum ditonton bila kosong;
     * selesai bila baris terakhir adalah episode terakhir dan selesai;
     * selain itu sedang ditonton dengan label episode terakhirnya.
     * Yang tidak diketahui ditinggalkan, tidak dikarang.
     */
    fun resolve(rows: List<HistoryRow>): WatchStatus {
        if (rows.isEmpty()) return WatchStatus.NotWatched
        val latest = rows.maxByOrNull { it.seq } ?: return WatchStatus.NotWatched
        val displayNumber = latest.episodeNumber ?: (latest.episodeIndex + 1)
        val count = latest.episodeCount
        val isLast = if (count != null && count > 0) displayNumber >= count else rows.size == 1
        if (latest.finished && isLast) return WatchStatus.Finished
        val label = if (count != null && count > 1) {
            "Episode $displayNumber dari $count"
        } else if (count != null || rows.size > 1) {
            "Episode $displayNumber"
        } else {
            null
        }
        return WatchStatus.Watching(label)
    }
}
