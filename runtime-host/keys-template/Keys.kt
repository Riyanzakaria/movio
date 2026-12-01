package id.streamingmodular.companion

/** Kunci publik penanda tangan extension yang dipercaya (X.509, Base64).
 *  Placeholder diganti tugas generateRuntimeKeys saat build, dari keystore pengujian yang dibuat segar tiap build. */
object Keys {
    const val PLUGIN_PUBKEY_B64 = "__PUBKEY__"
    /** Jangkar kepercayaan alternatif: pin SHA-256 per build yang SUDAH direview manual
     *  (diisi tugas generateRuntimeKeys dari pins.txt). Untuk extension tanpa tanda tangan penerbit. */
    val PINNED_SHA256: Set<String> = __PINS__
    /** Hibah hasil review manual per pin SHA-256 (diisi tugas generateRuntimeKeys dari grants.txt):
     *  izin jaringan tambahan di luar manifest plugin + pengalihan fixture opsional.
     *  Hibah adalah keputusan companion atas build spesifik yang sudah direview —
     *  bukan izin konten; plugin tanpa hibah tetap fail-closed (allowlist manifest saja). */
    data class GrantSpec(val networkCsv: String = "", val fixtureBase: String = "", val fixtureScope: String = "")
    val GRANTS: Map<String, GrantSpec> = __GRANTS__
    /** Kunci publik per repository untuk verifikasi tanda tangan .cs3 (diisi
     *  tugas generateRuntimeKeys dari repo-keys.txt: "<repoId> <base64 X.509 RSA>").
     *  Jalur skala pengganti pin per build: plugin yang diimpor atas nama sebuah
     *  repository wajib bertanda tangan kunci repository itu. */
    val REPO_KEYS: Map<String, String> = __REPO_KEYS__
    /** Klasifikasi akses/otorisasi/hak per artefak (diisi tugas generateRuntimeKeys
     *  dari classification.txt). Kunci = hash berkas .cs3 atau hash isi
     *  (SHA-256 atas manifest||dex); runtime mencoba keduanya. Kelas-kelas ini
     *  yang menyeberang ke aplikasi lewat daftar provider — aplikasi tidak
     *  menebak kelas akses dari nama provider. */
    data class ClassificationSpec(val access: String = "", val authorization: String = "", val rights: String = "")
    val CLASSIFICATION: Map<String, ClassificationSpec> = __CLASSIFICATION__
    const val HOST_API_VERSION = 2
    /** Saklar build bridge JS: bawaan off; dinyalakan lewat properti Gradle jsBridge. */
    const val JS_BRIDGE_ENABLED: Boolean = __JSBRIDGE__
    const val JS_BRIDGE_API_VERSION = 1
    val ALLOWED_PERMISSIONS = setOf("metadata:read", "playback:resolve") // pola network:<host> juga diizinkan
}
