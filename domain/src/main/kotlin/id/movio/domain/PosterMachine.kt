package id.movio.domain

import kotlin.math.abs
import kotlin.math.floor

/**
 * Poster Mesin Movio — porting Kotlin dari design/identity/posters.js (dok. 24).
 *
 * Generator poster prosedural deterministik: benih = hash FNV-1a dari judul,
 * palet = genre (token identity.genrePalette, DS v1.2), motif = dua cincin
 * busur Movio terpotong di salah satu sudut. Judul yang sama selalu
 * menghasilkan spesifikasi yang sama — kesetiaan porting dibuktikan terhadap
 * keluaran implementasi JS asli di PosterMachineTest.
 *
 * Kelas ini murni (tanpa Android/Compose): ia menghasilkan PosterSpec;
 * penggambaran di layar adalah tugas app-ui.
 */
object PosterMachine {

    /** Palet duotone per genre: (atas, bawah). Persis token identity.genrePalette. */
    val genrePalettes: Map<String, Pair<String, String>> = linkedMapOf(
        "Aksi" to ("#381B10" to "#130806"),
        "Drama" to ("#183629" to "#081009"),
        "Fantasi" to ("#261C42" to "#0C0817"),
        "Horor" to ("#171D24" to "#04060A"),
        "Komedi" to ("#2E2410" to "#100C05"),
        "Misteri" to ("#1D2D40" to "#0A0E15"),
        "Romansa" to ("#37222B" to "#110A0C"),
        "Sci-Fi" to ("#11303F" to "#050D13"),
    )

    const val DEFAULT_GENRE = "Drama"

    /** Warna label genre·tahun di poster (dari posters.js; konstanta aset identitas). */
    const val LABEL_COLOR = "#C9C9D2"

    /** Warna judul di poster (= token textPrimary). */
    const val TITLE_COLOR = "#FAFAF8"

    data class Rgb(val r: Int, val g: Int, val b: Int)

    data class PosterSpec(
        val title: String,
        val genre: String,
        val year: Int,
        val seed: Long,
        val paletteTop: String,
        val paletteBottom: String,
        /** Tinta motif: palet atas dicerahkan 30%. */
        val tint: Rgb,
        /** Sudut motif 0..3 (urutan sama dengan posters.js). */
        val corner: Int,
        /** Pusat cincin sebagai fraksi lebar/tinggi poster (bisa di luar bingkai). */
        val centerXFraction: Float,
        val centerYFraction: Float,
        /** Rotasi motif dalam derajat. */
        val rotationDeg: Int,
        /** Judul kapital yang ditumpuk, maks ~11 huruf per baris. */
        val titleLines: List<String>,
        /** Label di atas judul, mis. "MISTERI · 2026". */
        val genreYearLabel: String,
    )

    /**
     * FNV-1a 32-bit persis posters.js: iterasi unit UTF-16, perkalian imul
     * (overflow Int Kotlin = semantik yang sama), hasil Math.abs.
     */
    fun fnv1a(title: String): Long {
        var h: Int = (2166136261u).toInt()
        for (c in title) {
            h = h xor c.code
            h *= 16777619
        }
        return abs(h.toLong())
    }

    /** Penumpukan judul persis posters.js `lines()`: kata baru bila baris > 11 huruf. */
    fun stackLines(title: String): List<String> {
        val words = title.uppercase().split(' ')
        val out = mutableListOf<String>()
        var cur = ""
        for (word in words) {
            if ("$cur $word".trim().length > 11 && cur.isNotEmpty()) {
                out += cur
                cur = word
            } else {
                cur = "$cur $word".trim()
            }
        }
        if (cur.isNotEmpty()) out += cur
        return out
    }

    /** lighten() posters.js: tiap kanal menuju 255 sebesar faktor f; Math.round = floor(x+0.5). */
    fun lighten(hex: String, factor: Double): Rgb {
        val n = hex.removePrefix("#").toInt(16)
        fun m(v: Int): Int = floor(v + (255 - v) * factor + 0.5).toInt()
        return Rgb(m(n shr 16 and 255), m(n shr 8 and 255), m(n and 255))
    }

    fun spec(title: String, genre: String, year: Int): PosterSpec {
        val seed = fnv1a(title)
        val palette = genrePalettes[genre] ?: genrePalettes.getValue(DEFAULT_GENRE)
        val corner = (seed % 4).toInt()
        // Tabel pusat sudut persis posters.js.
        val cx = floatArrayOf(1.02f, -0.02f, 1.02f, -0.02f)[corner]
        val cy = floatArrayOf(-0.02f, -0.02f, 1.02f, 1.02f)[corner]
        return PosterSpec(
            title = title,
            genre = genre,
            year = year,
            seed = seed,
            paletteTop = palette.first,
            paletteBottom = palette.second,
            tint = lighten(palette.first, 0.30),
            corner = corner,
            centerXFraction = cx,
            centerYFraction = cy,
            rotationDeg = (seed % 70).toInt() - 35,
            titleLines = stackLines(title),
            genreYearLabel = "$genre · $year".uppercase(),
        )
    }
}

/** Judul contoh HANYA untuk membuktikan render Poster Mesin di WP0 — bukan katalog. */
object DemoTitles {
    val samples: List<Triple<String, String, Int>> = listOf(
        Triple("Kota Tanpa Pagi", "Misteri", 2026),
        Triple("Senja di Pelabuhan", "Drama", 2025),
        Triple("Robot Terakhir", "Sci-Fi", 2026),
    )
}
