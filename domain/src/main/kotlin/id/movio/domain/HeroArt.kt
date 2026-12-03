package id.movio.domain

/** Jenis karya seni yang akhirnya mengisi slot hero Beranda. */
enum class HeroArtKind {
    /** Backdrop lanskap tajam dari TMDB. */
    BACKDROP,

    /** Poster karya itu sendiri, dipotong memenuhi slot (crop-to-fill). */
    POSTER,

    /** Poster Mesin prosedural, digambar memenuhi slot. */
    MACHINE,
}

/**
 * Pilihan seni hero: jenisnya dan URL yang dimuat untuk jenis itu.
 * Untuk [HeroArtKind.MACHINE] URL selalu null karena seninya digambar
 * di perangkat, bukan diunduh.
 */
data class HeroArtChoice(
    val kind: HeroArtKind,
    val url: String?,
)

/**
 * Rantai jatuh-balik seni hero Beranda sebagai fungsi murni.
 *
 * Setiap slide hero memakai satu bahasa perlakuan yang sama — seni
 * memenuhi seluruh slot tepi-ke-tepi — jadi rantai ini hanya memilih
 * SUMBER seni terbaik yang tersedia, tidak pernah memilih bingkai atau
 * kartu yang berbeda:
 *
 * 1. Backdrop TMDB lanskap yang tajam (lebar minimal
 *    [MIN_SHARP_BACKDROP_WIDTH_PX] piksel dan tidak lebih tinggi dari
 *    lebarnya).
 * 2. Poster karya itu sendiri, apa pun rasio aslinya, dipotong
 *    memenuhi slot.
 * 3. Poster Mesin prosedural yang digambar memenuhi slot.
 *
 * Kegagalan di satu tingkat (URL kosong, ukuran backdrop tidak layak,
 * atau unduhan gagal setelah percobaan ulang) selalu turun senyap ke
 * tingkat berikutnya; tingkat terakhir tidak bisa gagal karena digambar
 * lokal, jadi slot hero tidak pernah kosong atau hitam.
 */
object HeroArtResolver {

    /** Lebar minimum backdrop agar layak tampil tajam memenuhi slot hero. */
    const val MIN_SHARP_BACKDROP_WIDTH_PX = 640

    /** Benar bila ukuran piksel ini adalah lanskap yang cukup tajam untuk slot hero. */
    fun isSharpLandscape(widthPx: Int, heightPx: Int): Boolean =
        widthPx >= MIN_SHARP_BACKDROP_WIDTH_PX && widthPx >= heightPx

    /**
     * Pilihan awal sebelum ada gambar yang terunduh: backdrop bila
     * URL-nya ada (kelayakannya dipastikan lagi lewat [onBackdropMeasured]
     * begitu ukurannya diketahui), selain itu poster, selain itu Poster
     * Mesin. URL kosong atau hanya spasi dianggap tidak ada.
     */
    fun initialChoice(backdropUrl: String?, posterUrl: String?): HeroArtChoice {
        val backdrop = backdropUrl?.takeIf { it.isNotBlank() }
        val poster = posterUrl?.takeIf { it.isNotBlank() }
        return when {
            backdrop != null -> HeroArtChoice(HeroArtKind.BACKDROP, backdrop)
            poster != null -> HeroArtChoice(HeroArtKind.POSTER, poster)
            else -> HeroArtChoice(HeroArtKind.MACHINE, null)
        }
    }

    /**
     * Terapkan ukuran piksel backdrop yang baru terunduh. Backdrop yang
     * ternyata potret atau di bawah ambang ketajaman turun ke poster
     * (atau Poster Mesin bila poster pun tidak ada); backdrop yang layak
     * dipertahankan apa adanya.
     */
    fun onBackdropMeasured(
        choice: HeroArtChoice,
        widthPx: Int,
        heightPx: Int,
        posterUrl: String?,
    ): HeroArtChoice {
        if (choice.kind != HeroArtKind.BACKDROP) return choice
        if (isSharpLandscape(widthPx, heightPx)) return choice
        return posterChoice(posterUrl)
    }

    /**
     * Terapkan kegagalan unduhan pada tingkat yang sedang aktif:
     * backdrop yang gagal turun ke poster, poster yang gagal turun ke
     * Poster Mesin, dan Poster Mesin sendiri tidak punya tingkat di
     * bawahnya sehingga dipertahankan.
     */
    fun onLoadFailed(choice: HeroArtChoice, posterUrl: String?): HeroArtChoice =
        when (choice.kind) {
            HeroArtKind.BACKDROP -> posterChoice(posterUrl)
            HeroArtKind.POSTER, HeroArtKind.MACHINE -> HeroArtChoice(HeroArtKind.MACHINE, null)
        }

    private fun posterChoice(posterUrl: String?): HeroArtChoice {
        val poster = posterUrl?.takeIf { it.isNotBlank() }
        return if (poster != null) {
            HeroArtChoice(HeroArtKind.POSTER, poster)
        } else {
            HeroArtChoice(HeroArtKind.MACHINE, null)
        }
    }
}
