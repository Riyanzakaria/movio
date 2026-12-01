package id.movio.domain

/**
 * Tingkat penyegaran katalog saat layar tujuan ditampilkan lagi.
 *
 * Dibuat untuk apa: menghentikan muat ulang penuh setiap kali pengguna
 * kembali ke tab yang sudah pernah dimuat. Logikanya bagaimana: keadaan
 * yang sudah ada dinilai dari dua hal saja — apakah ada isi yang layak
 * ditampilkan, dan berapa umur isi itu. Isi yang masih segar ditampilkan
 * apa adanya tanpa satu pun panggilan baru; isi yang basi ditampilkan
 * seketika lalu disegarkan di latar tanpa mengosongkannya; muatan penuh
 * dengan keadaan memuat hanya untuk layar yang belum punya apa-apa atau
 * yang diminta tegas oleh pengguna. Hasil yang dilayaninya apa: berpindah
 * tab terasa seperti berpindah ruangan di aplikasi yang sama, bukan
 * membuka aplikasi dari awal setiap kali.
 */
enum class RefreshTier {
    /** Tampilkan keadaan tersimpan apa adanya; nol panggilan baru. */
    CACHE_ONLY,

    /** Tampilkan keadaan tersimpan seketika, segarkan di latar tanpa mengosongkan isi. */
    SOFT,

    /** Keadaan memuat penuh, lalu muat ulang dari sumber. */
    HARD,
}

object RefreshPolicy {
    /**
     * Umur isi Beranda yang masih dianggap segar. Sesudah lewat, kembali
     * ke Beranda tetap menampilkan isi lama seketika (SOFT), hanya saja
     * penyegaran latar ikut berjalan.
     */
    const val FRESHNESS_WINDOW_MS = 5 * 60 * 1000L

    /**
     * Keputusan saat layar ditampilkan lagi. [hasContent] berarti layar
     * punya keadaan berhasil (berisi atau kosong yang sah); keadaan
     * gagal atau belum pernah dimuat selalu HARD karena tidak ada yang
     * layak ditampilkan. [ageMs] adalah umur isi sejak muatan sukses
     * terakhir; nilai negatif (jam mundur) diperlakukan sebagai segar.
     */
    fun onScreenReturn(hasContent: Boolean, ageMs: Long): RefreshTier {
        if (!hasContent) return RefreshTier.HARD
        return if (ageMs <= FRESHNESS_WINDOW_MS) RefreshTier.CACHE_ONLY else RefreshTier.SOFT
    }

    /**
     * Keputusan saat runtime baru saja pulih: layar yang sudah berisi
     * cukup disegarkan di latar; layar yang kosong atau gagal harus
     * dimuat penuh supaya pengguna melihat katalog yang sembuh.
     */
    fun onRecovered(hasContent: Boolean): RefreshTier =
        if (hasContent) RefreshTier.SOFT else RefreshTier.HARD
}
