package id.movio.app

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import id.movio.app.runtime.RuntimePrefs
import id.movio.app.ui.theme.MovioTheme
import id.streamingmodular.companion.CompanionService
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startRuntime()
        setContent {
            MovioTheme {
                MovioApp()
            }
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
