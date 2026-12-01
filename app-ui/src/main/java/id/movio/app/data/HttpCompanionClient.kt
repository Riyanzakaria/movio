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
    /** Versi plugin menurut manifestnya (0 bila tidak dinyatakan). */
    val version: Int = 0,
    /** Kelas akses dari data klasifikasi runtime ("public", "authentication-required", …); null = belum diklasifikasikan. */
    val access: String? = null,
    /** Kelas otorisasi dari data klasifikasi runtime; null = belum diklasifikasikan. */
    val authorization: String? = null,
    /** Kelas hak konten dari data klasifikasi runtime; null = belum diklasifikasikan. */
    val rights: String? = null,
    /** Tingkat bukti yang diamati runtime ("loaded"/"executed"/"resolved"); null pada runtime lama. */
    val proofStage: String? = null,
    /** Repository asal impor bernama; null untuk impor berkas/pin lepas. */
    val repoId: String? = null,
    val fileSha256: String = "",
    val contentSha256: String = "",
)

/**
 * Laporan impor lengkap dari runtime — bentuk yang dipakai Hasil Import:
 * kegagalan membawa kode galat terstruktur runtime, bukan pesan generik.
 */
data class ImportReport(
    val ok: Boolean,
    val providerIds: List<String>,
    val fileSha256: String?,
    val contentSha256: String?,
    val trustMode: String?,
    val errorCode: String?,
    val errorMessage: String?,
)

/** Satu baris laporan pemulihan registry dari runtime. */
data class RestoreItem(
    val file: String,
    val ok: Boolean,
    val errorCode: String?,
    val providerIds: List<String>,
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
        val report = importArtifactDetailed(artifactName, bytes, repositoryId)
        val first = report.providerIds.firstOrNull()
        if (!report.ok || first == null) {
            // Kode galat terstruktur runtime diteruskan — kegagalan impor
            // tanpa kode adalah bukti yang tidak bisa dipakai untuk diagnosis.
            throw CompanionCallException(
                report.errorCode ?: "IMPORT_FAILED",
                report.errorMessage ?: "Impor $artifactName tidak mendaftarkan provider.",
            )
        }
        return ProviderId(first)
    }

    /** Impor yang mengembalikan laporan utuh runtime (untuk Hasil Import). */
    fun importArtifactDetailed(artifactName: String, bytes: ByteArray, repositoryId: String?): ImportReport {
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        val payload = JSONObject()
            .put("contentBase64", Base64.encodeToString(bytes, Base64.NO_WRAP))
            .put("expectedSha256", sha)
        if (repositoryId != null) payload.put("repoId", repositoryId)
        val body = request("POST", CompanionEndpoints.PATH_IMPORT, payload)
        val ids = mutableListOf<String>()
        body.optJSONArray("providers")?.let { a -> for (i in 0 until a.length()) ids += a.optString(i) }
        return ImportReport(
            ok = body.optBoolean("ok"),
            providerIds = ids,
            fileSha256 = body.optString("sha256").ifEmpty { null },
            contentSha256 = body.optString("contentSha256").ifEmpty { null },
            trustMode = body.optString("trustMode").ifEmpty { null },
            errorCode = body.optString("errorCode").ifEmpty { null },
            errorMessage = body.optString("error").ifEmpty { null },
        )
    }

    /**
     * Meminta runtime memulihkan registry dari artefak tersimpannya.
     * [disabledContentShas] = hash isi provider nonaktif — dilewati runtime
     * tanpa dimuat. Mengembalikan laporan per berkas.
     */
    fun restoreRegistry(disabledContentShas: List<String>): List<RestoreItem> {
        val payload = JSONObject().put("disabled", org.json.JSONArray(disabledContentShas))
        val body = request("POST", CompanionEndpoints.PATH_RESTORE, payload, readTimeoutMs = 130_000)
        val arr = body.optJSONArray("results") ?: return emptyList()
        val out = mutableListOf<RestoreItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val ids = mutableListOf<String>()
            o.optJSONArray("providers")?.let { a -> for (j in 0 until a.length()) ids += a.optString(j) }
            out += RestoreItem(
                file = o.optString("file"),
                ok = o.optBoolean("ok"),
                errorCode = o.optString("errorCode").ifEmpty { null },
                providerIds = ids,
            )
        }
        return out
    }

    /** Meminta runtime menghapus artefak tersimpan + provider darinya. */
    fun deleteArtifact(fileName: String): Boolean {
        val payload = JSONObject().put("fileName", fileName)
        val body = request("POST", CompanionEndpoints.PATH_DELETE, payload)
        return body.optBoolean("ok")
    }

    override fun providers(): List<ProviderDescriptor> = providersInfo().map {
        ProviderDescriptor(
            id = ProviderId(it.id),
            name = it.name,
            ecosystem = "CloudStream",
            // Provider yang terdaftar di runtime sudah termuat dan bisa dipanggil.
            technicalClass = TechnicalClass.Compatible,
            proofStage = when (it.proofStage) {
                "executed" -> ProofStage.Executed
                "resolved" -> ProofStage.Resolved
                "playback-verified" -> ProofStage.PlaybackVerified
                "imported" -> ProofStage.Imported
                "analyzed" -> ProofStage.Analyzed
                else -> ProofStage.Loaded
            },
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
                version = o.optInt("version", 0),
                access = o.optString("access").ifEmpty { null },
                authorization = o.optString("authorization").ifEmpty { null },
                rights = o.optString("rights").ifEmpty { null },
                proofStage = o.optString("proofStage").ifEmpty { null },
                repoId = if (o.isNull("repoId")) null else o.optString("repoId").ifEmpty { null },
                fileSha256 = o.optString("fileSha256"),
                contentSha256 = o.optString("contentSha256"),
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
