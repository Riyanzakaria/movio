package id.movio.domain

import java.util.zip.CRC32

/** Profil lokal perangkat ini: nama tampil yang bisa dibawa antar room, dibuat sekali. */
data class LocalProfile(
    val displayName: String,
    val createdAtMs: Long,
)

/** Satu kontak Teman Room: nama + kode teman sebagai teks, tanpa jaringan apa pun. */
data class RoomContact(
    val name: String,
    val friendCode: String,
)

/** Isi kode cadangan: hanya profil dan kontak. Riwayat, watchlist, dan selera tidak ikut. */
data class BackupPayload(
    val profileName: String,
    val profileCreatedAtMs: Long,
    val contacts: List<RoomContact>,
)

/** Aturan nama profil, kunci kontak, dan penggabungan kontak sebagai fungsi murni. */
object IdentityRules {

    const val MAX_NAME_CHARS = 60
    const val MAX_CODE_CHARS = 64

    /** Pangkas nama mentah; hasil boleh kosong — penolakan diputuskan lewat [nameError]. */
    fun normalizeName(raw: String): String = raw.trim()

    /** Pesan galat untuk nama ini, atau null bila sah. */
    fun nameError(raw: String): String? =
        if (normalizeName(raw).isEmpty()) "Nama tidak boleh kosong." else null

    /** Nama bawaan profil baru: "Penonton#NNN" dengan NNN pada 100..999. */
    fun defaultProfileName(number: Int): String {
        require(number in 100..999) { "Nomor nama bawaan di luar 100..999: $number" }
        return "Penonton#$number"
    }

    /** Kunci dedupe kode teman: pangkas, lipat rangkaian spasi jadi satu, huruf kecil. */
    fun contactKey(friendCode: String): String =
        friendCode.trim().replace(Regex("\\s+"), " ").lowercase()

    /** Hasil gabung kontak: yang benar-benar baru dan yang dilewati sebagai duplikat. */
    data class ContactMerge(
        val added: List<RoomContact>,
        val skipped: List<RoomContact>,
    )

    /**
     * Gabungkan kontak masuk ke daftar yang ada, berkunci [contactKey].
     * Yang sudah ada menang (nama lama dipertahankan); duplikat di dalam
     * daftar masuk sendiri juga dilewati, yang pertama menang.
     */
    fun mergeContacts(existing: List<RoomContact>, incoming: List<RoomContact>): ContactMerge {
        val seen = existing.map { contactKey(it.friendCode) }.toMutableSet()
        val added = mutableListOf<RoomContact>()
        val skipped = mutableListOf<RoomContact>()
        for (contact in incoming) {
            if (seen.add(contactKey(contact.friendCode))) added += contact else skipped += contact
        }
        return ContactMerge(added, skipped)
    }
}

/**
 * Codec kode cadangan: muatan baris teks (kunci=nilai, escape persen)
 * dibingkai CRC32 lalu dikodekan Base32 tanpa padding, berawalan
 * "MVIO1-". Dekode toleran terhadap pemformatan tempel (spasi, baris
 * baru, tanda pisah, huruf kecil) tetapi ketat terhadap isi: kode yang
 * rusak ditolak dengan jenis kerusakan yang spesifik, tidak ditebak.
 */
object BackupCode {

    const val SUPPORTED_VERSION = 1
    const val MAX_PAYLOAD_BYTES = 65_536
    const val MAX_CONTACTS = 500

    private const val PREFIX = "MVIO1-"
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    sealed class DecodeResult {
        data class Ok(val payload: BackupPayload) : DecodeResult()
        data class Error(val kind: Kind) : DecodeResult()
    }

    enum class Kind { EMPTY, NOT_A_CODE, UNKNOWN_VERSION, BAD_ENCODING, CHECKSUM_MISMATCH, DAMAGED_PAYLOAD }

    fun encode(payload: BackupPayload): String {
        validatePayload(payload)
        val lines = mutableListOf(
            "v=$SUPPORTED_VERSION",
            "name=${escape(payload.profileName)}",
            "created=${payload.profileCreatedAtMs}",
        )
        for (contact in payload.contacts) {
            lines += "c=${escape(contact.name)}\t${escape(contact.friendCode)}"
        }
        val payloadBytes = lines.joinToString("\n").toByteArray(Charsets.UTF_8)
        require(payloadBytes.size <= MAX_PAYLOAD_BYTES) { "Muatan kode cadangan terlalu besar" }
        val crc = CRC32()
        crc.update(payloadBytes)
        val crcValue = crc.value
        val framed = payloadBytes + byteArrayOf(
            (crcValue shr 24).toByte(),
            (crcValue shr 16).toByte(),
            (crcValue shr 8).toByte(),
            crcValue.toByte(),
        )
        val body = base32Encode(framed)
        return PREFIX + body.chunked(4).joinToString("-")
    }

    fun decode(raw: String): DecodeResult {
        val cleaned = raw.filterNot { it.isWhitespace() || it == '-' }.uppercase()
        if (cleaned.isEmpty()) return DecodeResult.Error(Kind.EMPTY)
        if (cleaned.length < 5 || !cleaned.startsWith("MVIO") || !cleaned[4].isDigit()) {
            return DecodeResult.Error(Kind.NOT_A_CODE)
        }
        if (cleaned[4] != '1') return DecodeResult.Error(Kind.UNKNOWN_VERSION)
        val body = cleaned.substring(5)
        if (body.isEmpty() || body.any { it !in ALPHABET } || body.length % 8 in setOf(1, 3, 6)) {
            return DecodeResult.Error(Kind.BAD_ENCODING)
        }
        val framed = base32Decode(body) ?: return DecodeResult.Error(Kind.BAD_ENCODING)
        if (framed.size < 5) return DecodeResult.Error(Kind.CHECKSUM_MISMATCH)
        val payloadBytes = framed.copyOfRange(0, framed.size - 4)
        val tail = framed.copyOfRange(framed.size - 4, framed.size)
        val storedCrc = ((tail[0].toLong() and 0xFF) shl 24) or
            ((tail[1].toLong() and 0xFF) shl 16) or
            ((tail[2].toLong() and 0xFF) shl 8) or
            (tail[3].toLong() and 0xFF)
        val crc = CRC32()
        crc.update(payloadBytes)
        if (crc.value != storedCrc) return DecodeResult.Error(Kind.CHECKSUM_MISMATCH)
        if (payloadBytes.size > MAX_PAYLOAD_BYTES) return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
        return parsePayload(payloadBytes)
    }

    private fun validatePayload(payload: BackupPayload) {
        require(payload.profileName.isNotEmpty() && payload.profileName.length <= IdentityRules.MAX_NAME_CHARS) {
            "Nama profil pada muatan tidak sah"
        }
        require(payload.profileCreatedAtMs >= 0L) { "Waktu buat profil pada muatan tidak sah" }
        require(payload.contacts.size <= MAX_CONTACTS) { "Kontak pada muatan melebihi batas" }
        for (contact in payload.contacts) {
            require(contact.name.isNotEmpty() && contact.name.length <= IdentityRules.MAX_NAME_CHARS) {
                "Nama kontak pada muatan tidak sah"
            }
            require(contact.friendCode.isNotEmpty() && contact.friendCode.length <= IdentityRules.MAX_CODE_CHARS) {
                "Kode teman pada muatan tidak sah"
            }
        }
    }

    private fun parsePayload(payloadBytes: ByteArray): DecodeResult {
        val text = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(payloadBytes)).toString()
        } catch (e: Exception) {
            return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
        }
        val lines = text.split('\n')
        if (lines.any { it.isEmpty() }) return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)

        val first = lines.first()
        if (!first.startsWith("v=")) return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
        val versionText = first.substring(2)
        if (versionText.isEmpty() || !versionText.all { it.isDigit() }) {
            return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
        }
        val version = versionText.toIntOrNull() ?: return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
        if (version != SUPPORTED_VERSION) return DecodeResult.Error(Kind.UNKNOWN_VERSION)

        var name: String? = null
        var created: Long? = null
        val contacts = mutableListOf<RoomContact>()
        for (line in lines.drop(1)) {
            when {
                line.startsWith("name=") -> {
                    if (name != null) return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
                    name = unescape(line.substring(5)) ?: return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
                }
                line.startsWith("created=") -> {
                    if (created != null) return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
                    val createdText = line.substring(8)
                    if (createdText.isEmpty() || !createdText.all { it.isDigit() }) {
                        return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
                    }
                    created = createdText.toLongOrNull() ?: return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
                }
                line.startsWith("c=") -> {
                    val parts = line.substring(2).split('\t')
                    if (parts.size != 2) return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
                    val contactName = unescape(parts[0]) ?: return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
                    val friendCode = unescape(parts[1]) ?: return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
                    if (contactName.isEmpty() || contactName.length > IdentityRules.MAX_NAME_CHARS) {
                        return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
                    }
                    if (friendCode.isEmpty() || friendCode.length > IdentityRules.MAX_CODE_CHARS) {
                        return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
                    }
                    contacts += RoomContact(contactName, friendCode)
                    if (contacts.size > MAX_CONTACTS) return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
                }
                else -> return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
            }
        }
        val profileName = name ?: return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
        if (profileName.isEmpty() || profileName.length > IdentityRules.MAX_NAME_CHARS) {
            return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
        }
        val createdAt = created ?: return DecodeResult.Error(Kind.DAMAGED_PAYLOAD)
        return DecodeResult.Ok(BackupPayload(profileName, createdAt, contacts))
    }

    // Persen dikodekan dulu supaya urutan penggantian tidak saling menimpa.
    private fun escape(value: String): String = value
        .replace("%", "%25")
        .replace("\t", "%09")
        .replace("\n", "%0A")
        .replace("\r", "%0D")

    /** Balikkan [escape] secara ketat: persen liar atau kode tak dikenal berarti muatan rusak. */
    private fun unescape(value: String): String? {
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch != '%') {
                out.append(ch)
                i += 1
                continue
            }
            if (i + 2 >= value.length) return null
            when (value.substring(i + 1, i + 3)) {
                "25" -> out.append('%')
                "09" -> out.append('\t')
                "0A" -> out.append('\n')
                "0D" -> out.append('\r')
                else -> return null
            }
            i += 3
        }
        return out.toString()
    }

    private fun base32Encode(bytes: ByteArray): String {
        val out = StringBuilder((bytes.size * 8 + 4) / 5)
        var buffer = 0
        var bits = 0
        for (byte in bytes) {
            buffer = (buffer shl 8) or (byte.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                out.append(ALPHABET[(buffer shr bits) and 0x1F])
            }
        }
        if (bits > 0) {
            out.append(ALPHABET[(buffer shl (5 - bits)) and 0x1F])
        }
        return out.toString()
    }

    private fun base32Decode(text: String): ByteArray? {
        val out = mutableListOf<Byte>()
        var buffer = 0
        var bits = 0
        for (ch in text) {
            val value = ALPHABET.indexOf(ch)
            if (value < 0) return null
            buffer = (buffer shl 5) or value
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.add(((buffer shr bits) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }
}
