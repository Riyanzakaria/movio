import java.io.File

plugins {
    alias(libs.plugins.android.library)
    // AGP 9: Kotlin bawaan AGP, tanpa plugin kotlin-android terpisah.
}

// Modul ini memuat runtime provider yang sebelumnya hidup sebagai aplikasi
// pendamping tersendiri: server HTTP lokal + tiga proses host (:ext untuk
// extension CloudStream, :py untuk Python/Kodi, :js untuk JavaScript).
// Seluruhnya kini berjalan sebagai proses di dalam aplikasi utama.
//
// Keys.kt TIDAK ditulis tangan: tugas generateRuntimeKeys membuatnya dari
// keys-template/Keys.kt dengan menanam kunci publik pengujian yang dibuat
// segar tiap build + pin/hibah/kunci repository dari folder keys/ — pola
// yang sama dengan build manual companion sebelumnya.
val runtimeGenDir = layout.buildDirectory.dir("generated/runtimeKeys")
val runtimeGenSrc = layout.buildDirectory.dir("generated/runtimeKeys/src")

val generateRuntimeKeys by tasks.registering {
    description = "Membuat Keys.kt runtime dari template + keystore pengujian segar."
    inputs.dir(file("keys"))
    inputs.file(file("keys-template/Keys.kt"))
    inputs.file(file("signer/Signer.java"))
    // Keypair pengujian memang dibuat segar pada SETIAP build (pola build
    // manual): tugas ini tidak pernah dianggap up-to-date.
    outputs.upToDateWhen { false }

    doLast {
        fun runCmd(cmd: List<String>): String {
            val proc = ProcessBuilder(cmd).start()
            val out = proc.inputStream.readBytes().decodeToString()
            val err = proc.errorStream.readBytes().decodeToString()
            val code = proc.waitFor()
            if (code != 0) throw GradleException("Perintah gagal ($code): ${cmd.joinToString(" ")}\n$err")
            return out
        }
        fun esc(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")

        val genDir = runtimeGenDir.get().asFile
        val ksFile = File(genDir, "poc.p12")
        ksFile.parentFile.mkdirs()
        if (ksFile.exists()) ksFile.delete()

        val jbrBin = File(System.getProperty("java.home"), "bin").absolutePath
        runCmd(listOf(
            "$jbrBin/keytool", "-genkeypair", "-keystore", ksFile.absolutePath,
            "-storetype", "PKCS12", "-alias", "pluginpoc", "-keyalg", "RSA",
            "-keysize", "2048", "-validity", "3650", "-storepass", "pocpass",
            "-dname", "CN=StreamingModular PoC",
        ))
        val signerClasses = File(genDir, "signer-classes")
        signerClasses.mkdirs()
        runCmd(listOf(
            "$jbrBin/javac", "-d", signerClasses.absolutePath,
            file("signer/Signer.java").absolutePath,
        ))
        val pub = runCmd(listOf(
            "$jbrBin/java", "-cp", signerClasses.absolutePath,
            "Signer", "pub", ksFile.absolutePath, "pocpass",
        )).trim()

        // Pin SHA-256 per baris (baris komentar dan baris lain diabaikan).
        val pinLines = file("keys/pins.txt").readLines()
            .filter { it.matches(Regex("^[0-9a-fA-F]{64}$")) }
            .map { it.trim() }
        val pinExpr = if (pinLines.isEmpty()) "emptySet()"
            else pinLines.joinToString(", ", "setOf(", ")") { "\"${esc(it)}\"" }

        // Hibah per pin: "<sha256> network=h1,h2 fixture=<base> scope=<nama>".
        val grantEntries = mutableListOf<String>()
        for (line in file("keys/grants.txt").readLines()) {
            val m = Regex("^([0-9a-fA-F]{64})\\s+(.*)$").find(line) ?: continue
            val rest = m.groupValues[2]
            val net = Regex("network=(\\S+)").find(rest)?.groupValues?.get(1) ?: ""
            val fx = Regex("fixture=(\\S+)").find(rest)?.groupValues?.get(1) ?: ""
            val sc = Regex("scope=(\\S+)").find(rest)?.groupValues?.get(1) ?: ""
            grantEntries += "\"${esc(m.groupValues[1])}\" to GrantSpec(\"${esc(net)}\", \"${esc(fx)}\", \"${esc(sc)}\")"
        }
        val grantExpr = if (grantEntries.isEmpty()) "emptyMap()"
            else grantEntries.joinToString(", ", "mapOf(", ")")

        // Kunci publik per repository: "<repoId> <base64 X.509 RSA>".
        // Dua berkas sumber digabung ke peta yang sama: repo-keys.txt
        // (repository mitra) dan seed-keys.txt (sumber daftar awal milik
        // operator sendiri) — dipisah supaya repo-keys.txt tidak berubah.
        val repoEntries = mutableListOf<String>()
        for (keysFile in listOf("keys/repo-keys.txt", "keys/seed-keys.txt")) {
            val f = file(keysFile)
            if (!f.exists()) continue
            for (line in f.readLines()) {
                val m = Regex("^([A-Za-z0-9._-]+)\\s+(\\S+)$").find(line) ?: continue
                repoEntries += "\"${esc(m.groupValues[1])}\" to \"${esc(m.groupValues[2])}\""
            }
        }
        val repoExpr = if (repoEntries.isEmpty()) "emptyMap()"
            else repoEntries.joinToString(", ", "mapOf(", ")")

        // Klasifikasi per artefak: "<sha256> access=<k> authorization=<k> rights=<k>".
        val classEntries = mutableListOf<String>()
        val classFile = file("keys/classification.txt")
        if (classFile.exists()) {
            for (line in classFile.readLines()) {
                val m = Regex("^([0-9a-fA-F]{64})\\s+(.*)$").find(line) ?: continue
                val rest = m.groupValues[2]
                val acc = Regex("access=(\\S+)").find(rest)?.groupValues?.get(1) ?: ""
                val aut = Regex("authorization=(\\S+)").find(rest)?.groupValues?.get(1) ?: ""
                val rig = Regex("rights=(\\S+)").find(rest)?.groupValues?.get(1) ?: ""
                classEntries += "\"${esc(m.groupValues[1])}\" to ClassificationSpec(\"${esc(acc)}\", \"${esc(aut)}\", \"${esc(rig)}\")"
            }
        }
        val classExpr = if (classEntries.isEmpty()) "emptyMap()"
            else classEntries.joinToString(", ", "mapOf(", ")")

        val jsBridge = (findProperty("jsBridge")?.toString() == "true").toString()

        val generated = file("keys-template/Keys.kt").readText()
            .replace("__PUBKEY__", pub)
            .replace("__PINS__", pinExpr)
            .replace("__GRANTS__", grantExpr)
            .replace("__REPO_KEYS__", repoExpr)
            .replace("__CLASSIFICATION__", classExpr)
            .replace("__JSBRIDGE__", jsBridge)
        val dest = File(runtimeGenSrc.get().asFile, "id/streamingmodular/companion/Keys.kt")
        dest.parentFile.mkdirs()
        dest.writeText(generated)
        logger.lifecycle("Keys.kt runtime dibuat (pubkey ${pub.take(24)}..., ${pinLines.size} pin, ${grantEntries.size} hibah, ${repoEntries.size} kunci repo)")
    }
}

android {
    namespace = "id.movio.runtime"
    compileSdk = 37
    compileSdkMinor = 0

    defaultConfig {
        minSdk = 26
    }

    sourceSets {
        getByName("main") {
            // File biasa, bukan Provider: AGP 9 menolak Provider di SourceSet
            // API. Jalur ini tetap (layout build proyek), dan tugas
            // generateRuntimeKeys terikat ke preBuild di bawah. Didaftarkan
            // ke java DAN kotlin: kompilator Kotlin AGP 9 membaca himpunan
            // sumber kotlin, bukan himpunan java.
            val genSrc = runtimeGenSrc.get().asFile
            java.srcDir(genSrc)
            kotlin.srcDir(genSrc)
        }
    }

    // Aset Chaquopy (.imy) wajib tersimpan tanpa kompresi di dalam APK —
    // pembaca aset runtime Python tidak bisa membukanya bila terkompresi.
    androidResources {
        noCompress += "imy"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

tasks.named("preBuild") { dependsOn(generateRuntimeKeys) }

dependencies {
    testImplementation(libs.junit)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.jackson.core)
    implementation(libs.jackson.databind)
    implementation(libs.jackson.annotations)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.kotlin.reflect)
    implementation(libs.jsoup)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.chaquopy.java)
}
