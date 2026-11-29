package id.movio.app.runtime

import android.content.Context
import id.movio.companionclient.CompanionEndpoints
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Tempat token runtime disimpan: privat untuk aplikasi ini. */
object RuntimePrefs {
    const val FILE = "movio-runtime"
    const val KEY_TOKEN = "token"
}

sealed interface RuntimeState {
    data object Loading : RuntimeState
    data class Connected(val providerNames: List<String>) : RuntimeState
    data class Unreachable(val reason: String) : RuntimeState
}

/**
 * Pembaca status runtime untuk sudut Provider: memeriksa server HTTP lokal
 * runtime (health + daftar provider) persis seperti klien mana pun.
 * Panggilan ini memblokir — panggil dari thread latar.
 */
object RuntimeStatus {
    fun fetch(context: Context): RuntimeState {
        val token = context.getSharedPreferences(RuntimePrefs.FILE, Context.MODE_PRIVATE)
            .getString(RuntimePrefs.KEY_TOKEN, null)
            ?: return RuntimeState.Unreachable("Token runtime belum dibuat.")
        return try {
            val health = get(CompanionEndpoints.PATH_HEALTH, token)
            if (!health.optBoolean("ok")) {
                return RuntimeState.Unreachable("Runtime menjawab tidak sehat.")
            }
            val providers = get(CompanionEndpoints.PATH_PROVIDERS, token)
            val arr = providers.optJSONArray("providers")
            val names = mutableListOf<String>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotEmpty() }?.let { names += it }
                }
            }
            RuntimeState.Connected(names)
        } catch (e: Exception) {
            RuntimeState.Unreachable("${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun get(path: String, token: String): JSONObject {
        val conn = URL(CompanionEndpoints.BASE_URL + path).openConnection() as HttpURLConnection
        conn.connectTimeout = 3_000
        conn.readTimeout = 5_000
        conn.setRequestProperty(CompanionEndpoints.TOKEN_HEADER, token)
        try {
            val body = conn.inputStream.bufferedReader().readText()
            if (conn.responseCode != 200) throw IllegalStateException("HTTP ${conn.responseCode}")
            return JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }
}
