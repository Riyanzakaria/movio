package com.lagradost.cloudstream3.utils

import com.fasterxml.jackson.module.kotlin.readValue
import com.lagradost.cloudstream3.mapper
import kotlin.reflect.KClass

/**
 * Padanan utils.AppUtils di library resmi, didukung Jackson (mapper host).
 * Perbedaan sadar: jalur kotlinx-serialization resmi tidak dibawa host;
 * semua parse/serialize lewat Jackson, yang juga jadi fallback resmi mereka.
 */
object AppUtils {
    fun Any.toJson(): String {
        if (this is String) return this
        return toJsonLiteral()
    }

    fun Any.toJsonLiteral(): String = mapper.writeValueAsString(this)

    fun <T : Any> parseJson(value: String, kClass: KClass<T>): T =
        mapper.readValue(value, kClass.java)

    inline fun <reified T : Any> parseJson(value: String): T = mapper.readValue(value)

    inline fun <reified T> tryParseJson(value: String?): T? {
        return try {
            if (value == null) null else parseJson(value)
        } catch (_: Exception) {
            null
        }
    }
}
