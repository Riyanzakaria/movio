package id.movio.app.bench

import android.content.Context
import android.util.Log
import id.movio.app.data.HttpCompanionClient
import id.movio.app.runtime.RuntimePrefs
import id.movio.app.runtime.RuntimeState
import id.movio.app.runtime.RuntimeStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pengisi registri untuk varian bangku uji. Berkas provider bukti yang
 * terbundel sebagai aset diimpor lewat klien runtime yang sama seperti
 * pemakaian biasa, hanya sesudah runtime melaporkan tersambung dan hanya
 * untuk provider yang belum terdaftar — jadi membuka ulang aplikasi tidak
 * menggandakan apa pun, dan gagalnya satu provider tidak menghalangi yang
 * lain. Kelas ini hanya ada di source set bench; varian bawaan tidak
 * memuatnya dan tidak memuat asetnya.
 *
 * Pengisian bisa dipanggil berulang: registri hidup di memori proses
 * pembantu, jadi proses yang lahir kembali di tengah sesi membawanya
 * kosong dan perlu diisi ulang persis seperti buka pertama. Penjaga
 * in-flight memastikan dua panggilan yang berdekatan tidak mengimpor
 * dua kali bersamaan; idempotensi per provider menahan sisanya.
 */
object BenchSeed {
    private const val TAG = "MovioBenchSeed"
    private const val ASSET_DIR = "providers"
    private val ASSET_FILES = listOf("Dubbindo.cs3", "Samehadaku.cs3", "Otakudesu.cs3", "Anichin.cs3", "Kuramanime.cs3")

    @Volatile private var running = false

    @JvmStatic
    fun ensure(context: Context) {
        synchronized(this) {
            if (running) return
            running = true
        }
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                seed(appContext)
            } finally {
                synchronized(BenchSeed) { running = false }
            }
        }
    }

    private suspend fun seed(context: Context) {
        // Ikatan proses runtime saat start dingin belum tentu selesai ketika
        // aplikasi dibuka; tunggu sampai statusnya tersambung, jangan menyerah
        // pada percobaan pertama.
        var state: RuntimeState? = null
        for (attempt in 1..60) {
            state = RuntimeStatus.fetch(context)
            if (state is RuntimeState.Connected) break
            delay(2_000)
        }
        val connected = state as? RuntimeState.Connected
        if (connected == null) {
            Log.w(TAG, "Runtime tidak tersambung; impor aset bangku dilewati.")
            return
        }
        val token = context.getSharedPreferences(RuntimePrefs.FILE, Context.MODE_PRIVATE)
            .getString(RuntimePrefs.KEY_TOKEN, null)
        if (token == null) {
            Log.w(TAG, "Token runtime belum ada; impor aset bangku dilewati.")
            return
        }
        val client = HttpCompanionClient(token)
        // Impor bangku juga dicatat ke registry permanen (jalur yang sama
        // seperti impor produk) supaya pemulihan registry berlaku untuknya.
        val registry = id.movio.app.data.RegistryRepository(
            id.movio.app.data.LibraryDatabase.registryStore(context),
            client,
        )
        for (file in ASSET_FILES) {
            try {
                // Nama provider hasil impor sama dengan nama berkasnya;
                // yang sudah terdaftar dilewati supaya impor idempoten.
                val already = client.providersInfo().any { file.startsWith(it.name) }
                if (already) continue
                val bytes = context.assets.open("$ASSET_DIR/$file").use { it.readBytes() }
                val report = registry.importAndRecord(file, bytes, null, "file")
                Log.i(TAG, "Provider aset $file terimpor: ok=${report.ok} ${report.providerIds}.")
            } catch (e: Exception) {
                // Satu provider yang gagal tidak menjatuhkan sisanya; keadaan
                // registri sesudahnya tetap yang dilaporkan layar Provider.
                Log.w(TAG, "Impor aset $file gagal: ${e.message}")
            }
        }
    }
}
