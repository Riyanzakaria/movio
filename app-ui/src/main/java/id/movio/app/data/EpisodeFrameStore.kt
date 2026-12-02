package id.movio.app.data

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.SurfaceView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.coroutines.resume

/**
 * Penyimpan bingkai lokal hasil tangkapan [PixelCopy] dari video yang pernah ditonton.
 * Lapis ke-2 pada rantai 5 lapis sampul episode setelah TMDB still.
 */
object EpisodeFrameStore {

    private const val DIR_NAME = "episode_frames"
    private const val MAX_FILES = 300
    private const val CAPTURE_WIDTH = 320
    private const val CAPTURE_HEIGHT = 180

    private val captureThread by lazy {
        HandlerThread("movio-frame-capture").apply { start() }
    }
    private val captureHandler by lazy { Handler(captureThread.looper) }

    fun framePathFor(
        context: Context,
        titleKey: String,
        episodeNumber: Int?,
        episodeIndex: Int,
    ): String? {
        val dir = File(context.applicationContext.cacheDir, DIR_NAME)
        val primary = File(dir, fileName(titleKey, episodeNumber, episodeIndex))
        if (primary.exists() && primary.length() > 0L) return primary.absolutePath
        if (episodeNumber != null) {
            val byIndex = File(dir, fileName(titleKey, null, episodeIndex))
            if (byIndex.exists() && byIndex.length() > 0L) return byIndex.absolutePath
        }
        return null
    }

    suspend fun captureFromSurface(
        context: Context,
        surfaceView: SurfaceView?,
        titleKey: String,
        episodeNumber: Int?,
        episodeIndex: Int,
    ): String? {
        val surface = surfaceView ?: return null
        if (!surface.holder.surface.isValid || surface.width <= 0 || surface.height <= 0) return null

        val bitmap = Bitmap.createBitmap(CAPTURE_WIDTH, CAPTURE_HEIGHT, Bitmap.Config.ARGB_8888)
        val copied = withTimeoutOrNull(2_000L) {
            suspendCancellableCoroutine { cont ->
                try {
                    PixelCopy.request(
                        surface,
                        bitmap,
                        { result ->
                            if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS)
                        },
                        captureHandler,
                    )
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resume(false)
                }
            }
        } ?: false

        if (!copied) {
            bitmap.recycle()
            return null
        }

        return withContext(Dispatchers.IO) {
            try {
                val dir = File(context.applicationContext.cacheDir, DIR_NAME)
                if (!dir.exists()) dir.mkdirs()
                val target = File(dir, fileName(titleKey, episodeNumber, episodeIndex))
                val tmp = File.createTempFile("epf_", ".tmp", dir)
                val format = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                FileOutputStream(tmp).use { out ->
                    bitmap.compress(format, 78, out)
                }
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                trimOverflow(dir)
                target.absolutePath
            } catch (_: Throwable) {
                null
            } finally {
                bitmap.recycle()
            }
        }
    }

    fun cacheSizeBytes(context: Context): Long {
        val dir = File(context.applicationContext.cacheDir, DIR_NAME)
        if (!dir.exists()) return 0L
        return dir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun clearAll(context: Context) {
        runCatching {
            val dir = File(context.applicationContext.cacheDir, DIR_NAME)
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    private fun trimOverflow(dir: File) {
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".webp") } ?: return
        if (files.size <= MAX_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_FILES)
            .forEach { runCatching { it.delete() } }
    }

    private fun fileName(titleKey: String, episodeNumber: Int?, episodeIndex: Int): String {
        val hash = sha256Short(titleKey)
        val epPart = if (episodeNumber != null) "n$episodeNumber" else "i$episodeIndex"
        return "ep_${hash}_$epPart.webp"
    }

    private fun sha256Short(text: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }
}
