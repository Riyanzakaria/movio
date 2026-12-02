package id.movio.app.data

/**
 * Saringan judul non-konten di lapisan gabungan (keluarga temuan HP-4).
 *
 * Sebagian plugin mengurai halaman situs apa adanya, sehingga label
 * navigasi situs ikut terbit sebagai "judul": kartu "Kategori" dari
 * pencarian ngawur dan "film" berjudul "Login Diperlukan" adalah dua
 * temuan nyatanya. Label semacam itu bukan tontonan — ia tidak punya
 * target putar yang sah — jadi dibuang di satu gerbang ini sebelum
 * masuk kolam section atau hasil pencarian mana pun, untuk semua
 * provider sekaligus.
 *
 * Daftar tolak hanya tumbuh dari temuan nyata di bangku/HP, bukan
 * tebakan umum: pencocokannya persis sesudah normalisasi (huruf kecil,
 * spasi dilipat, tanda titik dua di ujung dibuang), jadi judul asli
 * yang sekadar mengandung kata yang sama tetap lolos.
 */
object ContentFilter {

    private val rejectedTitles = setOf(
        "kategori",
        "login diperlukan",
        "beranda",
        "daftar isi",
    )

    fun normalizeTitle(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ").trimEnd(':', '：')

    /** Judul ini label chrome situs yang sudah terbukti bukan konten. */
    fun isRejectedTitle(name: String): Boolean =
        normalizeTitle(name) in rejectedTitles

    /**
     * Layak naik jadi kartu: judul terisi, punya alamat target, bukan
     * label chrome, dan bukan nama provider/situs itu sendiri.
     */
    fun isContentTitle(name: String, url: String, providerName: String): Boolean {
        if (name.isBlank() || url.isBlank()) return false
        if (isRejectedTitle(name)) return false
        if (normalizeTitle(name) == normalizeTitle(providerName)) return false
        return true
    }
}
