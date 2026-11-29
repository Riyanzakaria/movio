package com.lagradost.cloudstream3.utils

import java.util.Locale

/**
 * Cermin fungsional sebagian SubtitleHelper upstream. Fungsi pemetaan bahasa
 * bersifat murni (tanpa jaringan) dan diimplementasikan sungguhan di sini —
 * plugin seperti SoraStream memanggil fromTwoLettersToLanguage saat dispatch.
 * Fungsi subtitle berbasis jaringan (unduh/pencarian) TIDAK dicerminkan:
 * belum ada plugin dalam cakupan yang merujuknya, dan menebak perilakunya
 * lebih buruk daripada membiarkannya absen secara eksplisit.
 */
object SubtitleHelper {
    /** Kode dua huruf (ISO 639-1) -> nama bahasa (Inggris), mis. "id" -> "Indonesian". */
    fun fromTwoLettersToLanguage(input: String): String {
        val code = input.trim().lowercase()
        if (code.length != 2) return input
        val name = Locale(code).getDisplayLanguage(Locale.ENGLISH)
        return if (name.isEmpty() || name.equals(code, ignoreCase = true)) input
        else name.replaceFirstChar { it.uppercase() }
    }

    /** Nama bahasa (Inggris) -> kode dua huruf, atau null bila tidak dikenal. */
    fun fromLanguageToTwoLetters(input: String): String? {
        val target = input.trim().lowercase()
        for (loc in Locale.getAvailableLocales()) {
            if (loc.language.length == 2 &&
                loc.getDisplayLanguage(Locale.ENGLISH).lowercase() == target
            ) return loc.language
        }
        return null
    }
}
