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

/** Satu provider terdaftar + label hak kontennya, ditampilkan apa adanya. */
data class ProviderEntryUi(
    val name: String,
    val rightsLabel: String,
    val rightsVerified: Boolean,
    /** Id provider di runtime (sama dengan nama untuk provider .cs3). */
    val id: String = name,
    val lang: String = "",
    val version: Int = 0,
    /** Kelas akses dari data runtime ("public", "authentication-required", …); null = belum diklasifikasikan. */
    val access: String? = null,
    /** Kelas otorisasi dari data runtime; null = belum diklasifikasikan. */
    val authorization: String? = null,
    /** Kelas hak dari data runtime; null = belum diklasifikasikan. */
    val rights: String? = null,
    /** Tingkat bukti gabungan (runtime/tercatat) dalam kosakata wire; null = belum ada catatan. */
    val proofStage: String? = null,
    val repoId: String? = null,
    val fileSha256: String = "",
    val contentSha256: String = "",
    val supportedTypes: List<String> = emptyList(),
)

sealed interface RuntimeState {
    data object Loading : RuntimeState
    data class Connected(val providerNames: List<String>, val providers: List<ProviderEntryUi> = emptyList()) : RuntimeState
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
            val entries = mutableListOf<ProviderEntryUi>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name").takeIf { it.isNotEmpty() } ?: continue
                    names += name
                    val license = o.optString("license", "unverified")
                    val verified = license.isNotEmpty() && license != "unverified"
                    val rights = o.optString("rights").ifEmpty { null }
                    val types = mutableListOf<String>()
                    o.optJSONArray("supportedTypes")?.let { arrTypes ->
                        for (j in 0 until arrTypes.length()) {
                            arrTypes.optString(j).takeIf { it.isNotBlank() }?.let { types += it }
                        }
                    }
                    entries += ProviderEntryUi(
                        name = name,
                        rightsLabel = when {
                            rights == "verified" -> "Hak konten terverifikasi"
                            rights == "restricted" -> "Hak konten dibatasi sumber"
                            rights == "prohibited" -> "Hak konten dilarang"
                            verified -> "Lisensi: $license"
                            else -> "Hak konten belum terverifikasi"
                        },
                        rightsVerified = verified || rights == "verified",
                        id = o.optString("id").ifEmpty { name },
                        lang = o.optString("lang"),
                        version = o.optInt("version", 0),
                        access = o.optString("access").ifEmpty { null },
                        authorization = o.optString("authorization").ifEmpty { null },
                        rights = rights,
                        proofStage = o.optString("proofStage").ifEmpty { null },
                        repoId = if (o.isNull("repoId")) null else o.optString("repoId").ifEmpty { null },
                        fileSha256 = o.optString("fileSha256"),
                        contentSha256 = o.optString("contentSha256"),
                        supportedTypes = types,
                    )
                }
            }
            RuntimeState.Connected(names, entries)
        } catch (e: Exception) {
            // Rincian teknis (kelas pengecualian, alamat lokal) hanya untuk log;
            // yang tampil ke pengguna kalimat manusia dengan jalan keluar.
            android.util.Log.w("MovioError", "status runtime gagal: ${e.javaClass.simpleName}: ${e.message}")
            RuntimeState.Unreachable(
                "Sambungan ke runtime di dalam aplikasi belum berhasil. " +
                    "Tunggu sebentar, lalu coba lagi.",
            )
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
