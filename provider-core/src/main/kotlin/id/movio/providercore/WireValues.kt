package id.movio.providercore

/**
 * Nilai kabel (wire) enum provider-core — persis string pada implementasi Node
 * kanonik (src/universal/registry.js), supaya record, laporan status, dan log
 * Kotlin dapat dibandingkan satu-satu dengan padanan Node-nya.
 */

val TechnicalClass.wire: String
    get() = when (this) {
        TechnicalClass.Compatible -> "Compatible"
        TechnicalClass.CompatibleWithAdapter -> "Compatible with Adapter"
        TechnicalClass.RequiresRuntime -> "Requires Runtime"
        TechnicalClass.RequiresDependencies -> "Requires Dependencies"
        TechnicalClass.MetadataOnly -> "Metadata Only"
        TechnicalClass.Unsupported -> "Unsupported"
    }

fun technicalClassFromWire(value: String): TechnicalClass? = when (value) {
    "Compatible" -> TechnicalClass.Compatible
    "Compatible with Adapter" -> TechnicalClass.CompatibleWithAdapter
    "Requires Runtime" -> TechnicalClass.RequiresRuntime
    "Requires Dependencies" -> TechnicalClass.RequiresDependencies
    "Metadata Only" -> TechnicalClass.MetadataOnly
    "Unsupported" -> TechnicalClass.Unsupported
    else -> null
}

val ProofStage.wire: String
    get() = when (this) {
        ProofStage.Analyzed -> "ANALYZED"
        ProofStage.Imported -> "IMPORTED"
        ProofStage.Loaded -> "LOADED"
        ProofStage.Executed -> "EXECUTED"
        ProofStage.Resolved -> "RESOLVED"
        ProofStage.PlaybackVerified -> "PLAYBACK VERIFIED"
    }

val SecurityStatus.wire: String
    get() = when (this) {
        SecurityStatus.Passed -> "passed"
        SecurityStatus.PendingReview -> "pending"
    }

fun securityStatusFromWire(value: String): SecurityStatus =
    if (value == "passed") SecurityStatus.Passed else SecurityStatus.PendingReview

val AccessControl.wire: String
    get() = when (this) {
        AccessControl.Public -> "public"
        AccessControl.AuthenticationRequired -> "authentication-required"
        AccessControl.Paywall -> "paywall"
        AccessControl.Drm -> "drm"
        AccessControl.Restricted -> "restricted"
    }

fun accessControlFromWire(value: String): AccessControl? = when (value) {
    "public" -> AccessControl.Public
    "authentication-required" -> AccessControl.AuthenticationRequired
    "paywall" -> AccessControl.Paywall
    "drm" -> AccessControl.Drm
    "restricted" -> AccessControl.Restricted
    else -> null
}

val ContentRights.wire: String
    get() = when (this) {
        ContentRights.Verified -> "verified"
        ContentRights.Unknown -> "unknown"
        ContentRights.Restricted -> "restricted"
        ContentRights.Prohibited -> "prohibited"
    }

fun contentRightsFromWire(value: String): ContentRights? = when (value) {
    "verified" -> ContentRights.Verified
    "unknown" -> ContentRights.Unknown
    "restricted" -> ContentRights.Restricted
    "prohibited" -> ContentRights.Prohibited
    else -> null
}

val LegacyAuthorizationClass.wire: String
    get() = when (this) {
        LegacyAuthorizationClass.Verified -> "verified"
        LegacyAuthorizationClass.Declared -> "declared"
        LegacyAuthorizationClass.PublicRepository -> "public-repository"
        LegacyAuthorizationClass.Unknown -> "unknown"
        LegacyAuthorizationClass.Restricted -> "restricted"
    }

fun legacyAuthorizationFromWire(value: String): LegacyAuthorizationClass? = when (value) {
    "verified" -> LegacyAuthorizationClass.Verified
    "declared" -> LegacyAuthorizationClass.Declared
    "public-repository" -> LegacyAuthorizationClass.PublicRepository
    "unknown" -> LegacyAuthorizationClass.Unknown
    "restricted" -> LegacyAuthorizationClass.Restricted
    else -> null
}
