package id.movio.app

import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import id.movio.app.data.ImportCodeLaunchStore
import id.movio.app.player.FixturePlayRequest
import id.movio.app.player.PlayerSession
import id.movio.app.runtime.RuntimeRecovery
import id.movio.app.ui.theme.MovioTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        RuntimeRecovery.startRuntimeService(this, intent)
        installSeedTriggerIfPresent()
        // Registry permanen adalah bagian produk di semua varian: pasang
        // pemulih + pemeriksanya sebelum pemeriksaan kesehatan pertama.
        RuntimeRecovery.registryRestorer = { ctx ->
            id.movio.app.data.RegistryRestorer.restoreIfNeeded(ctx)
        }
        RuntimeRecovery.registryHasContent = { ctx ->
            id.movio.app.data.RegistryRestorer.hasEnabledArtifacts(ctx)
        }
        id.movio.app.data.BootstrapRunner.prepare(applicationContext)
        lifecycleScope.launch { RuntimeRecovery.ensure(applicationContext) }
        // Bootstrap daftar awal berjalan di latar sesudah runtime sehat:
        // pemasangan bersih terisi dari sumber bertanda tangan, atau dari
        // inti terbundel bila sumbernya belum terjangkau.
        lifecycleScope.launch {
            RuntimeRecovery.awaitReady(applicationContext, 60_000)
            id.movio.app.data.BootstrapRunner.runIfNeeded(applicationContext)
        }
        // Kesehatan runtime juga dijaga SELAMA aplikasi di depan: proses
        // pembantu bisa mati di tengah sesi tanpa momen buka/kembali apa
        // pun, dan tanpa penjaga ini kerusakannya menetap sampai aplikasi
        // ditutup paksa. Pemeriksaan berkala ini murah bila sehat dan
        // berhenti sendiri saat aplikasi meninggalkan depan.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    delay(20_000)
                    RuntimeRecovery.foregroundWatch(applicationContext)
                }
            }
        }
        readFixtureExtra()
        setContent {
            MovioTheme {
                MovioApp()
            }
        }
    }

    /**
     * Kembali ke depan adalah momen pemeriksaan kesehatan runtime: sistem
     * bisa saja membunuh proses pembantu selama aplikasi di latar belakang,
     * dan tanpa pemeriksaan ini kerusakannya baru ketahuan sebagai katalog
     * yang hilang. Pemeriksaan yang sehat selesai dalam satu pembacaan
     * status dan tidak mengubah apa pun di layar.
     */
    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { RuntimeRecovery.ensure(applicationContext) }
    }

    /**
     * Jalur uji pemutar pada build debug: extra "playUrl" membuka pemutar
     * langsung dengan aliran fixture (mis. berkas lokal dari server uji),
     * tanpa melewati katalog. Build rilis mengabaikan extra ini.
     */
    private fun readFixtureExtra() {
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!debuggable) return
        // Extra debug "backupCode" mengisi awal bidang tempel layar Impor
        // Kode; langkah Periksa sampai Pulihkan tetap lewat UI.
        intent?.getStringExtra("backupCode")?.let {
            ImportCodeLaunchStore.pending = it
        }
        // Extra debug "crashNow": picu berhenti mendadak terkendali supaya
        // pencatatan log insiden bisa dibuktikan ujung-ke-ujung di bangku.
        if (intent?.getStringExtra("crashNow") == "1") {
            throw RuntimeException("Berhenti terkendali untuk pembuktian log insiden")
        }
        val playUrl = intent?.getStringExtra("playUrl") ?: return
        PlayerSession.fixture = FixturePlayRequest(
            title = intent?.getStringExtra("playTitle") ?: "Fixture uji",
            url = playUrl,
            url2 = intent?.getStringExtra("playUrl2"),
            subtitleUrl = intent?.getStringExtra("subUrl"),
            subtitleLang = intent?.getStringExtra("subLang") ?: "Indonesia",
        )
    }

    // Varian bangku uji membawa pengisi registri di source set-nya sendiri;
    // varian bawaan tidak punya kelas itu dan langkah ini berhenti di situ.
    // Pengisi dipasang sebagai pemicu, bukan dipanggil langsung, supaya
    // penjaga kesehatan runtime yang memutuskan kapan registri perlu
    // diisi ulang — bukan hanya saat aplikasi pertama dibuka.
    private fun installSeedTriggerIfPresent() {
        try {
            val seed = Class.forName("id.movio.app.bench.BenchSeed")
            val ensure = seed.getMethod("ensure", Context::class.java)
            RuntimeRecovery.seedTrigger = { ctx -> ensure.invoke(null, ctx) }
        } catch (e: ClassNotFoundException) {
            // Bukan varian bangku uji.
        }
    }

    /** Keluar ke layar utama saat putar berjalan -> lanjut sebagai gambar-dalam-gambar. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (PlayerSession.playbackActive) {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build(),
            )
        }
    }
}
