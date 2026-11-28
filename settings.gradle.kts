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
// companion-client & http-adapters. Ekosistem JavaScript berjalan lewat
// companion, jadi tidak ada modul js-bridge di aplikasi utama.
include(":app-ui")
include(":domain")
include(":provider-core")
include(":companion-client")
include(":http-adapters")
