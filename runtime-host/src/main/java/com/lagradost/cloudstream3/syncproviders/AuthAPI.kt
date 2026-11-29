package com.lagradost.cloudstream3.syncproviders

/** Pengguna terautentikasi (subset host dari AuthAPI resmi). */
data class AuthUser(val id: String? = null, val name: String? = null)

data class AuthToken(val accessToken: String? = null, val refreshToken: String? = null, val expiresIn: Long? = null)

data class AuthData(val user: AuthUser, val token: AuthToken)

data class AuthPinData(
    val deviceCode: String,
    val userCode: String,
    val verificationUrl: String,
    val expiresIn: Int,
    val interval: Int
)

data class AuthLoginRequirement(
    val password: Boolean = false,
    val username: Boolean = false,
    val email: Boolean = false,
    val server: Boolean = false
)

data class AuthLoginResponse(
    val password: String?,
    val username: String?,
    val email: String?,
    val server: String?
)

/**
 * Kelas autentikasi stateless (padanan syncproviders.AuthAPI).
 * Subset host: hanya tipe data + permukaan nama; alur login interaktif
 * adalah tanggung jawab aplikasi utama, bukan companion.
 */
abstract class AuthAPI {
    open var name: String = "NONE"
    var sourcePlugin: String? = null
}
