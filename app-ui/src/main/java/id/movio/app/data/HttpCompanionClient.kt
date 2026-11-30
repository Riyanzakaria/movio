package id.movio.app.data

import android.util.Base64
import id.movio.companionclient.CompanionClient
import id.movio.domain.DispatchBudgets
import id.movio.companionclient.CompanionEndpoints
import id.movio.companionclient.CompanionHealth
import id.movio.companionclient.CompanionNotConnectedException
import id.movio.providercore.ProofStage
import id.movio.providercore.ProviderDescriptor
import id.movio.providercore.ProviderId
import id.movio.providercore.TechnicalClass
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Kegagalan yang dijawab runtime dengan kode terstruktur (bukan putus sambungan). */
class CompanionCallException(val code: String, message: String) : Exception(message)

/** Baris daftar provider dari runtime, apa adanya termasuk label lisensinya. */
data class ProviderInfo(
    val id: String,
    val name: String,
    val lang: String,
    val license: String,
    val supportedTypes: List<String>,
)

/**
 * Klien HTTP ke runtime provider di dalam aplikasi ini (loopback bertoken).
 * Semua fungsi memblokir — panggil dari dispatcher IO.
 */
class HttpCompanionClient(private val token: String) : CompanionClient {

    override fun health(): CompanionHealth {
        val body = request("GET", CompanionEndpoints.PATH_HEALTH, null, auth = false)
        return CompanionHealth(ok = body.optBoolean("ok"), version = body.optString("service").ifEmpty { null })
    }

    override fun importArtifact(artifactName: String, bytes: ByteArray, repositoryId: String?): ProviderId {
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        val payload = JSONObject()
            .put("contentBase64", Base64.encodeToString(bytes, Base64.NO_WRAP))
            .put("expectedSha256", sha)
        if (repositoryId != null) payload.put("repoId", repositoryId)
        val body = request("POST", CompanionEndpoints.PATH_IMPORT, payload)
        val ids = body.optJSONArray("providers")
        val first = if (ids != null && ids.length() > 0) ids.optString(0) else ""
        if (!body.optBoolean("ok") || first.isEmpty()) {
            throw CompanionCallException("IMPORT_FAILED", "Impor $artifactName tidak mendaftarkan provider.")
        }
        return ProviderId(first)
    }

    override fun providers(): List<ProviderDescriptor> = providersInfo().map {
        ProviderDescriptor(
            id = ProviderId(it.id),
            name = it.name,
            ecosystem = "CloudStream",
            // Provider yang terdaftar di runtime sudah termuat dan bisa dipanggil.
            technicalClass = TechnicalClass.Compatible,
            proofStage = ProofStage.Loaded,
        )
    }

    override fun call(providerId: ProviderId, method: String, args: Map<String, String>): String =
        callJson(providerId.value, method, args).toString()

    fun providersInfo(): List<ProviderInfo> {
        // Daftar provider dijawab runtime dari panggilan daftar internal
        // yang anggarannya 20 detik; batas baca 30 detik memberi margin
        // tanpa mewarisi bawaan 70 detik yang menumpuk di atas muatan.
        val body = request("GET", CompanionEndpoints.PATH_PROVIDERS, null, readTimeoutMs = 30_000)
        val arr = body.optJSONArray("providers") ?: return emptyList()
        val out = mutableListOf<ProviderInfo>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.has("kind")) continue // baris sync provider, bukan katalog
            val types = mutableListOf<String>()
            o.optJSONArray("supportedTypes")?.let { t ->
                for (j in 0 until t.length()) types += t.optString(j)
            }
            out += ProviderInfo(
                id = o.optString("id"),
                name = o.optString("name").ifEmpty { o.optString("id") },
                lang = o.optString("lang"),
                license = o.optString("license", "unverified"),
                supportedTypes = types,
            )
        }
        return out
    }

    fun callJson(providerId: String, method: String, args: Map<String, String>): JSONObject {
        val argsJson = JSONObject()
        for ((k, v) in args) argsJson.put(k, v)
        val payload = JSONObject()
            .put("provider", providerId)
            .put("method", method)
            .put("args", argsJson)
        return request(
            "POST", CompanionEndpoints.PATH_CALL, payload,
            readTimeoutMs = DispatchBudgets.clientReadTimeoutMs(method),
        )
    }

    private fun request(
        method: String,
        path: String,
        payload: JSONObject?,
        auth: Boolean = true,
        readTimeoutMs: Long = 70_000,
    ): JSONObject {
        val conn = URL(CompanionEndpoints.BASE_URL + path).openConnection() as HttpURLConnection
        conn.connectTimeout = 5_000
        conn.readTimeout = readTimeoutMs.toInt()
        conn.requestMethod = method
        if (auth) conn.setRequestProperty(CompanionEndpoints.TOKEN_HEADER, token)
        try {
            if (payload != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.readText() ?: ""
            val json = try {
                JSONObject(text)
            } catch (e: Exception) {
                throw CompanionNotConnectedException("Runtime menjawab bukan JSON (HTTP $code).")
            }
            json.optJSONObject("error")?.let { err ->
                throw CompanionCallException(
                    err.optString("code", "INTERNAL"),
                    err.optString("message", "Runtime menolak permintaan."),
                )
            }
            if (code !in 200..299) throw CompanionCallException("HTTP_$code", "Runtime menjawab HTTP $code.")
            return json
        } catch (e: CompanionCallException) {
            throw e
        } catch (e: IOException) {
            throw CompanionNotConnectedException("Runtime belum terhubung.")
        } finally {
            conn.disconnect()
        }
    }
}
