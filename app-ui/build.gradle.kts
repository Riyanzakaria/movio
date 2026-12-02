import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    // AGP 9: Kotlin bawaan AGP; yang ditambahkan hanya plugin compiler Compose.
    alias(libs.plugins.kotlin.compose)
}

// Tanda tangan rilis dibaca dari berkas properti di LUAR repo; jalurnya
// diberikan lewat -PmovioSigningProps=<berkas> atau variabel lingkungan
// MOVIO_SIGNING_PROPS. Isi berkas: storeFile, storePassword, keyAlias,
// keyPassword. Tanpa berkas itu build rilis tetap terakit (tak
// bertanda tangan) — kunci rilis tidak pernah disimpan di dalam repo.
// CATATAN: Properties dirujuk lewat import eksplisit di atas, BUKAN nama
// penuh java.util.Properties — di skrip Kotlin DSL, aksesor ekstensi
// `java` dari plugin Java membayangi paket java.* sehingga nama penuh
// gagal dikompilasi ("Unresolved reference 'util'").
val movioSigningProps = Properties().apply {
    val path = providers.gradleProperty("movioSigningProps").orNull
        ?: System.getenv("MOVIO_SIGNING_PROPS")
    if (path != null) {
        val f = file(path)
        if (f.exists()) f.inputStream().use { load(it) }
    }
}
val movioHasReleaseSigning = movioSigningProps.getProperty("storeFile") != null

val movioTmdbApiKey: String = run {
    val propKey = providers.gradleProperty("tmdbApiKey").orNull
    val propsPath = providers.gradleProperty("movioTmdbProps").orNull
        ?: System.getenv("MOVIO_TMDB_PROPS")
    val fileKey = propsPath?.let { file(it) }?.takeIf { it.exists() }?.let { f ->
        Properties().apply { f.inputStream().use { load(it) } }.getProperty("apiKey")
    }
    val envKey = System.getenv("TMDB_API_KEY")
    (propKey ?: fileKey ?: envKey ?: "")
        .trim()
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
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
        // Alamat sumber daftar awal (seed), dipisah ";" — dicoba berurutan
        // saat bootstrap. Dua alamat menunjuk sumber yang sama lewat dua
        // jalur penerbitan, jadi satu jalur padam tidak mengosongkan
        // aplikasi. Hosting sumbernya sendiri adalah keputusan pemilik
        // proyek; alamat ini adalah tempat yang akan ia pakai.
        buildConfigField(
            "String",
            "SEED_SOURCES",
            "\"https://raw.githubusercontent.com/Riyanzakaria/movio-seed/main/seed.json;" +
                "https://cdn.jsdelivr.net/gh/Riyanzakaria/movio-seed@main/seed.json\"",
        )
        buildConfigField("String", "TMDB_API_KEY", "\"$movioTmdbApiKey\"")
    }

    signingConfigs {
        if (movioHasReleaseSigning) {
            create("release") {
                storeFile = file(movioSigningProps.getProperty("storeFile"))
                storePassword = movioSigningProps.getProperty("storePassword")
                keyAlias = movioSigningProps.getProperty("keyAlias")
                keyPassword = movioSigningProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8 penuh: susut + obfuskasi. Aturan nama yang dipertahankan
            // ada di proguard-rules.pro (permukaan plugin & jembatan JNI
            // adalah kontrak nama runtime — lihat dok. 65).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (movioHasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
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
            // Bangku: sumber daftar awal di-host di mesin bangku yang sama
            // (10.0.2.2 = host dari sudut pandang emulator), dua alamat
            // pada dua port supaya jalur cadangan ikut terbukti.
            buildConfigField(
                "String",
                "SEED_SOURCES",
                "\"http://10.0.2.2:18081/seed.json;http://10.0.2.2:18082/seed.json\"",
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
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
// kotlin-stdlib-jdk7/jdk8 juga disingkirkan: sejak Kotlin 1.8 keduanya
// artefak penerus kosong yang isinya sudah melebur ke kotlin-stdlib, dan
// simpul constraint warisan 1.8.0-nya merusak serialisasi hasil resolusi
// graf runtime rilis di Gradle 9.3.1 (collect*ReleaseDependencies mati
// dengan "Corrupt serialized resolution result"). Lihat dok. 65.
configurations.configureEach {
    exclude(group = "org.jetbrains", module = "annotations-java5")
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk7")
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk8")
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
