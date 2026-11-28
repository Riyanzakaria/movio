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

// Struktur modul sesuai blueprint (dok. 14) & rencana WP0 (dok. 27):
// app-ui -> domain -> provider-core, plus jembatan companion-client & http-adapters.
// js-bridge TIDAK dibuat (ADR-005).
include(":app-ui")
include(":domain")
include(":provider-core")
include(":companion-client")
include(":http-adapters")
