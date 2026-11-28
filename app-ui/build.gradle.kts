plugins {
    alias(libs.plugins.android.application)
    // AGP 9: Kotlin bawaan AGP; yang ditambahkan hanya plugin compiler Compose.
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "id.movio.app"
    // API 37 kini hanya diterbitkan Google sebagai platform minor 37.0
    // (paket platforms;android-37 polos sudah ditarik dari repositori SDK);
    // compileSdkMinor=0 adalah padanan persis compileSdk 37 WP0 (dok. 38).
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

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Kotlin bawaan AGP 9 mengikuti target Java 17 di atas.
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":companion-client"))
    implementation(project(":http-adapters"))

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

    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
