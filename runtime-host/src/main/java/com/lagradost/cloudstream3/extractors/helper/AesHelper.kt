package com.lagradost.cloudstream3.extractors.helper

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pembantu AES (padanan extractors.helper.AesHelper): AES/CBC/PKCS5Padding dengan
 * kunci byte mentah dari plugin dan IV dari string (atau nol bila tidak diberikan).
 * Enkripsi mengembalikan Base64; dekripsi membaca Base64.
 */
object AesHelper {
    fun cryptoAESHandler(data: String, key: ByteArray, decrypt: Boolean, iv: String?): String {
        val ivBytes = iv?.toByteArray(Charsets.UTF_8)?.copyOf(16) ?: ByteArray(16)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            if (decrypt) Cipher.DECRYPT_MODE else Cipher.ENCRYPT_MODE,
            SecretKeySpec(key, "AES"), IvParameterSpec(ivBytes)
        )
        return if (decrypt) {
            String(cipher.doFinal(Base64.getMimeDecoder().decode(data)), Charsets.UTF_8)
        } else {
            Base64.getEncoder().encodeToString(cipher.doFinal(data.toByteArray(Charsets.UTF_8)))
        }
    }
}
