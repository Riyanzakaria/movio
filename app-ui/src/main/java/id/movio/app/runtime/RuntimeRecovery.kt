package id.movio.app.runtime

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import id.streamingmodular.companion.CompanionService
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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
 *
 * Pemicu itu saja terbukti tidak cukup: runtime juga bisa memburuk saat
 * aplikasi sedang aktif di depan — proses pembantu mati di tengah sesi
 * tanpa satu pun momen buka/kembali/Coba-lagi terjadi, dan tidak ada yang
 * memulihkan sampai pengguna menutup paksa aplikasi. Karena itu [ensure]
 * kini juga dipicu oleh dua jalur lain: kegagalan muatan katalog lewat
 * [requestRecovery], dan pemeriksaan kesehatan berkala selama aplikasi
 * berada di depan lewat [foregroundWatch]. Kematian proses memang tidak
 * bisa dicegah di Android; yang dirancang di sini adalah aplikasi yang
 * selalu menyadarinya dan membangun ulang keadaannya sendiri.
 */
object RuntimeRecovery {
    private val _recoveredTick = MutableStateFlow(0)

    /** Naik setiap kali [ensure] atau bootstrap selesai memulihkan/memasang provider baru. */
    val recoveredTick: StateFlow<Int> = _recoveredTick.asStateFlow()

    fun notifyBootstrapSettled(installedNonEmpty: Boolean) {
        if (installedNonEmpty) {
            registryFillerPresent = true
        }
        registryRestoreSettled = true
        _recoveredTick.value += 1
    }

    private val gate = Mutex()

    /** Ruang lingkup pemulihan yang dipicu dari kegagalan muatan. */
    private val recoveryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Meminta pemulihan dari jalur mana pun yang baru saja gagal memakai
     * runtime (muatan katalog, pencarian, detail). Tidak memblokir pemanggil;
     * [ensure] sendiri mengantre lewat gerbang yang sama, jadi permintaan
     * yang datang bersamaan tidak menumpuk menjadi pemeriksaan ganda yang
     * berebut.
     */
    fun requestRecovery(context: Context) {
        val app = context.applicationContext
        recoveryScope.launch { ensure(app) }
    }

    /**
     * Satu putaran pemeriksaan kesehatan saat aplikasi di depan. Murah
     * bila sehat (satu pembacaan status); memicu [ensure] hanya bila
     * keputusan [foregroundWatchNeedsRecovery] menyatakan keadaan rusak.
     */
    suspend fun foregroundWatch(context: Context) {
        val app = context.applicationContext
        val state = withContext(Dispatchers.IO) { RuntimeStatus.fetch(app) }
        val fillable = seedTrigger != null ||
            (registryHasContent?.invoke(app) == true)
        if (foregroundWatchNeedsRecovery(state, fillable)) {
            ensure(app)
        }
    }

    /**
     * Pengisi registri varian bangku uji, dipasang oleh MainActivity lewat
     * refleksi karena kelasnya hanya ada di source set bench. Varian bawaan
     * membiarkannya null dan langkah impor ulang dilewati seluruhnya.
     */
    @Volatile
    var seedTrigger: ((Context) -> Unit)? = null

    /**
     * Pemulih registry permanen, dipasang oleh MainActivity: mengembalikan
     * provider yang tercatat permanen tetapi hilang dari runtime (proses
     * pembantu lahir kembali kosong). Mengembalikan true bila pemulihan
     * dijalankan. Berbeda dengan pengisi bangku, ini bagian dari produk —
     * ada di semua varian.
     */
    @Volatile
    var registryRestorer: (suspend (Context) -> Boolean)? = null

    /** Pemeriksa cepat "ingatan permanen punya provider aktif" untuk penjaga berkala. */
    @Volatile
    var registryHasContent: ((Context) -> Boolean)? = null

    /** Apakah varian ini punya pengisi registri yang bisa mengisi keadaan kosong. */
    val hasSeedFiller: Boolean
        get() = seedTrigger != null

    /**
     * Penanda murah "registry permanen berisi" untuk jalur kesiapan katalog
     * yang tidak memegang Context. Dinyalakan MainActivity saat mulai dan
     * oleh pemulih registry setiap kali ia membaca ingatan permanen.
     */
    @Volatile
    var registryFillerPresent: Boolean = false

    /**
     * True sesudah ingatan permanen selesai dibaca pertama kali oleh
     * proses ini — apa pun hasilnya. Sebelum titik ini, katalog yang
     * tampak kosong belum bisa dibedakan dari "pemulihan registry
     * belum jalan", jadi keadaan kosong belum boleh diterbitkan.
     */
    @Volatile
    var registryRestoreSettled: Boolean = false

    /** Ada pengisi registri apa pun (bangku atau permanen) yang bisa mengisi keadaan kosong. */
    val hasRegistryFiller: Boolean
        get() = hasSeedFiller || registryFillerPresent

    /**
     * Menunggu runtime benar-benar siap dipakai katalog: server menjawab
     * tersambung dan, pada varian berpengisi registri, registri sudah berisi.
     * Selama menunggu, pemulihan diminta berkala lewat jalur yang sama
     * dengan pemicu lain. Mengembalikan false hanya bila batas waktu habis.
     */
    suspend fun awaitReady(context: Context, timeoutMs: Long): Boolean {
        val app = context.applicationContext
        val deadline = android.os.SystemClock.elapsedRealtime() + timeoutMs
        var lastRecoveryRequest = 0L
        while (true) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now > deadline) return false
            val state = withContext(Dispatchers.IO) { RuntimeStatus.fetch(app) }
            if (runtimeReady(state, hasRegistryFiller)) return true
            if (now - lastRecoveryRequest >= 3_000L) {
                requestRecovery(app)
                lastRecoveryRequest = now
            }
            val remaining = deadline - android.os.SystemClock.elapsedRealtime()
            if (remaining <= 0L) return false
            delay(minOf(500L, remaining))
        }
    }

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
        // Registry permanen didahulukan dari pengisi bangku: provider milik
        // pengguna dipulihkan dari artefak tersimpannya lebih dulu; pengisi
        // bangku hanya berjalan bila sesudah itu registri tetap kosong.
        val restorer = registryRestorer
        if (after is RuntimeState.Connected && restorer != null) {
            val restored = runCatching { restorer(app) }.getOrDefault(false)
            if (restored) {
                recovered = true
                after = withContext(Dispatchers.IO) { RuntimeStatus.fetch(app) }
            }
        }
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

/**
 * Keputusan pemeriksaan berkala di depan, dipisah sebagai fungsi murni
 * supaya bisa diuji tanpa perangkat: runtime yang tidak tersambung selalu
 * perlu dipulihkan; registri kosong hanya keadaan rusak bila ada pengisi
 * registri (varian bangku uji) — pada varian biasa, kosong adalah keadaan
 * sah "belum ada provider" dan tidak boleh memicu pemulihan berulang.
 */
fun foregroundWatchNeedsRecovery(state: RuntimeState, seedAvailable: Boolean): Boolean =
    when (state) {
        is RuntimeState.Unreachable -> true
        is RuntimeState.Connected -> seedAvailable && state.providerNames.isEmpty()
        RuntimeState.Loading -> false
    }

/**
 * Kesiapan katalog memakai definisi yang sama di semua layar: tersambung
 * saja belum cukup pada varian berpengisi registri, karena katalog yang
 * dibaca dari registri kosong akan tampil sebagai keadaan kosong palsu.
 */
fun runtimeReady(state: RuntimeState, seedAvailable: Boolean): Boolean =
    state is RuntimeState.Connected && (!seedAvailable || state.providerNames.isNotEmpty())
