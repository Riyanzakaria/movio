package id.movio.app.data

import android.content.Context
import id.movio.domain.HomeAssembler
import id.movio.domain.HomeRailData
import org.json.JSONArray
import java.io.File

/**
 * Penyimpan snapshot kunci katalog lintas sesi untuk menentukan rail
 * "Baru Ditambahkan" secara jujur: sesi pertama tanpa pembanding tidak
 * pernah melabeli semua isi katalog sebagai baru; sesi berikutnya
 * membandingkan dengan snapshot terakhir yang tersimpan di disk.
 */
object CatalogSnapshotStore {
    private const val FILE_NAME = "catalog_snapshot.json"
    private const val MAX_SNAPSHOT_KEYS = 2_000

    data class SnapshotDiff(
        val hasPreviousSnapshot: Boolean,
        val firstSeenKeys: Set<String>,
    )

    private val sessionLock = Any()
    private var cachedSessionDiff: SnapshotDiff? = null

    /**
     * Hitung judul baru terhadap snapshot sesi sebelumnya sekali per sesi katalog
     * segar, lalu perbarui berkas snapshot secara atomik.
     */
    fun evaluateAndRecord(context: Context, rails: List<HomeRailData>): SnapshotDiff {
        val currentKeys = HomeAssembler.extractSnapshotKeys(rails)
        if (currentKeys.isEmpty()) return SnapshotDiff(hasPreviousSnapshot = false, firstSeenKeys = emptySet())

        synchronized(sessionLock) {
            cachedSessionDiff?.let { return it }

            val file = File(context.applicationContext.filesDir, FILE_NAME)
            val previousKeys = readKeys(file)
            val hasPrev = previousKeys.isNotEmpty()
            val newlyAdded = if (hasPrev) {
                currentKeys.filterTo(LinkedHashSet()) { it !in previousKeys }
            } else {
                emptySet()
            }

            // Simpan gabungan kunci lama + baru (terbatas agar ukuran file stabil).
            val merged = (currentKeys + previousKeys).take(MAX_SNAPSHOT_KEYS)
            writeKeysAtomically(file, merged)

            val diff = SnapshotDiff(hasPreviousSnapshot = hasPrev, firstSeenKeys = newlyAdded)
            cachedSessionDiff = diff
            return diff
        }
    }

    /** Reset diff sesi saat pengguna menyegarkan katalog secara manual. */
    fun resetSessionCache() {
        synchronized(sessionLock) {
            cachedSessionDiff = null
        }
    }

    private fun readKeys(file: File): Set<String> {
        if (!file.exists()) return emptySet()
        return runCatching {
            val arr = JSONArray(file.readText())
            LinkedHashSet<String>(arr.length()).apply {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun writeKeysAtomically(file: File, keys: Collection<String>) {
        runCatching {
            val dir = file.parentFile ?: return
            if (!dir.exists()) dir.mkdirs()
            val arr = JSONArray().apply { keys.forEach { put(it) } }
            val tmp = File.createTempFile("snap_", ".tmp", dir)
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }
}
