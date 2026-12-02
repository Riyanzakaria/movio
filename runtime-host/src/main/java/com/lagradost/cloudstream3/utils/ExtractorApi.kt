package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.AudioFile

/**
 * Permukaan utils tahap 1: ExtractorLink/ExtractorApi dengan bentuk meniru library resmi.
 * Resolusi link sungguhan (jaringan) tetap digerbang companion (HostNetwork/izin plugin).
 */
enum class ExtractorLinkType {
    VIDEO, M3U8, DASH, TORRENT, MAGNET
}

/** Penanda "tebak tipe dari URL" di CloudStream: nilainya null. */
val INFER_TYPE: ExtractorLinkType? = null

enum class Qualities(var value: Int, val defaultPriority: Int) {
    Unknown(400, 0), P144(144, 0), P240(240, 1), P360(360, 2), P480(480, 3),
    P720(720, 4), P1080(1080, 5), P1440(1440, 6), P2160(2160, 7), P4320(4320, 8);

    companion object {
        fun getStringByInt(quality: Int?): String = when (quality) {
            4320 -> "8K"; 2160 -> "4K"; 1440 -> "1440p"; 1080 -> "1080p"
            720 -> "720p"; 480 -> "480p"; 360 -> "360p"; 240 -> "240p"; 144 -> "144p"
            else -> "Unknown"
        }
    }
}

fun getQualityFromName(qualityName: String?): Int {
    val check = (qualityName ?: return Qualities.Unknown.value).trim().lowercase().replace(" ", "")
    return when {
        check.contains("4320") || check.contains("8k") -> Qualities.P4320.value
        check.contains("2160") || check.contains("4k") -> Qualities.P2160.value
        check.contains("1440") -> Qualities.P1440.value
        check.contains("1080") -> Qualities.P1080.value
        check.contains("720") -> Qualities.P720.value
        check.contains("480") -> Qualities.P480.value
        check.contains("360") -> Qualities.P360.value
        check.contains("240") -> Qualities.P240.value
        check.contains("144") -> Qualities.P144.value
        else -> Qualities.Unknown.value
    }
}

open class ExtractorLink(
    open val source: String,
    open val name: String,
    override val url: String,
    override var referer: String = "",
    open var quality: Int = Qualities.Unknown.value,
    override var headers: Map<String, String> = mapOf(),
    open var extractorData: String? = null,
    open var type: ExtractorLinkType = ExtractorLinkType.VIDEO,
    open var audioTracks: List<AudioFile> = emptyList()
) : com.lagradost.cloudstream3.IDownloadableMinimum {
    val isM3u8: Boolean get() = type == ExtractorLinkType.M3U8
    val isDash: Boolean get() = type == ExtractorLinkType.DASH
}

/** Link DRM (Widevine/PlayReady/ClearKey) — tahap 2: bentuk data; pemutaran DRM di aplikasi utama. */
open class DrmExtractorLink(
    source: String,
    name: String,
    url: String,
    referer: String = "",
    quality: Int = Qualities.Unknown.value,
    headers: Map<String, String> = mapOf(),
    extractorData: String? = null,
    type: ExtractorLinkType = ExtractorLinkType.VIDEO,
    audioTracks: List<AudioFile> = emptyList(),
    var uuid: java.util.UUID? = null,
    var kid: String? = null,
    var key: String? = null,
    var licenseUrl: String? = null
) : ExtractorLink(source, name, url, referer, quality, headers, extractorData, type, audioTracks)

suspend fun newDrmExtractorLink(
    source: String,
    name: String,
    url: String,
    type: ExtractorLinkType? = null,
    uuid: java.util.UUID,
    initializer: suspend DrmExtractorLink.() -> Unit = { }
): DrmExtractorLink {
    val builder = DrmExtractorLink(
        source = source, name = name, url = url, type = type ?: inferType(url), uuid = uuid
    )
    builder.initializer(); return builder
}

data class PlayListItem(val url: String, val durationUs: Long = 0L)

data class ExtractorLinkPlayList(
    override val source: String,
    override val name: String,
    val playlist: List<PlayListItem>,
    override val url: String,
    override var referer: String = "",
    override var quality: Int = Qualities.Unknown.value,
    override var headers: Map<String, String> = mapOf(),
    override var extractorData: String? = null,
    override var type: ExtractorLinkType = ExtractorLinkType.VIDEO,
    override var audioTracks: List<AudioFile> = emptyList()
) : ExtractorLink(source, name, url, referer, quality, headers, extractorData, type, audioTracks)

suspend fun newExtractorLink(
    source: String,
    name: String,
    url: String,
    type: ExtractorLinkType? = null,
    initializer: suspend ExtractorLink.() -> Unit = { }
): ExtractorLink {
    val builder = ExtractorLink(
        source = source, name = name, url = url,
        type = type ?: inferType(url)
    )
    builder.initializer(); return builder
}

private fun inferType(url: String): ExtractorLinkType = when {
    url.contains(".m3u8") -> ExtractorLinkType.M3U8
    url.contains(".mpd") -> ExtractorLinkType.DASH
    url.startsWith("magnet:") -> ExtractorLinkType.MAGNET
    else -> ExtractorLinkType.VIDEO
}

abstract class ExtractorApi {
    open var name: String = "None"
    open var mainUrl: String = "None"
    open var requiresReferer: Boolean = false
    var sourcePlugin: String? = null

    /** Apakah extractor ini menangani URL tersebut (bawaan: awalan mainUrl). */
    open fun isUrlValid(url: String): Boolean = url.startsWith(mainUrl)

    open suspend fun getUrl(
        url: String,
        referer: String? = null,
        subtitleCallback: (com.lagradost.cloudstream3.SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        throw NotImplementedError()
    }

    /** Bentuk pengumpul yang dipakai sebagian extractor resmi: menjalankan
     *  getUrl versi callback dan mengembalikan link yang terkumpul. Extractor
     *  yang hanya menimpa bentuk ini tetap bekerja lewat loadExtractor. */
    open suspend fun getUrl(url: String, referer: String? = null): List<ExtractorLink>? {
        val out = mutableListOf<ExtractorLink>()
        getUrl(url, referer, { }, { out.add(it) })
        return out
    }
}

val extractorApis: MutableList<ExtractorApi> =
    java.util.concurrent.CopyOnWriteArrayList()

/** Mencari extractor terdaftar yang menangani URL ini dan menjalankannya (padanan ExtractorApiKt.loadExtractor). */
suspend fun loadExtractor(
    url: String,
    referer: String? = null,
    subtitleCallback: (com.lagradost.cloudstream3.SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit
): Boolean {
    val extractor = extractorApis.firstOrNull { runCatching { it.isUrlValid(url) }.getOrDefault(false) }
    if (extractor != null) {
        extractor.getUrl(url, referer, subtitleCallback, callback)
        return true
    }
    // Tidak ada extractor terdaftar yang menangani URL ini: coba fallback
    // WebView untuk embed yang alamat alirannya hanya muncul lewat
    // JavaScript halaman. Fallback hanya menyentuh URL http/https yang
    // bukan tautan aliran langsung, dan kegagalannya berarti false —
    // persis perilaku sebelum fallback ini ada.
    val isHttp = url.startsWith("http://") || url.startsWith("https://")
    if (!isHttp) return false
    if (id.streamingmodular.companion.webview.StreamUrlClassifier.isStreamUrl(url)) return false
    return id.streamingmodular.companion.webview.JsWebViewExtractor.tryExtract(url, referer, callback)
}

// ---------- Helper kompatibilitas tambahan (dirujuk plugin pihak ketiga) ----------

/** Memperbaiki URL relatif terhadap mainUrl extractor (padanan ExtractorApiKt.fixUrl). */
fun ExtractorApi.fixUrl(url: String): String = when {
    url.startsWith("http://") || url.startsWith("https://") -> url
    url.startsWith("//") -> "https:$url"
    url.startsWith("/") -> mainUrl.trimEnd('/') + url
    else -> mainUrl.trimEnd('/') + "/" + url
}

/** Mengubah URL menjadi https bila skemanya relatif/http (padanan ExtractorApiKt.httpsify). */
fun httpsify(url: String): String = when {
    url.startsWith("//") -> "https:$url"
    url.startsWith("http://") -> "https://" + url.removePrefix("http://")
    else -> url
}

/** Membongkar JS ter-packer dari string HTML/teks (padanan ExtractorApiKt.getPacked). */
fun getPacked(string: String): String {
    val unpacker = JsUnpacker(string)
    return if (unpacker.detect()) unpacker.unpack() ?: string else string
}

/** Sama seperti getPacked; nama resmi yang dipakai plugin untuk alur yang sama. */
fun getAndUnpack(string: String): String = getPacked(string)

/** Bentuk loadExtractor tanpa referer (padanan overload library resmi). */
suspend fun loadExtractor(
    url: String,
    subtitleCallback: (com.lagradost.cloudstream3.SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit
): Boolean = loadExtractor(url, null, subtitleCallback, callback)
