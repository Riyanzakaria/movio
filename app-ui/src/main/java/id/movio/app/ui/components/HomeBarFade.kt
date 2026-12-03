package id.movio.app.ui.components

import androidx.compose.ui.graphics.Color

/**
 * Logika pudar latar bar atas Beranda, sebagai fungsi murni supaya bisa
 * diuji tanpa perangkat.
 *
 * Bar atas Beranda (header + bar chip) adalah satu permukaan navigasi yang
 * menyatu dengan gulir: di puncak daftar latarnya transparan penuh di atas
 * seni hero, lalu menguat bertahap mengikuti seberapa jauh hero sudah
 * tergulir, sampai padat utuh begitu gulir mencapai ambang. Tidak ada lagi
 * pertukaran warna seketika di tengah gulir.
 */
object HomeBarFade {

    /**
     * Alpha latar bar atas (0f = transparan penuh, 1f = padat utuh) untuk
     * posisi gulir daftar Beranda saat ini.
     *
     * [firstVisibleItemIndex] dan [firstVisibleItemScrollOffsetPx] berasal
     * dari LazyListState Beranda; item pertama adalah panggung hero, jadi
     * selama indeksnya masih 0 fraksi gulir adalah offset dibagi
     * [thresholdPx]. Begitu item pertama sudah lewat, bar selalu padat.
     * Ambang yang tidak positif diperlakukan sebagai "langsung padat"
     * supaya tidak pernah membagi dengan nol.
     */
    fun alpha(
        firstVisibleItemIndex: Int,
        firstVisibleItemScrollOffsetPx: Int,
        thresholdPx: Float,
    ): Float {
        if (thresholdPx <= 0f) return 1f
        if (firstVisibleItemIndex > 0) return 1f
        if (firstVisibleItemScrollOffsetPx <= 0) return 0f
        return (firstVisibleItemScrollOffsetPx / thresholdPx).coerceIn(0f, 1f)
    }

    /**
     * Warna garis pemisah di tepi bawah bar atas untuk alpha bar [barAlpha].
     *
     * Alpha token garis harus DIKALIKAN dengan alpha bar. `Color.copy`
     * dengan argumen alpha MENGGANTI kanal alpha, bukan mengalikannya —
     * memanggilnya langsung dengan alpha bar akan mengubah garis rambut
     * ±8% menjadi putih padat begitu bar mencapai padat penuh, dan dua
     * kali lebih terang dari seharusnya di tengah gulir.
     */
    fun dividerColor(line: Color, barAlpha: Float): Color =
        line.copy(alpha = line.alpha * barAlpha.coerceIn(0f, 1f))
}
