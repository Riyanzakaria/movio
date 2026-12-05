package id.movio.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

/**
 * Verifikasi daftar awal: tanda tangan RSA atas byte daftar harus cocok
 * dengan kunci publik operator; daftar yang diubah sesudah ditandatangani
 * atau kunci yang salah harus ditolak — bootstrap tidak boleh memasang
 * apa pun dari daftar yang gagal verifikasi.
 */
class SeedVerifierTest {

    private fun keyPair(): Pair<String, java.security.PrivateKey> {
        val gen = KeyPairGenerator.getInstance("RSA")
        gen.initialize(2048)
        val pair = gen.generateKeyPair()
        val pubB64 = Base64.getEncoder().encodeToString(pair.public.encoded)
        return pubB64 to pair.private
    }

    private fun sign(bytes: ByteArray, key: java.security.PrivateKey): String {
        val sig = Signature.getInstance("SHA256withRSA")
        sig.initSign(key)
        sig.update(bytes)
        return Base64.getEncoder().encodeToString(sig.sign())
    }

    @Test
    fun validSignatureVerifies() {
        val (pub, priv) = keyPair()
        val bytes = "{\"format\":\"movio-seed/1\"}".toByteArray()
        assertTrue(SeedVerifier.verify(bytes, sign(bytes, priv), pub))
    }

    @Test
    fun tamperedListIsRejected() {
        val (pub, priv) = keyPair()
        val bytes = "{\"format\":\"movio-seed/1\"}".toByteArray()
        val signature = sign(bytes, priv)
        val tampered = "{\"format\":\"movio-seed/1\",\"providers\":[]}".toByteArray()
        assertFalse(SeedVerifier.verify(tampered, signature, pub))
    }

    @Test
    fun wrongKeyIsRejected() {
        val (_, priv) = keyPair()
        val (otherPub, _) = keyPair()
        val bytes = "daftar".toByteArray()
        assertFalse(SeedVerifier.verify(bytes, sign(bytes, priv), otherPub))
    }

    @Test
    fun garbageInputsAreRejectedNotThrown() {
        val (pub, _) = keyPair()
        assertFalse(SeedVerifier.verify("x".toByteArray(), "bukan-base64!!", pub))
        assertFalse(SeedVerifier.verify("x".toByteArray(), "AAAA", "bukan-kunci"))
    }
}
