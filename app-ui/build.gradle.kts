plugins {
    alias(libs.plugins.android.application)
    // AGP 9: Kotlin bawaan AGP; yang ditambahkan hanya plugin compiler Compose.
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "id.movio.app"
    // API 37 kini hanya diterbitkan Google sebagai platform minor 37.0
    // (paket platforms;android-37 polos sudah ditarik dari repositori SDK);
    // compileSdkMinor=0 adalah padanan persis compileSdk 37.
    compileSdk = 37
    compileSdkMinor = 0

    defaultConfig {
        applicationId = "id.movio.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    flavorDimensions += "channel"
    productFlavors {
        create("standard") {
            dimension = "channel"
            isDefault = true
        }
        // Varian bangku uji: membawa aset provider bukti di src/bench/assets
        // dan mengimpornya saat registri kosong, supaya pemasangan bersih
        // bisa langsung dicoba di perangkat tanpa langkah impor dari luar.
        create("bench") {
            dimension = "channel"
        }
    }

    buildFeatures {
        compose = true
    }

    // Pustaka native runtime (Chaquopy, QuickJS) diekstrak saat pemasangan —
    // cara paling andal memuat .so dari APK di semua perangkat.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Kotlin bawaan AGP 9 mengikuti target Java 17 di atas.
}

// Satu-satunya salinan anotasi JetBrains yang boleh ada di classpath akhir
// adalah org.jetbrains:annotations yang baru; annotations-java5 lama
// (dibawa salah satu dependensi runtime) menduplikat kelas yang sama persis.
configurations.configureEach {
    exclude(group = "org.jetbrains", module = "annotations-java5")
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":companion-client"))
    implementation(project(":http-adapters"))
    implementation(project(":runtime-host"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.okhttp)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
