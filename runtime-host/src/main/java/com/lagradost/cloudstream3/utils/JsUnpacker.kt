package com.lagradost.cloudstream3.utils

/**
 * Compatibility layer: unpacker JavaScript ter-pack gaya Dean Edwards (eval(function(p,a,c,k,e,...)))
 * — implementasi algoritma unpack standar yang sama dengan utils.JsUnpacker upstream:
 * payload diurai dengan kamus kata kunci berdasarkan radix.
 */
class JsUnpacker(private val packedJS: String?) {

    fun detect(): Boolean =
        packedJS?.contains("eval(function(p,a,c,k,e,") == true

    fun unpack(): String? {
        val src = packedJS ?: return null
        val m = Regex("""\}\('(.*)',(\d+),(\d+),'([^']*)'\.split\('\|'\)""", RegexOption.DOT_MATCHES_ALL)
            .find(src) ?: return null
        var payload = m.groupValues[1]
        val radix = m.groupValues[2].toIntOrNull() ?: return null
        val count = m.groupValues[3].toIntOrNull() ?: return null
        val keywords = m.groupValues[4].split("|")
        // Ganti token dari indeks tertinggi ke terendah agar tidak menimpa sebagian.
        for (i in count - 1 downTo 0) {
            val word = keywords.getOrNull(i)?.takeIf { it.isNotEmpty() } ?: continue
            val token = unbase(i, radix)
            payload = payload.replace(Regex("""\b${Regex.escape(token)}\b"""), word)
        }
        return payload
    }

    companion object {
        private val BASE62 = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"

        fun unbase(str: String, radix: Int): Int {
            var result = 0
            for (c in str) {
                val digit = BASE62.indexOf(c)
                if (digit < 0) return 0
                result = result * radix + digit
            }
            return result
        }

        private fun unbase(value: Int, radix: Int): String {
            if (value == 0) return "0"
            var v = value
            val sb = StringBuilder()
            while (v > 0) { sb.append(BASE62[v % radix]); v /= radix }
            return sb.reverse().toString()
        }

        fun String.load(): String? = JsUnpacker(this).unpack()
    }
}
