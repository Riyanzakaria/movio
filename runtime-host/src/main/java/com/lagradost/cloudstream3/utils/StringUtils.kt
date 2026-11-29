package com.lagradost.cloudstream3.utils

import java.net.URLDecoder
import java.net.URLEncoder

/** Compatibility layer: meniru utils.StringUtils upstream (encode/decode URL komponen). */
object StringUtils {
    fun String.decodeUrl(): String = URLDecoder.decode(this, "UTF-8")
    fun String.encodeUrl(): String = URLEncoder.encode(this, "UTF-8").replace("+", "%20")
    fun String.encodeUri(): String = encodeUrl()
    fun String.decodeUri(): String = decodeUrl()
}
