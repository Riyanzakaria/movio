package id.movio.app.data

/**
 * Kosakata sudut Provider dalam Bahasa Indonesia. Ini satu-satunya tempat
 * kelas-kelas sistem diterjemahkan untuk tampil — permukaan pengguna umum
 * tidak memakai label-label ini. Nilai mentahnya adalah kosakata wire
 * runtime/registry ("public-repository", "authentication-required", …).
 */
object ProviderLabels {

    /** Lima kelas otorisasi, label persis seperti yang dipakai registry. */
    fun authorizationLabel(authorization: String?): String = when (authorization) {
        "public-repository" -> "Repository Publik"
        "declared" -> "Otorisasi Dideklarasikan Sumber"
        "unknown" -> "Otorisasi Belum Diketahui"
        "verified" -> "Otorisasi Terverifikasi"
        "restricted" -> "Otorisasi Dibatasi Sumber"
        else -> "Otorisasi Belum Diketahui"
    }

    /** Penjelasan satu-dua kalimat per kelas untuk Dialog Info Otorisasi. */
    fun authorizationDescription(authorization: String): String = when (authorization) {
        "public-repository" ->
            "Provider dibagikan lewat repository publik. Siapa pun bisa mengambilnya, " +
                "dan isinya mengikuti kebijakan repository itu."
        "declared" ->
            "Sumbernya menyatakan sendiri dasar pemakaiannya. Pernyataan itu dicatat " +
                "apa adanya dan belum diperiksa pihak lain."
        "unknown" ->
            "Belum ada keterangan soal dasar pemakaian konten dari provider ini. " +
                "Aplikasi menampilkannya apa adanya supaya kamu bisa memutuskan sendiri."
        "verified" ->
            "Dasar pemakaian konten provider ini sudah diperiksa dan cocok dengan " +
                "keterangan sumbernya."
        "restricted" ->
            "Sumbernya membatasi pemakaian kontennya. Provider tetap tercantum, " +
                "tetapi pembatasan itu ditampilkan supaya tidak terlewat."
        else -> "Kelas otorisasi ini belum dikenal aplikasi."
    }

    /** Semua kelas otorisasi yang dikenal, untuk Dialog Info Otorisasi. */
    val authorizationClasses = listOf(
        "public-repository", "declared", "unknown", "verified", "restricted",
    )

    fun accessLabel(access: String?): String = when (access) {
        "public" -> "Publik"
        "authentication-required" -> "Perlu Masuk"
        "paywall" -> "Berbayar"
        "drm" -> "DRM"
        "restricted" -> "Dibatasi"
        else -> "Publik"
    }

    fun rightsLabel(rights: String?): String = when (rights) {
        "verified" -> "Hak konten terverifikasi"
        "restricted" -> "Hak konten dibatasi sumber"
        "prohibited" -> "Hak konten dilarang"
        else -> "Hak konten belum terverifikasi"
    }

    fun proofStageLabel(stage: String?): String = when (stage) {
        "analyzed" -> "Dianalisis"
        "imported" -> "Terimpor"
        "loaded" -> "Termuat"
        "executed" -> "Terjalankan"
        "resolved" -> "Terurai"
        "playback-verified" -> "Putar Terbukti"
        else -> "Belum ada bukti"
    }

    /** Urutan tingkat bukti untuk mengambil yang tertinggi dari dua catatan. */
    fun proofStageRank(stage: String?): Int = when (stage) {
        "analyzed" -> 1
        "imported" -> 2
        "loaded" -> 3
        "executed" -> 4
        "resolved" -> 5
        "playback-verified" -> 6
        else -> 0
    }

    fun higherProofStage(a: String?, b: String?): String? =
        if (proofStageRank(a) >= proofStageRank(b)) a else b

    /**
     * Alasan manusia untuk kode galat impor runtime. Kode mentahnya tetap
     * dicatat di Hasil Import untuk diagnosis; yang tampil ke pengguna
     * kalimat ini.
     */
    fun importErrorReason(errorCode: String?): String = when (errorCode) {
        "SIGNATURE_INVALID" -> "Tanda tangan berkas tidak cocok dengan kunci sumbernya, jadi berkas ditolak."
        "UNTRUSTED" -> "Berkas ini belum terverifikasi untuk dipasang di aplikasi ini."
        "REPO_KEY_UNKNOWN" -> "Sumber ini belum dikenal aplikasi, jadi berkasnya belum bisa dipercaya."
        "SHA_MISMATCH" -> "Isi berkas tidak cocok dengan sidik yang dinyatakan sumbernya."
        "BAD_PACKAGE" -> "Berkasnya bukan paket provider yang sah atau isinya rusak."
        "DEPENDENCY_UNMET" -> "Provider ini membutuhkan kemampuan runtime yang belum ada di versi aplikasi ini."
        "PERMISSION_DENIED" -> "Provider meminta izin yang tidak diberikan aplikasi ini."
        "LOAD_FAILED", "MISSING_API" -> "Provider gagal dimuat di runtime — biasanya karena tidak cocok dengan versi aplikasi ini."
        "NO_PROVIDER_REGISTERED" -> "Paketnya terbaca, tetapi tidak mendaftarkan provider apa pun."
        "QUEUE_SATURATED" -> "Runtime sedang penuh. Tunggu sebentar, lalu coba lagi."
        "EXT_TIMEOUT" -> "Runtime terlalu lama menjawab. Coba lagi sebentar lagi."
        "EXT_UNAVAILABLE" -> "Runtime belum terhubung. Tunggu sebentar, lalu coba lagi."
        else -> "Impor gagal. Periksa sumbernya, lalu coba lagi."
    }

    /** Label lencana hasil untuk satu baris Hasil Import. */
    fun outcomeLabel(outcome: String): String = when (outcome) {
        "installed" -> "Terpasang"
        "updated" -> "Diperbarui"
        "rejected" -> "Ditolak"
        "skipped" -> "Dilewati"
        else -> "Catatan"
    }
}
