plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Tanpa jvmToolchain: PC pembangunan hanya punya JBR 25 (daemon Gradle),
// toolchain 17 tidak tersedia. Target bytecode tetap 17.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    api(project(":provider-core"))
    testImplementation(libs.junit)
}
