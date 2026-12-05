package id.movio.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class IdentityTest {

    private fun samplePayload() = BackupPayload(
        profileName = "Penonton#321",
        profileCreatedAtMs = 1_700_000_000_000L,
        contacts = listOf(
            RoomContact("Budi", "KODE-BUDI-1"),
            RoomContact("Sari Wulandari", "kode sari 2"),
        ),
    )

    private fun decodeOk(raw: String): BackupPayload =
        when (val result = BackupCode.decode(raw)) {
            is BackupCode.DecodeResult.Ok -> result.payload
            is BackupCode.DecodeResult.Error -> fail("Dekode gagal: ${result.kind}").let { throw AssertionError() }
        }

    private fun decodeKind(raw: String): BackupCode.Kind =
        when (val result = BackupCode.decode(raw)) {
            is BackupCode.DecodeResult.Ok -> fail("Dekode seharusnya gagal").let { throw AssertionError() }
            is BackupCode.DecodeResult.Error -> result.kind
        }

    // ---------- BackupCode: pulang-pergi ----------

    @Test
    fun roundTripAscii() {
        val payload = samplePayload()
        assertEquals(payload, decodeOk(BackupCode.encode(payload)))
    }

    @Test
    fun roundTripUnicodeAndEmoji() {
        val payload = BackupPayload(
            profileName = "Riyan 🎬 Penonton Setia",
            profileCreatedAtMs = 42L,
            contacts = listOf(RoomContact("Teman — “Baru” ✓", "KODE-Ü-9")),
        )
        assertEquals(payload, decodeOk(BackupCode.encode(payload)))
    }

    @Test
    fun roundTripEscapedCharacters() {
        // Persen, tab, dan baris baru di dalam nama/kode harus selamat
        // pulang-pergi lewat escape, bukan merusak struktur baris.
        val payload = BackupPayload(
            profileName = "Nama 100% Sah",
            profileCreatedAtMs = 7L,
            contacts = listOf(RoomContact("Ta\tb\nBaris\rBaru %25", "ko\tde\n1")),
        )
        assertEquals(payload, decodeOk(BackupCode.encode(payload)))
    }

    @Test
    fun roundTripWithoutContacts() {
        val payload = BackupPayload("Sendirian", 0L, emptyList())
        assertEquals(payload, decodeOk(BackupCode.encode(payload)))
    }

    @Test
    fun encodedShapeHasPrefixAndGroupsOfFour() {
        val code = BackupCode.encode(samplePayload())
        assertTrue(code.startsWith("MVIO1-"))
        val groups = code.removePrefix("MVIO1-").split('-')
        assertTrue(groups.all { it.length in 1..4 })
        assertTrue(groups.dropLast(1).all { it.length == 4 })
    }

    @Test
    fun payloadContainsOnlyProfileAndContacts() {
        // Struktur muatan hanya punya tiga hal: nama profil, waktu buat,
        // dan daftar kontak (nama + kode). Tidak ada kunci lain.
        val payload = samplePayload()
        val decoded = decodeOk(BackupCode.encode(payload))
        assertEquals(payload.profileName, decoded.profileName)
        assertEquals(payload.profileCreatedAtMs, decoded.profileCreatedAtMs)
        assertEquals(payload.contacts, decoded.contacts)
    }

    // ---------- BackupCode: dekode toleran ----------

    @Test
    fun decodeToleratesPastedFormatting() {
        val payload = samplePayload()
        val code = BackupCode.encode(payload)
        val messy = "  " + code.lowercase().replace("-", " - ") + "\n\n"
        assertEquals(payload, decodeOk(messy))
        val noDashesLower = code.replace("-", "").lowercase()
        assertEquals(payload, decodeOk(noDashesLower))
        val withNewlines = code.chunked(10).joinToString("\n")
        assertEquals(payload, decodeOk(withNewlines))
    }

    // ---------- BackupCode: klasifikasi rusak ----------

    @Test
    fun emptyInputIsEmpty() {
        assertEquals(BackupCode.Kind.EMPTY, decodeKind(""))
        assertEquals(BackupCode.Kind.EMPTY, decodeKind("  \n - "))
    }

    @Test
    fun randomTextIsNotACode() {
        assertEquals(BackupCode.Kind.NOT_A_CODE, decodeKind("halo dunia apa kabar"))
        assertEquals(BackupCode.Kind.NOT_A_CODE, decodeKind("XXXX1-AAAA-AAAA"))
        assertEquals(BackupCode.Kind.NOT_A_CODE, decodeKind("MVIO-AAAA"))
    }

    @Test
    fun unknownPrefixVersionIsUnknownVersion() {
        assertEquals(BackupCode.Kind.UNKNOWN_VERSION, decodeKind("MVIO9-AAAA-AAAA"))
        assertEquals(BackupCode.Kind.UNKNOWN_VERSION, decodeKind("MVIO2-AAAA"))
    }

    @Test
    fun flippedMiddleCharacterBreaksChecksum() {
        // Balik satu aksara di tengah badan Base32 (bukan pemisah grup):
        // isi terdekode berubah, jadi yang menangkapnya adalah checksum.
        val cleaned = BackupCode.encode(samplePayload()).replace("-", "")
        val mid = "MVIO1".length + (cleaned.length - "MVIO1".length) / 2
        val replacement = if (cleaned[mid] == 'A') 'B' else 'A'
        val flipped = cleaned.substring(0, mid) + replacement + cleaned.substring(mid + 1)
        assertEquals(BackupCode.Kind.CHECKSUM_MISMATCH, decodeKind(flipped))
    }

    @Test
    fun truncatedCodeIsNeverOk() {
        val code = BackupCode.encode(samplePayload())
        val result = BackupCode.decode(code.dropLast(1))
        assertTrue(result is BackupCode.DecodeResult.Error)
    }

    @Test
    fun invalidBase32CharactersAreBadEncoding() {
        assertEquals(BackupCode.Kind.BAD_ENCODING, decodeKind("MVIO1-0189"))
        assertEquals(BackupCode.Kind.BAD_ENCODING, decodeKind("MVIO1-"))
        assertEquals(BackupCode.Kind.BAD_ENCODING, decodeKind("MVIO1-A"))
    }

    @Test
    fun encodeRejectsOversizedPayload() {
        val tooMany = BackupPayload(
            profileName = "Penonton#100",
            profileCreatedAtMs = 0L,
            contacts = (1..(BackupCode.MAX_CONTACTS + 1)).map { RoomContact("K$it", "KODE-$it") },
        )
        try {
            BackupCode.encode(tooMany)
            fail("Encode seharusnya menolak kontak di atas batas")
        } catch (expected: IllegalArgumentException) {
            // Ditolak sesuai kontrak.
        }
    }

    @Test
    fun encodeRejectsEmptyProfileName() {
        try {
            BackupCode.encode(BackupPayload("", 0L, emptyList()))
            fail("Encode seharusnya menolak nama profil kosong")
        } catch (expected: IllegalArgumentException) {
            // Ditolak sesuai kontrak.
        }
    }

    // ---------- IdentityRules ----------

    @Test
    fun nameErrorOnlyForBlank() {
        assertEquals("Nama tidak boleh kosong.", IdentityRules.nameError(""))
        assertEquals("Nama tidak boleh kosong.", IdentityRules.nameError("   "))
        assertNull(IdentityRules.nameError("  Budi  "))
    }

    @Test
    fun normalizeNameTrims() {
        assertEquals("Budi", IdentityRules.normalizeName("  Budi\t"))
        assertEquals("", IdentityRules.normalizeName("   "))
    }

    @Test
    fun defaultProfileNameBounds() {
        assertEquals("Penonton#100", IdentityRules.defaultProfileName(100))
        assertEquals("Penonton#999", IdentityRules.defaultProfileName(999))
        try {
            IdentityRules.defaultProfileName(99)
            fail("99 seharusnya melempar")
        } catch (expected: IllegalArgumentException) {
            // Sesuai kontrak.
        }
        try {
            IdentityRules.defaultProfileName(1000)
            fail("1000 seharusnya melempar")
        } catch (expected: IllegalArgumentException) {
            // Sesuai kontrak.
        }
    }

    @Test
    fun contactKeyFoldsWhitespaceAndCase() {
        assertEquals("kode teman 1", IdentityRules.contactKey("  KODE \t Teman\n 1 "))
        assertEquals(
            IdentityRules.contactKey("ABC def"),
            IdentityRules.contactKey("abc  DEF"),
        )
    }

    @Test
    fun mergeContactsDedupesAcrossListsKeepingOldName() {
        val existing = listOf(RoomContact("Nama Lama", "KODE-1"))
        val incoming = listOf(
            RoomContact("Nama Baru", " kode-1 "),
            RoomContact("Orang Lain", "KODE-2"),
        )
        val merge = IdentityRules.mergeContacts(existing, incoming)
        assertEquals(listOf(RoomContact("Orang Lain", "KODE-2")), merge.added)
        assertEquals(listOf(RoomContact("Nama Baru", " kode-1 ")), merge.skipped)
    }

    @Test
    fun mergeContactsDedupesWithinIncomingFirstWins() {
        val incoming = listOf(
            RoomContact("Pertama", "KODE-9"),
            RoomContact("Kedua", "kode-9"),
            RoomContact("Ketiga", "KODE-10"),
        )
        val merge = IdentityRules.mergeContacts(emptyList(), incoming)
        assertEquals(
            listOf(RoomContact("Pertama", "KODE-9"), RoomContact("Ketiga", "KODE-10")),
            merge.added,
        )
        assertEquals(listOf(RoomContact("Kedua", "kode-9")), merge.skipped)
    }
}
