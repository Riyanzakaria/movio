package id.movio.app.data

import android.content.Context
import android.graphics.Bitmap
import coil3.BitmapImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware

/**
 * Ambil bitmap poster lewat pemuat gambar yang sama dengan yang menggambar
 * poster di layar (Coil), untuk kebutuhan di luar gambar itu sendiri —
 * saat ini: mengekstrak rona ambient pemutar dari poster judul yang diputar.
 * Kegagalan apa pun menghasilkan null; pemanggil memakai warna cadangannya.
 */
object PosterArt {
    suspend fun loadBitmap(context: Context, url: String): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(url)
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request)
        return (result as? SuccessResult)?.let { (it.image as? BitmapImage)?.bitmap }
    }
}
