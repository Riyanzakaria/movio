package com.lagradost.cloudstream3.extractors

import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.api.Log
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.extractors.helper.JwPlayerHelper
import com.lagradost.cloudstream3.newSubtitleFile
import com.lagradost.cloudstream3.utils.AppUtils
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.getAndUnpack
import com.lagradost.cloudstream3.utils.newExtractorLink

// Extractor fungsional di berkas ini diporting dari recloudstream/cloudstream
// (GPL-3.0), folder library/.../extractors/, disesuaikan ke permukaan host-api:
// semua pengambilan halaman lewat klien tergarbang `app`, tanpa jalur WebView
// (proses :ext tidak punya WebView; fallback WebView upstream dilewati).

open class JWPlayer : ExtractorApi() {
    override var name: String = "JWPlayer"
    override var mainUrl: String = "https://www.jwplayer.com"
    override var requiresReferer: Boolean = false

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val script = app.get(url).document.selectFirst("script:containsData(sources:)") ?: return
        JwPlayerHelper.extractStreamLinks(script.data(), name, mainUrl, callback, subtitleCallback)
    }
}

open class VidHidePro : ExtractorApi() {
    override var name: String = "VidHidePro"
    override var mainUrl: String = "https://vidhidepro.com"
    override var requiresReferer: Boolean = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val headers = mapOf(
            "Sec-Fetch-Dest" to "empty",
            "Sec-Fetch-Mode" to "cors",
            "Sec-Fetch-Site" to "cross-site",
            "Origin" to mainUrl,
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36",
        )
        val response = app.get(getEmbedUrl(url), referer = referer)
        val script = if (com.lagradost.cloudstream3.utils.JsUnpacker(response.text).detect()) {
            getAndUnpack(response.text)
        } else {
            response.document.selectFirst("script:containsData(sources:)")?.data()
        } ?: return
        JwPlayerHelper.extractStreamLinks(script, name, mainUrl, callback, subtitleCallback, headers)
    }

    private fun getEmbedUrl(url: String): String = when {
        url.contains("/d/") -> url.replace("/d/", "/v/")
        url.contains("/download/") -> url.replace("/download/", "/v/")
        url.contains("/file/") -> url.replace("/file/", "/v/")
        else -> url.replace("/f/", "/v/")
    }
}

open class VidHidePro6 : VidHidePro() {
    override var mainUrl: String = "https://vidhidepre.com"
}

open class VidHidePro1 : VidHidePro() {
    override var mainUrl: String = "https://filelions.live"
}

open class VidHidePro2 : VidHidePro() {
    override var mainUrl: String = "https://filelions.online"
}

open class VidHidePro3 : VidHidePro() {
    override var mainUrl: String = "https://filelions.to"
}

open class VidhideExtractor : VidHidePro() {
    override var name: String = "VidHide"
    override var mainUrl: String = "https://vidhide.com"
    override var requiresReferer: Boolean = false
}

open class EmturbovidExtractor : ExtractorApi() {
    override var name: String = "Emturbovid"
    override var mainUrl: String = "https://emturbovid.com"
    override var requiresReferer: Boolean = false

    override suspend fun getUrl(url: String, referer: String?): List<ExtractorLink>? {
        val response = app.get(url, referer = referer ?: "$mainUrl/")
        val playerScript = response.document
            .select("script")
            .firstOrNull { it.data().contains("var urlPlay") }
            ?.html()
        val sources = mutableListOf<ExtractorLink>()
        if (!playerScript.isNullOrBlank()) {
            val m3u8Url = playerScript.substringAfter("var urlPlay = '").substringBefore("'")
            if (m3u8Url.isNotBlank() && m3u8Url != playerScript) {
                sources.add(
                    newExtractorLink(
                        source = name,
                        name = name,
                        url = m3u8Url,
                        type = ExtractorLinkType.M3U8,
                    ) {
                        this.referer = "$mainUrl/"
                        this.quality = Qualities.Unknown.value
                    }
                )
            }
        }
        return sources
    }

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        getUrl(url, referer)?.forEach(callback)
    }
}

open class FilemoonV2 : ExtractorApi() {
    override var name: String = "Filemoon"
    override var mainUrl: String = "https://filemoon.to"
    override var requiresReferer: Boolean = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val defaultHeaders = mapOf(
            "Referer" to url,
            "Sec-Fetch-Dest" to "iframe",
            "Sec-Fetch-Mode" to "navigate",
            "Sec-Fetch-Site" to "cross-site",
            "User-Agent" to "Mozilla/5.0 (X11; Linux x86_64; rv:137.0) Gecko/20100101 Firefox/137.0",
        )
        val initialResponse = app.get(url, headers = defaultHeaders)
        val iframeSrcUrl = initialResponse.document.selectFirst("iframe")?.attr("src")
        if (iframeSrcUrl.isNullOrEmpty()) {
            val fallbackScriptData = initialResponse.document
                .selectFirst("script:containsData(function(p,a,c,k,e,d))")
                ?.data().orEmpty()
            val unpackedScript = com.lagradost.cloudstream3.utils.JsUnpacker(fallbackScriptData).unpack()
            val linkFound = JwPlayerHelper.extractStreamLinks(
                unpackedScript.orEmpty(), name, mainUrl, callback, subtitleCallback, defaultHeaders
            )
            if (!linkFound) Log.d("FilemoonV2", "No iframe and no video URL found in script fallback.")
            return
        }
        val iframeHeaders = defaultHeaders + ("Accept-Language" to "en-US,en;q=0.5")
        val iframeResponse = app.get(iframeSrcUrl, headers = iframeHeaders)
        val iframeScriptData = iframeResponse.document
            .selectFirst("script:containsData(function(p,a,c,k,e,d))")
            ?.data().orEmpty()
        val unpackedScript = com.lagradost.cloudstream3.utils.JsUnpacker(iframeScriptData).unpack()
        val linkFound = JwPlayerHelper.extractStreamLinks(
            unpackedScript.orEmpty(), name, mainUrl, callback, subtitleCallback
        )
        if (!linkFound) Log.d("FilemoonV2", "No video URL found in iframe script; WebView fallback is unavailable in this host.")
    }
}

open class FileMoonIn : FilemoonV2() {
    override var mainUrl: String = "https://filemoon.in"
    override var name: String = "FileMoon"
}

open class Dailymotion : ExtractorApi() {
    override var mainUrl: String = "https://www.dailymotion.com"
    override var name: String = "Dailymotion"
    override var requiresReferer: Boolean = false
    private val baseUrl = "https://www.dailymotion.com"
    private val videoIdRegex = "^[kx][a-zA-Z0-9]+$".toRegex()

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val embedUrl = getEmbedUrl(url) ?: return
        val id = getVideoId(embedUrl) ?: return
        val response = app.get("$baseUrl/player/metadata/video/$id", referer = embedUrl).text
        val meta = AppUtils.tryParseJson<Metadata>(response) ?: return
        meta.qualities?.get("auto")?.forEach { quality ->
            val videoUrl = quality.url
            if (!videoUrl.isNullOrEmpty() && videoUrl.contains(".m3u8")) {
                callback.invoke(
                    newExtractorLink(name, name, videoUrl, ExtractorLinkType.M3U8)
                )
            }
        }
        meta.subtitles?.data?.values?.forEach { subData ->
            for (subUrl in subData.urls) {
                subtitleCallback(newSubtitleFile(subData.label, subUrl))
            }
        }
    }

    private fun getEmbedUrl(url: String): String? {
        if (url.contains("/embed/") || url.contains("/video/")) return url
        if (url.contains("geo.dailymotion.com")) {
            val videoId = url.substringAfter("video=")
            return "$baseUrl/embed/video/$videoId"
        }
        return null
    }

    private fun getVideoId(url: String): String? {
        val path = runCatching { java.net.URI(url).path }.getOrNull() ?: return null
        val id = path.substringAfter("/video/")
        return if (id.matches(videoIdRegex)) id else null
    }

    data class Metadata(
        @JsonProperty("qualities") val qualities: Map<String, List<Quality>>? = null,
        @JsonProperty("subtitles") val subtitles: SubtitlesWrapper? = null,
    )

    data class Quality(
        @JsonProperty("type") val type: String? = null,
        @JsonProperty("url") val url: String? = null,
    )

    data class SubtitlesWrapper(
        @JsonProperty("enable") val enable: Boolean = false,
        @JsonProperty("data") val data: Map<String, SubtitleData>? = null,
    )

    data class SubtitleData(
        @JsonProperty("label") val label: String = "",
        @JsonProperty("urls") val urls: List<String> = emptyList(),
    )
}

open class Geodailymotion : Dailymotion() {
    override var name: String = "GeoDailymotion"
    override var mainUrl: String = "https://geo.dailymotion.com"
}

open class Blogger : ExtractorApi() {
    override var name: String = "Blogger"
    override var mainUrl: String = "https://www.blogger.com"
    override var requiresReferer: Boolean = false

    override suspend fun getUrl(url: String, referer: String?): List<ExtractorLink> {
        val sources = mutableListOf<ExtractorLink>()
        for (script in app.get(url).document.select("script")) {
            val data = script.data()
            if (data.contains("\"streams\":[")) {
                val inner = data.substringAfter("\"streams\":[").substringBefore("]")
                val parsed = AppUtils.tryParseJson<List<ResponseSource>>("[$inner]") ?: continue
                for (src in parsed) {
                    sources.add(
                        newExtractorLink(name, name, src.playUrl) {
                            this.referer = "https://www.youtube.com/"
                            this.quality = when (src.formatId) {
                                18 -> 360
                                22 -> 720
                                else -> Qualities.Unknown.value
                            }
                        }
                    )
                }
            }
        }
        return sources
    }

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        getUrl(url, referer).forEach(callback)
    }

    private data class ResponseSource(
        @JsonProperty("play_url") val playUrl: String,
        @JsonProperty("format_id") val formatId: Int = 0,
    )
}

/**
 * Pixeldrain: halaman file /u/<id> (atau /file/<id>) dipetakan ke berkas
 * langsung /api/file/<id>. Provider seperti Samehadaku hanya menyerahkan URL
 * halaman lewat loadExtractor, jadi extractor ini wajib terdaftar bawaan —
 * tanpa itu loadLinks mereka menghasilkan nol tautan.
 */
open class PixelDrain : ExtractorApi() {
    override var name: String = "PixelDrain"
    override var mainUrl: String = "https://pixeldrain.com"
    override var requiresReferer: Boolean = true

    override suspend fun getUrl(url: String, referer: String?): List<ExtractorLink> {
        val id = url.trimEnd('/').substringAfterLast('/')
        if (id.isBlank()) return emptyList()
        return listOf(
            newExtractorLink(name, name, "$mainUrl/api/file/$id") {
                this.referer = referer ?: ""
                this.quality = Qualities.Unknown.value
            }
        )
    }

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        getUrl(url, referer).forEach(callback)
    }
}

/**
 * Acefile: halaman /f/<id> tidak membawa tautan langsung; halaman pemutarnya
 * (/player/<id>) memuat skrip ter-packer yang menyebut nama layanan dan URL
 * pemeriksaan — jawaban URL pemeriksaan itu JSON berisi tautan berkasnya.
 */
open class Acefile : ExtractorApi() {
    override var name: String = "Acefile"
    override var mainUrl: String = "https://acefile.co"
    override var requiresReferer: Boolean = false

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val id = "/(?:d|download|player|f|file)/(\\w+)".toRegex().find(url)?.groupValues?.get(1) ?: return
        val script = getAndUnpack(app.get("$mainUrl/player/$id").text)
        val service = """service\s*=\s*['"]([^'"]+)""".toRegex().find(script)?.groupValues?.get(1) ?: return
        val serverUrl = """['"](\S+check&id\S+?)['"]""".toRegex().find(script)?.groupValues?.get(1)
            ?.replace("\"+service+\"", service) ?: return
        val video = AppUtils.tryParseJson<Source>(app.get(serverUrl, referer = "$mainUrl/").text)?.data ?: return
        callback.invoke(newExtractorLink(name, name, video))
    }

    data class Source(
        @JsonProperty("data") val data: String? = null,
    )
}

/**
 * Stub kompatibilitas-muat untuk extractor yang belum diporting: mainUrl memakai
 * domain .invalid agar tidak pernah cocok dengan URL nyata dan tidak pernah
 * mengekstrak apa pun; keberadaannya hanya mencegah ClassNotFoundException saat
 * plugin pihak ketiga diregistrasi.
 */
abstract class StubExtractor(stubName: String) : ExtractorApi() {
    override var name: String = stubName
    override var mainUrl: String = "https://stub.invalid/$stubName"
    override var requiresReferer: Boolean = true
}

open class VidStack : StubExtractor("VidStack")
open class StreamWishExtractor : StubExtractor("StreamWish")
open class Filesim : StubExtractor("Filesim")
open class DoodLaExtractor : StubExtractor("DoodLaExtractor")
open class Gdriveplayer : StubExtractor("Gdriveplayer")
open class Hxfile : StubExtractor("Hxfile")
open class LuluStream : StubExtractor("LuluStream")
open class StreamSB : StubExtractor("StreamSB")
open class StreamTape : StubExtractor("StreamTape")
