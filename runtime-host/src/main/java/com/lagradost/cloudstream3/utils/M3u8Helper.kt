package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.app
import java.net.URI

/**
 * Pembangkit link HLS (padanan utils.M3u8Helper di library resmi).
 * Mengambil playlist; bila master playlist, setiap varian menjadi ExtractorLink
 * dengan kualitas dari RESOLUTION (atau BANDWIDTH); bila media playlist, satu link.
 */
class M3u8Helper {
    companion object {
    suspend fun generateM3u8(
        source: String,
        streamUrl: String,
        referer: String? = null,
        quality: Int? = null,
        headers: Map<String, String> = mapOf(),
        name: String? = null
    ): List<ExtractorLink> {
        val effName = name ?: source
        val effReferer = referer ?: ""
        val text = app.get(streamUrl, headers = headers, referer = effReferer).text
        if (!text.contains("#EXTM3U")) {
            return listOf(ExtractorLink(source, effName, streamUrl, effReferer, quality ?: Qualities.Unknown.value, headers))
        }
        if (!text.contains("#EXT-X-STREAM-INF")) {
            return listOf(
                ExtractorLink(source, effName, streamUrl, effReferer, quality ?: Qualities.Unknown.value, headers, type = ExtractorLinkType.M3U8)
            )
        }
        val out = mutableListOf<ExtractorLink>()
        val lines = text.lines()
        var pendingQuality: Int? = null
        for (line in lines) {
            val t = line.trim()
            if (t.startsWith("#EXT-X-STREAM-INF")) {
                val res = Regex("RESOLUTION=(\\d+)x(\\d+)").find(t)
                val bw = Regex("BANDWIDTH=(\\d+)").find(t)
                pendingQuality = when {
                    res != null -> qualityFromHeight(res.groupValues[2].toInt())
                    bw != null -> qualityFromBandwidth(bw.groupValues[1].toLong())
                    else -> Qualities.Unknown.value
                }
            } else if (t.isNotEmpty() && !t.startsWith("#")) {
                val resolved = runCatching { URI(streamUrl).resolve(t).toString() }.getOrDefault(t)
                out.add(
                    ExtractorLink(source, effName, resolved, effReferer, pendingQuality ?: Qualities.Unknown.value, headers, type = ExtractorLinkType.M3U8)
                )
                pendingQuality = null
            }
        }
        return out.ifEmpty {
            listOf(ExtractorLink(source, effName, streamUrl, effReferer, quality ?: Qualities.Unknown.value, headers, type = ExtractorLinkType.M3U8))
        }
    }

    private fun qualityFromHeight(h: Int): Int = when {
        h >= 2160 -> Qualities.P2160.value
        h >= 1440 -> Qualities.P1440.value
        h >= 1080 -> Qualities.P1080.value
        h >= 720 -> Qualities.P720.value
        h >= 480 -> Qualities.P480.value
        h >= 360 -> Qualities.P360.value
        h >= 240 -> Qualities.P240.value
        else -> Qualities.P144.value
    }

    private fun qualityFromBandwidth(bw: Long): Int = when {
        bw >= 5_000_000 -> Qualities.P1080.value
        bw >= 2_500_000 -> Qualities.P720.value
        bw >= 1_000_000 -> Qualities.P480.value
        bw >= 500_000 -> Qualities.P360.value
        else -> Qualities.P240.value
    }
    }
}
