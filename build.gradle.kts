// Movio — root build file. Versi plugin dipin di gradle/libs.versions.toml.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    // AGP 9: dukungan Kotlin bawaan — plugin org.jetbrains.kotlin.android
    // TIDAK diterapkan lagi di modul Android.
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
