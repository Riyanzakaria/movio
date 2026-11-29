package id.movio.app.runtime

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import id.streamingmodular.companion.CompanionService
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Penjaga kesehatan runtime di sisi aplikasi.
 *
 * Dibuat untuk menutup celah siklus hidup: pemeriksaan runtime dulu hanya
 * terjadi sekali, saat proses aplikasi dibuat. Bila runtime terganggu di
 * tengah sesi — proses pembantunya dibunuh sistem saat aplikasi di latar
 * belakang, layanannya lahir kembali dengan keadaan kosong — tidak ada
 * satu pun jalur di dalam aplikasi yang menyadarinya, jadi katalog dan
 * provider hilang sampai aplikasi ditutup paksa.
 *
 * Logikanya: setiap kali aplikasi dibuka, kembali ke depan, atau pengguna
 * mengetuk Coba lagi, [ensure] memastikan tiga hal secara berurutan —
 * layanan runtime berjalan dengan token yang benar, runtime menjawab
 * tersambung, dan (pada varian bangku uji) registri yang kosong diisi
 * ulang. Hasilnya diterbitkan lewat [recoveredTick] hanya bila keadaan
 * benar-benar berubah, supaya layar yang sedang sehat tidak berkedip
 * memuat ulang pada setiap kembali biasa.
 */
object RuntimeRecovery {
    private val _recoveredTick = MutableStateFlow(0)

    /** Naik setiap kali [ensure] memulihkan keadaan yang sebelumnya rusak. */
    val recoveredTick: StateFlow<Int> = _recoveredTick.asStateFlow()

    private val gate = Mutex()

    /**
     * Pengisi registri varian bangku uji, dipasang oleh MainActivity lewat
     * refleksi karena kelasnya hanya ada di source set bench. Varian bawaan
     * membiarkannya null dan langkah impor ulang dilewati seluruhnya.
     */
    @Volatile
    var seedTrigger: ((Context) -> Unit)? = null

    /**
     * Token runtime adalah milik bersama aplikasi dan layanannya: acak per
     * pemasangan, disimpan privat, dan build debug boleh menimpanya lewat
     * extra intent "token" untuk keperluan pengujian. Menyelesaikan token
     * selalu menulisnya kembali ke tempat yang sama, jadi layanan yang
     * lahir kembali di luar jalur activity tetap membaca token yang sama.
     */
    fun resolveToken(context: Context, intent: Intent?): String {
        val prefs = context.getSharedPreferences(RuntimePrefs.FILE, Context.MODE_PRIVATE)
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val fromIntent = if (debuggable) intent?.getStringExtra("token") else null
        val token = fromIntent
            ?: prefs.getString(RuntimePrefs.KEY_TOKEN, null)
            ?: UUID.randomUUID().toString()
        prefs.edit().putString(RuntimePrefs.KEY_TOKEN, token).apply()
        return token
    }

    /** Memulai layanan runtime dengan token yang benar; aman dipanggil berulang. */
    fun startRuntimeService(context: Context, intent: Intent? = null) {
        val token = resolveToken(context, intent)
        context.startService(
            Intent(context, CompanionService::class.java).putExtra("token", token),
        )
    }

    /**
     * Memeriksa dan memulihkan runtime. Mengembalikan true bila keadaan
     * berubah dari rusak menjadi tersambung, atau bila pengisi registri
     * bangku ditembakkan untuk registri yang kosong. Panggilan yang datang
     * bersamaan mengantre — pemeriksaan kedua berjalan sesudah yang
     * pertama selesai dan biasanya langsung sehat.
     */
    suspend fun ensure(context: Context): Boolean = gate.withLock {
        val app = context.applicationContext
        val before = withContext(Dispatchers.IO) { RuntimeStatus.fetch(app) }
        startRuntimeService(app)
        var after: RuntimeState = before
        if (after !is RuntimeState.Connected) {
            for (attempt in 1..10) {
                delay(2_000)
                after = withContext(Dispatchers.IO) { RuntimeStatus.fetch(app) }
                if (after is RuntimeState.Connected) break
            }
        }
        var recovered = before !is RuntimeState.Connected && after is RuntimeState.Connected
        val connected = after as? RuntimeState.Connected
        val trigger = seedTrigger
        if (connected != null && trigger != null && connected.providerNames.isEmpty()) {
            // Registri hidup di memori proses pembantu; proses yang lahir
            // kembali membawanya kosong. Tembakkan pengisi ulang, lalu
            // tunggu isinya muncul sebelum menyatakan pemulihan selesai.
            trigger(app)
            recovered = true
            for (attempt in 1..15) {
                delay(2_000)
                val s = withContext(Dispatchers.IO) { RuntimeStatus.fetch(app) }
                if (s is RuntimeState.Connected && s.providerNames.isNotEmpty()) break
            }
        }
        if (recovered) _recoveredTick.value += 1
        recovered
    }
}
