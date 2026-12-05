package id.movio.app

import android.app.Application
import coil3.ImageLoader
import id.movio.app.data.IncidentLog
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Titik masuk aplikasi. Dua tugasnya: memasang pencatat log insiden
 * lokal sedini mungkin, dan memberi pemuat gambar batas waktu yang
 * jujur untuk jaringan sumber di lapangan.
 *
 * Sebagian sampul tidak dihosting langsung oleh provider — Dubbindo,
 * misalnya, mengalihkan gambarnya ke layanan transkode yang saat
 * dingin butuh beberapa detik sebelum byte pertama turun, dan di
 * jaringan seluler rantai itu mudah melewati batas baca bawaan
 * OkHttp (10 detik). Bila itu terjadi, muatan dinyatakan gagal dan
 * sampul tidak pernah datang. Batas di sini memberi rantai lambat
 * ruang yang wajar tanpa mengubah perilaku lain pemuat.
 */
class MovioApplication : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        // Log insiden lokal dipasang sedini mungkin di setiap proses:
        // crash tercatat sebelum penangan bawaan menghentikan aplikasi.
        IncidentLog.installCrashHandler(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            // Sebagian server gambar menolak permintaan tanpa Referer
            // asal situsnya; penyela ini membawakan header itu untuk
            // setiap permintaan gambar (lihat PosterRequests).
            .addInterceptor(id.movio.app.data.PosterRequests.headerInterceptor)
            .build()
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { client }))
            }
            .build()
    }
}
