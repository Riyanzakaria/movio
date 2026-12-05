package id.movio.domain

/**
 * Batas waktu muatan katalog di sisi pengguna.
 *
 * Dibuat untuk apa: menjamin tidak ada layar yang berhenti di keadaan
 * memuat selamanya. Logikanya bagaimana: setiap jenis muatan katalog
 * (Beranda, pencarian, detail) punya batas totalnya sendiri, dihitung
 * dari anggaran dispatch runtime untuk kelas panggilan itu ditambah
 * ruang bernapas — muatan yang sah tetapi lambat tidak dipotong, muatan
 * yang menggantung karena runtime terganggu diputus tepat waktu.
 * Hasil yang dilayaninya apa: muatan yang melewati batas berubah menjadi
 * kegagalan berkalimat manusia dengan jalan keluar, bukan skeleton abadi.
 *
 * Nilai di sini adalah satu-satunya sumber kebenaran batas ini; uji unit
 * menjaga hubungannya dengan [DispatchBudgets] supaya keduanya tidak
 * diam-diam berpisah arah.
 */
object LoadDeadlines {
    /** Beranda: daftar provider + getMainPage paralel per provider. */
    const val HOME_MS = 60_000L

    /** Pencarian: daftar provider + search paralel per provider. */
    const val SEARCH_MS = 60_000L

    /** Detail: satu panggilan load yang anggarannya memang paling besar. */
    const val DETAIL_MS = 90_000L

    fun forHome(): Long = HOME_MS
    fun forSearch(): Long = SEARCH_MS
    fun forDetail(): Long = DETAIL_MS
}
