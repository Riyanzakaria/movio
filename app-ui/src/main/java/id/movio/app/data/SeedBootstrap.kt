package id.movio.app.data

import android.content.Context
import org.json.JSONObject
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** Verifikasi tanda tangan daftar awal: RSA SHA256withRSA atas byte persis daftar. */
object SeedVerifier {
    fun verify(listBytes: ByteArray, signatureBase64: String, publicKeyBase64: String): Boolean =
        try {
            val pub = KeyFactory.getInstance("RSA")
                .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicKeyBase64)))
            val sig = Base64.getDecoder().decode(signatureBase64.trim())
            Signature.getInstance("SHA256withRSA").apply {
                initVerify(pub)
                update(listBytes)
            }.verify(sig)
        } catch (e: Exception) {
            false
        }
}

/** Satu provider di daftar awal bertanda tangan. */
data class SeedEntry(
    val name: String,
    val version: Int,
    val file: String,
    /** SHA-256 berkas artefak persis seperti dilayani sumber (sudah ditandatangani operator). */
    val fileSha256: String,
    val sizeBytes: Long,
    val lang: String,
    val access: String?,
    val authorization: String?,
    val rights: String?,
    val proofStage: String?,
)

/** Daftar awal yang sudah lolos verifikasi tanda tangan. */
data class SeedList(
    val repoId: String,
    val generatedAt: String,
    val entries: List<SeedEntry>,
    /** Alamat dasar sumber yang berhasil — tempat artefak diambil. */
    val sourceBase: String,
    /** Alamat persis daftar yang lolos verifikasi (sumber yang berhasil). */
    val sourceUrl: String = "",
)

object SeedListParser {
    fun parse(bytes: ByteArray, sourceBase: String): SeedList {
        val root = JSONObject(String(bytes, Charsets.UTF_8))
        val format = root.optString("format")
        require(format == "movio-seed/1") { "Format daftar tidak dikenal: $format" }
        val arr = root.getJSONArray("providers")
        val entries = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    SeedEntry(
                        name = o.getString("name"),
                        version = o.optInt("version", 0),
                        file = o.getString("file"),
                        fileSha256 = o.getString("sha256"),
                        sizeBytes = o.optLong("size", 0),
                        lang = o.optString("lang", ""),
                        access = o.optString("access").ifEmpty { null },
                        authorization = o.optString("authorization").ifEmpty { null },
                        rights = o.optString("rights").ifEmpty { null },
                        proofStage = o.optString("proofStage").ifEmpty { null },
                    ),
                )
            }
        }
        return SeedList(
            repoId = root.optString("repoId", SeedKeys.REPO_ID),
            generatedAt = root.optString("generatedAt", ""),
            entries = entries,
            sourceBase = sourceBase,
        )
    }
}

/**
 * Bootstrap daftar awal: mengambil daftar bertanda tangan dari sumber
 * terpisah (alamat dicoba berurutan), memverifikasi tanda tangannya
 * dengan kunci sumber yang tertanam, lalu memasang providernya satu per
 * satu lewat jalur impor biasa. Kegagalan di semua alamat BUKAN kegagalan
 * aplikasi — keadaan jujurnya dicatat untuk ditampilkan di sudut Provider,
 * dan inti legal terbundel tetap mengisi aplikasi.
 *
 * Semua fungsi memblokir — panggil dari dispatcher IO.
 */
class SeedBootstrap(
    private val store: RegistryStore,
    private val registry: RegistryRepository,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    /** Hasil satu putaran bootstrap. */
    data class Outcome(
        val attempted: Boolean,
        val installedCount: Int,
        /** Kalimat keadaan jujur untuk sudut Provider; null bila semua beres. */
        val note: String?,
    )

    /**
     * Ambil + verifikasi daftar awal dari alamat pertama yang menjawab.
     * Mengembalikan null bila semua alamat gagal / tanda tangan ditolak —
     * pembeda keduanya ada di [lastFetchError].
     */
    var lastFetchError: String? = null
        private set

    fun fetchVerifiedList(sources: List<String>): SeedList? {
        lastFetchError = null
        for (source in sources) {
            try {
                val listUrl = source
                val sigUrl = "$source.sig"
                val bytes = HttpFetch.getBytes(listUrl, maxBytes = 2 * 1024 * 1024)
                val sig = HttpFetch.getText(sigUrl, maxBytes = 16 * 1024)
                if (!SeedVerifier.verify(bytes, sig, SeedKeys.PUBLIC_KEY_B64)) {
                    lastFetchError = "Tanda tangan daftar awal tidak cocok — daftar ditolak."
                    continue
                }
                val base = source.substringBeforeLast('/') + "/"
                return SeedListParser.parse(bytes, base).copy(sourceUrl = source)
            } catch (e: FetchException) {
                lastFetchError = when (e.kind) {
                    FetchException.Kind.NETWORK -> "Sumber daftar awal tidak terjangkau."
                    FetchException.Kind.HTTP -> "Sumber daftar awal menjawab dengan galat."
                    FetchException.Kind.TOO_LARGE -> "Daftar awal terlalu besar untuk dipercaya."
                    FetchException.Kind.BAD_FORMAT -> "Daftar awal tidak terbaca."
                }
            } catch (e: Exception) {
                lastFetchError = "Daftar awal tidak terbaca."
            }
        }
        return null
    }

    /**
     * Jalankan bootstrap: pasang semua provider daftar awal yang belum
     * terpasang (dikenali dari sidik berkasnya). Idempoten — aman dipanggil
     * ulang; yang sudah terpasang dilewati tanpa catatan gaduh.
     */
    fun run(sources: List<String>): Outcome {
        val list = fetchVerifiedList(sources)
        if (list == null) {
            return Outcome(
                attempted = true,
                installedCount = 0,
                note = lastFetchError ?: "Daftar awal belum bisa diambil.",
            )
        }
        // Sumber daftar awal tercatat sebagai repository supaya terlihat
        // dan bisa diperiksa pembaruannya dari sudut Provider.
        val existingRepo = store.repository(SeedKeys.REPO_ID)
        store.upsertRepository(
            RepositoryRecord(
                repoId = SeedKeys.REPO_ID,
                name = "Daftar Awal Movio",
                url = list.sourceUrl.ifEmpty { sources.firstOrNull() ?: "" },
                kind = "seed",
                addedSeq = existingRepo?.addedSeq ?: nowMs(),
                lastCheckMs = nowMs(),
                lastResult = "Daftar bertanda tangan terverifikasi.",
            ),
        )
        var installed = 0
        val knownFileShas = store.artifacts().map { it.fileSha }.toSet()
        for (entry in list.entries) {
            if (entry.fileSha256 in knownFileShas) continue
            val bytes = try {
                HttpFetch.getBytes(list.sourceBase + entry.file, maxBytes = 16 * 1024 * 1024)
            } catch (e: FetchException) {
                store.recordImportResult(
                    title = entry.name,
                    detail = "Berkas provider tidak bisa diambil dari sumber daftar awal.",
                    outcome = "rejected",
                    errorCode = "FETCH_${e.kind.name}",
                    createdMs = nowMs(),
                )
                continue
            }
            val actualSha = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
            if (!actualSha.equals(entry.fileSha256, true)) {
                store.recordImportResult(
                    title = entry.name,
                    detail = "Isi berkas tidak cocok dengan sidik di daftar bertanda tangan — berkas ditolak.",
                    outcome = "rejected",
                    errorCode = "SHA_MISMATCH",
                    createdMs = nowMs(),
                )
                continue
            }
            val report = registry.importAndRecord(
                artifactName = entry.file,
                bytes = bytes,
                repositoryId = SeedKeys.REPO_ID,
                source = "seed",
                attestedProofStage = entry.proofStage,
                attestedAccess = entry.access,
                attestedAuthorization = entry.authorization,
                attestedRights = entry.rights,
            )
            if (report.ok) installed++
        }
        return Outcome(
            attempted = true,
            installedCount = installed,
            note = if (installed == 0 && store.artifacts().isEmpty()) {
                "Daftar awal terverifikasi, tetapi tidak ada provider yang terpasang."
            } else {
                null
            },
        )
    }
}

/** Keadaan bootstrap yang diingat antar sesi (prefs kecil, terpisah dari basis data). */
object SeedState {
    private const val PREFS = "movio-seed"
    private const val KEY_DONE = "bootstrap_done"
    private const val KEY_NOTE = "bootstrap_note"
    private const val KEY_BUNDLED = "bundled_core_done"

    fun isDone(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DONE, false)

    fun note(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_NOTE, null)

    fun markDone(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_DONE, true).remove(KEY_NOTE).apply()
    }

    fun markNote(context: Context, note: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_NOTE, note).apply()
    }

    fun bundledDone(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_BUNDLED, false)

    fun markBundledDone(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_BUNDLED, true).apply()
    }
}
