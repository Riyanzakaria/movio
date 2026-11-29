pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Movio"

// Struktur modul: app-ui -> domain -> provider-core, plus jembatan
// companion-client & http-adapters. Runtime provider (host CloudStream,
// Python, dan JavaScript) tinggal di modul runtime-host dan berjalan sebagai
// proses-proses terpisah di dalam aplikasi yang sama, jadi tidak ada modul
// js-bridge di lapisan UI.
include(":app-ui")
include(":domain")
include(":provider-core")
include(":companion-client")
include(":http-adapters")
include(":runtime-host")
