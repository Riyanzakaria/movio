package id.movio.app

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import id.movio.app.player.FixturePlayRequest
import id.movio.app.player.PlayerSession
import id.movio.app.runtime.RuntimePrefs
import id.movio.app.ui.theme.MovioTheme
import id.streamingmodular.companion.CompanionService
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startRuntime()
        startBenchSeedIfPresent()
        readFixtureExtra()
        setContent {
            MovioTheme {
                MovioApp()
            }
        }
    }

    /**
     * Jalur uji pemutar pada build debug: extra "playUrl" membuka pemutar
     * langsung dengan aliran fixture (mis. berkas lokal dari server uji),
     * tanpa melewati katalog. Build rilis mengabaikan extra ini.
     */
    private fun readFixtureExtra() {
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!debuggable) return
        val playUrl = intent?.getStringExtra("playUrl") ?: return
        PlayerSession.fixture = FixturePlayRequest(
            title = intent?.getStringExtra("playTitle") ?: "Fixture uji",
            url = playUrl,
        )
    }

    // Varian bangku uji membawa pengisi registri di source set-nya sendiri;
    // varian bawaan tidak punya kelas itu dan langkah ini berhenti di situ.
    private fun startBenchSeedIfPresent() {
        try {
            val seed = Class.forName("id.movio.app.bench.BenchSeed")
            seed.getMethod("start", android.content.Context::class.java).invoke(null, this)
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

    /**
     * Runtime provider berjalan sebagai service di aplikasi ini juga: server
     * HTTP lokalnya yang kemudian mengarahkan pekerjaan ke proses :ext/:py/:js.
     * Tokennya acak per pemasangan dan disimpan privat; build debug boleh
     * menimpanya lewat extra intent "token" untuk keperluan pengujian.
     */
    private fun startRuntime() {
        val prefs = getSharedPreferences(RuntimePrefs.FILE, MODE_PRIVATE)
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val fromIntent = if (debuggable) intent?.getStringExtra("token") else null
        val token = fromIntent
            ?: prefs.getString(RuntimePrefs.KEY_TOKEN, null)
            ?: UUID.randomUUID().toString()
        prefs.edit().putString(RuntimePrefs.KEY_TOKEN, token).apply()
        startService(Intent(this, CompanionService::class.java).putExtra("token", token))
    }
}
