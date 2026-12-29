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

rootProject.name = "KlearJournal"

include(":app")
include(":core:model")
include(":core:rust-bridge")
include(":core:data")
include(":core:ui")
include(":feature:timeline")
include(":feature:calendar")
include(":feature:editor")
include(":feature:settings")
