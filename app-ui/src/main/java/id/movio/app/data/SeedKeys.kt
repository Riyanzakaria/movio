package id.movio.app.data

/**
 * Kunci publik sumber daftar awal (seed) — pasangan publiknya saja; kunci
 * privat dipegang operator sumber seed dan TIDAK pernah masuk repo ini.
 * Nilai yang sama juga ditanam ke runtime lewat keys/seed-keys.txt; kedua
 * tempat dibuat dari keypair yang sama oleh perkakas operator di
 * seed-source/ — putar kunci berarti membuat ulang keduanya.
 */
object SeedKeys {
    const val REPO_ID = "movio-seed"
    const val PUBLIC_KEY_B64 =
        "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA0jJIR3DLyyU4jL7J4TpH/pFxBBNn0DCwzjsA4be0/4+JpcBLp1EaCwdWtDYXngdeLN65YXvHbCNpHzDHPIg9agIm89U5S9vD5LA0GxRibM7cdUP+CG88oKwWXZemXC/c3Vo9HhBAxJPhKIGGpZw3bD32a6Py4cLrwNKqgUR59YCS9aGJ0OX8BL/4n/F186DeIOgvlFC7QnvZ9m72b59GkipHH4gBmx2EgcXnImQum2QIpZWbPBGe6O8SFo/zfKl3G7ov7WAs6yBe61ZTsyuN8W8ahDoZ1oMkdbRjgC+DTm5V65KLbbOqBYdyc2Ouk21uATpPypgd5UG7H7j7rotHuQIDAQAB"
}
