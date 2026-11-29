package id.movio.domain

import id.movio.providercore.AccessControl
import id.movio.providercore.GateEvaluation
import id.movio.providercore.LegacyAuthorizationClass
import id.movio.providercore.PlaybackPolicy
import id.movio.providercore.SecurityStatus
import id.movio.providercore.TechnicalClass

/** Satu tautan aliran hasil resolusi loadLinks, apa adanya dari sumbernya. */
data class StreamLink(
    val name: String,
    val source: String,
    val url: String,
    val referer: String = "",
    val headers: Map<String, String> = emptyMap(),
    val quality: Int = 0,
    val type: String = TYPE_VIDEO,
) {
    val isPlayable: Boolean get() = type == TYPE_VIDEO || type == TYPE_M3U8 || type == TYPE_DASH
    val qualityLabel: String get() = qualityLabelOf(quality)

    companion object {
        const val TYPE_VIDEO = "VIDEO"
        const val TYPE_M3U8 = "M3U8"
        const val TYPE_DASH = "DASH"
    }
}

fun qualityLabelOf(quality: Int): String = when {
    // 400 adalah nilai sentinel Qualities.Unknown di API sumber, bukan 400p.
    quality == 400 -> "Tidak tertera"
    quality >= 2160 -> "4K"
    quality >= 1440 -> "1440p"
    quality >= 1080 -> "1080p"
    quality >= 720 -> "720p"
    quality >= 480 -> "480p"
    quality >= 360 -> "360p"
    quality >= 240 -> "240p"
    quality >= 144 -> "144p"
    quality > 0 -> "${quality}p"
    else -> "Tidak tertera"
}

/** Satu berkas subtitle eksternal dari sumber, dipilih di dalam pemutar. */
data class SubtitleTrack(
    val lang: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

/** Hasil resolusi satu episode/film: tautan + subtitle dari satu sumber. */
data class ResolvedStreams(
    val links: List<StreamLink>,
    val subtitles: List<SubtitleTrack>,
    val providerOk: Boolean,
)

object LinkOrdering {
    private fun typeRank(type: String): Int = when (type) {
        StreamLink.TYPE_M3U8 -> 0
        StreamLink.TYPE_DASH -> 1
        StreamLink.TYPE_VIDEO -> 2
        else -> 3
    }

    /** Hanya tautan yang bisa diputar pemutar, terurut untuk dicoba berurutan. */
    fun playableInOrder(links: List<StreamLink>): List<StreamLink> =
        links.filter { it.isPlayable }
            .sortedWith(compareBy({ typeRank(it.type) }, { -it.quality }, { it.name }))
}

/**
 * Kelayakan putar untuk provider yang terdaftar di runtime, dinilai dengan
 * model empat gerbang yang sama dengan registry (PlaybackPolicy).
 *
 * Provider hanya bisa terdaftar sesudah lolos pipa impor runtime (verifikasi
 * tanda tangan/pin + pindaian izin), jadi sumbu teknis = Compatible dan
 * keamanan = Passed. Sumbu hak konten dipetakan dari label lisensi manifest.
 * Sumbu akses adalah masukan eksplisit: bawaan Public; nilai lain (mis.
 * AuthenticationRequired untuk provider berpola Budi) menahan putar dan
 * tidak pernah dicoba lewati dari sini.
 */
object PlaybackEligibility {

    fun evaluate(license: String?, access: AccessControl = AccessControl.Public): GateEvaluation {
        val legacy = when (license?.trim()?.lowercase()) {
            "verified" -> LegacyAuthorizationClass.Verified
            "restricted" -> LegacyAuthorizationClass.Restricted
            "declared" -> LegacyAuthorizationClass.Declared
            "publicrepository", "public-repository", "public" -> LegacyAuthorizationClass.PublicRepository
            else -> LegacyAuthorizationClass.Unknown
        }
        return PlaybackPolicy.evaluate(
            technical = TechnicalClass.Compatible,
            security = SecurityStatus.Passed,
            access = access,
            rights = PlaybackPolicy.mapLegacyRights(legacy),
            rightsOrigin = legacy,
        )
    }

    /** Penjelasan berbahasa pengguna untuk putar yang tertahan gerbang. */
    fun blockedMessage(evaluation: GateEvaluation): String = when {
        "access" in evaluation.blockedBy && evaluation.access == AccessControl.AuthenticationRequired ->
            "Sumber ini meminta masuk terlebih dahulu. Movio tidak memutar konten yang terkunci di balik masuk."
        "access" in evaluation.blockedBy ->
            "Sumber ini tidak terbuka untuk diputar (akses: ${evaluation.access.name})."
        "content-rights" in evaluation.blockedBy ->
            "Judul ini tidak boleh diputar karena hak kontennya terlarang."
        "security" in evaluation.blockedBy ->
            "Sumber ini belum lolos pemeriksaan keamanan, jadi belum bisa diputar."
        "technical" in evaluation.blockedBy ->
            "Sumber ini belum bisa dijalankan oleh pemutar."
        else -> "Judul ini belum bisa diputar dari sumber ini."
    }
}

/**
 * Posisi tonton milik judul+episode (bukan milik provider), disimpan di
 * memori sesi: ganti sumber di tengah sesi tidak mengulang dari awal.
 * Persistensi lintas sesi adalah paket riwayat berikutnya.
 */
class SessionPositionStore {
    private val positions = mutableMapOf<String, Long>()

    fun key(title: String, episodeIndex: Int?, data: String): String =
        "${TitleGrouper.normalizeTitle(title)}|${episodeIndex?.toString() ?: data}"

    fun save(key: String, positionMs: Long) {
        if (positionMs > 0) positions[key] = positionMs
    }

    fun get(key: String): Long = positions[key] ?: 0L

    fun clear(key: String) {
        positions.remove(key)
    }
}

/** Satu pengukuran mulai putar: ketuk Putar sampai frame pertama tampil. */
data class StartMeasurement(
    val source: String,
    val tapToFirstFrameMs: Long,
    val stableFor3Seconds: Boolean,
) {
    /** Definisi lulus janji mulai cepat: frame pertama tampil + 3 detik tanpa buffering. */
    val meetsPromise: Boolean get() = tapToFirstFrameMs <= StartBudget.BUDGET_MS && stableFor3Seconds
}

object StartBudget {
    const val BUDGET_MS = 3_000L

    /** Target PRD: 80% sesi memenuhi definisi lulus. */
    const val TARGET_SHARE = 0.80

    fun shareMeeting(measurements: List<StartMeasurement>): Double =
        if (measurements.isEmpty()) 0.0
        else measurements.count { it.meetsPromise }.toDouble() / measurements.size

    fun medianFirstFrameMs(measurements: List<StartMeasurement>): Long {
        if (measurements.isEmpty()) return 0L
        val sorted = measurements.map { it.tapToFirstFrameMs }.sorted()
        return sorted[sorted.size / 2]
    }
}

/**
 * Anggaran waktu dispatch ke runtime, per kelas panggilan. Resolusi tautan
 * (loadLinks) satu panggilan dapat mengurai halaman batch berisi puluhan
 * episode beserta cermin-cerminnya, jadi kelasnya paling longgar; panggilan
 * katalog tetap pendek. Batas atas tiap kelas tetap ada — dispatch yang
 * benar-benar menggantung tetap terputus pada batas kelasnya. Runtime
 * memakai nilai yang sama dalam detik; klien HTTP memberi kelonggaran di
 * atasnya untuk perjalanan loopback dan serialisasi.
 */
object DispatchBudgets {
    const val LINKS_MS = 120_000L
    const val DETAIL_MS = 60_000L
    const val CATALOG_MS = 20_000L
    const val CLIENT_MARGIN_MS = 30_000L

    fun runtimeBudgetMs(method: String): Long = when (method) {
        "loadLinks" -> LINKS_MS
        "load" -> DETAIL_MS
        else -> CATALOG_MS
    }

    fun clientReadTimeoutMs(method: String): Long = runtimeBudgetMs(method) + CLIENT_MARGIN_MS
}

/** Hasil satu peserta balapan tautan: lama sampai byte pertama tiba, atau null bila gagal/belum tiba. */
data class RaceOutcome(val url: String, val firstByteMs: Long?)

/**
 * Urutan kandidat sesudah balapan byte-pertama: tautan yang byte pertamanya
 * tiba paling awal pindah ke depan, sisanya mempertahankan urutan mutu
 * semula. Bila tidak ada peserta yang menghasilkan byte, urutan asal
 * dikembalikan apa adanya.
 */
object LinkRace {
    fun order(candidates: List<StreamLink>, outcomes: List<RaceOutcome>): List<StreamLink> {
        val winner = outcomes.filter { it.firstByteMs != null }.minByOrNull { it.firstByteMs!! }
            ?: return candidates
        val idx = candidates.indexOfFirst { it.url == winner.url }
        if (idx <= 0) return candidates
        val out = candidates.toMutableList()
        out.add(0, out.removeAt(idx))
        return out
    }
}
