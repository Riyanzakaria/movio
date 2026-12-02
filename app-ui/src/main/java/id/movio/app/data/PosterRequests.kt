package id.movio.app.data

import android.content.Context
import coil3.request.ImageRequest
import java.net.URI
import okhttp3.Interceptor

/**
 * Permintaan gambar sampul yang sopan ke server gambar sumber.
 *
 * Sebagian server gambar hanya melayani berkasnya untuk halaman
 * situsnya sendiri dan menolak permintaan tanpa Referer (balasan
 * 403) — dari sisi aplikasi itu terbaca sebagai "sampul tidak ada",
 * padahal alamatnya benar. Permintaan di sini selalu menyertakan
 * Referer asal situs yang menerbitkan alamat gambar itu (persis
 * seperti peramban yang membuka halaman sumbernya) dan User-Agent
 * peramban, agar sampul yang memang tersedia benar-benar termuat.
 * Server yang tidak peduli header tidak terpengaruh oleh keduanya.
 */
object PosterRequests {
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0 Mobile Safari/537.36"

    /** Referer asal untuk sebuah alamat gambar: skema + host (+ port). */
    fun refererFor(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val scheme = uri.scheme ?: return null
        val host = uri.host ?: return null
        val port = if (uri.port > 0) ":${uri.port}" else ""
        return "$scheme://$host$port/"
    }

    private val SIZE_SUFFIX = Regex("""-\d{2,4}x\d{2,4}(\.(?:jpe?g|png|webp))$""", RegexOption.IGNORE_CASE)

    /**
     * Alamat varian terbesar dari pola penamaan berkas gambar yang
     * umum di situs sumber: berkas turunan berukuran kecil membawa
     * sufiks "-<lebar>x<tinggi>" sebelum ekstensi, dan berkas aslinya
     * adalah alamat yang sama tanpa sufiks itu. Mengembalikan null
     * bila alamatnya tidak berpola demikian. Pemanggil wajib jatuh
     * kembali ke alamat asal bila varian ini gagal dimuat — tidak
     * semua situs menyimpan berkas aslinya.
     */
    fun upgradedUrl(url: String): String? {
        val match = SIZE_SUFFIX.find(url) ?: return null
        return url.substring(0, match.range.first) + match.groupValues[1] + url.substring(match.range.last + 1)
    }

    fun builder(context: Context, url: String): ImageRequest.Builder =
        ImageRequest.Builder(context).data(url)

    /**
     * Penyela jaringan pemuat gambar: menyisipkan User-Agent peramban
     * dan Referer asal alamat yang diminta pada setiap permintaan
     * yang belum membawanya. Dipasang pada klien pemuat gambar
     * aplikasi; lihat catatan kelas ini untuk alasannya.
     */
    val headerInterceptor = Interceptor { chain ->
        val original = chain.request()
        val builder = original.newBuilder()
        if (original.header("User-Agent") == null) {
            builder.header("User-Agent", USER_AGENT)
        }
        if (original.header("Referer") == null) {
            refererFor(original.url.toString())?.let { builder.header("Referer", it) }
        }
        chain.proceed(builder.build())
    }
}
