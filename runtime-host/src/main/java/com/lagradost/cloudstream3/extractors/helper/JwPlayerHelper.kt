package com.lagradost.cloudstream3.extractors.helper

import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.api.Log
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.newSubtitleFile
import com.lagradost.cloudstream3.utils.AppUtils
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.INFER_TYPE
import com.lagradost.cloudstream3.utils.M3u8Helper
import com.lagradost.cloudstream3.utils.newExtractorLink

// Ported from recloudstream/cloudstream (GPL-3.0), extractors/helper/JWPlayerHelper.kt.
object JwPlayerHelper {
    private val sourceRegex = Regex(""""?sources"?:\s*(\[.*?\])""")
    private val tracksRegex = Regex(""""?tracks"?:\s*(\[.*?\])""")
    private val m3u8Regex = Regex("""[:=]\s*"([^"\s]+(\.m3u8|master\.txt)[^"\s]*)""")

    suspend fun extractStreamLinks(
        script: String,
        sourceName: String,
        mainUrl: String,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit,
        headers: Map<String, String> = mapOf(),
    ): Boolean {
        val sourceMatches = sourceRegex.findAll(script).flatMap { sourceMatch ->
            val match = sourceMatch.groupValues[1].addMarks("file", "label", "type")
            AppUtils.tryParseJson<List<Source>>(match).orEmpty()
        }.toList()

        var extractedLinks = mutableListOf<ExtractorLink>()
        for (link in sourceMatches) {
            val cleanUrl = link.file.replace("\\/", "/")
            if (cleanUrl.contains(".m3u8") || cleanUrl.contains(".txt")) {
                try {
                    extractedLinks += M3u8Helper.generateM3u8(
                        source = sourceName,
                        streamUrl = cleanUrl,
                        referer = mainUrl,
                        headers = headers,
                    )
                } catch (e: Exception) {
                    Log.d("JW_PLAYER_HELPER", "Error generating M3U8 links: ${e.message}")
                }
            } else {
                extractedLinks += newExtractorLink(
                    source = sourceName,
                    name = sourceName,
                    url = fixUrl(cleanUrl, mainUrl),
                ) {
                    this.referer = url
                    this.headers = headers
                }
            }
        }

        if (extractedLinks.isEmpty()) {
            val fallback = mutableListOf<ExtractorLink>()
            for (match in m3u8Regex.findAll(script)) {
                val cleanUrl = match.groupValues[1].replace("\\/", "/")
                val isM3u8 = cleanUrl.contains(".m3u8") || cleanUrl.contains(".txt")
                fallback += newExtractorLink(
                    source = sourceName,
                    name = sourceName,
                    url = fixUrl(cleanUrl, mainUrl),
                    type = if (isM3u8) ExtractorLinkType.M3U8 else INFER_TYPE,
                ) {
                    this.referer = url
                    this.headers = headers
                }
            }
            extractedLinks = fallback
        }

        val tracksMatches = tracksRegex.findAll(script).flatMap { trackMatch ->
            val match = trackMatch.groupValues[1].addMarks("file", "kind", "label")
            AppUtils.tryParseJson<List<Track>>(match).orEmpty()
        }.toList()

        val subtitleFiles = mutableListOf<SubtitleFile>()
        for (track in tracksMatches) {
            val isCaption = track.kind.orEmpty().contains("caption") ||
                track.kind.orEmpty().contains("subtitle")
            if (isCaption && track.file != null && track.label != null) {
                subtitleFiles += newSubtitleFile(
                    lang = track.label,
                    url = fixUrl(track.file, mainUrl),
                )
            }
        }

        extractedLinks.forEach { callback.invoke(it) }
        subtitleFiles.forEach { subtitleCallback.invoke(it) }
        return sourceMatches.isNotEmpty() || subtitleFiles.isNotEmpty()
    }

    fun canParseJwScript(script: String): Boolean = sourceRegex.containsMatchIn(script)

    private fun fixUrl(url: String, mainUrl: String): String = when {
        url.startsWith("/") -> mainUrl + url
        url.startsWith("http") -> url
        else -> "$mainUrl/$url"
    }

    private fun String.addMarks(vararg strings: String): String =
        strings.fold(this) { accumulator, str ->
            accumulator.replace(Regex("\"?$str\"?"), "\"$str\"")
        }

    private data class Source(
        @JsonProperty("file") val file: String,
        @JsonProperty("label") val label: String? = null,
        @JsonProperty("type") val type: String? = null,
    )

    data class Track(
        @JsonProperty("file") val file: String? = null,
        @JsonProperty("label") val label: String? = null,
        @JsonProperty("kind") val kind: String? = null,
    )
}
