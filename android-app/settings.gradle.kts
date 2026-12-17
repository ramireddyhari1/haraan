pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
        // Only for LiveKit's audio routing library (live commentary). Scoped to that one
        // group so nothing else can ever resolve from JitPack.
        maven {
            url = uri("https://jitpack.io")
            content {
                includeGroup("com.github.davidliu")
                // RootEncoder (Apache-2.0): camera → RTMPS for YouTube Live.
                includeGroupByRegex("com\\.github\\.pedroSG94.*")
            }
        }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "Thanna"
include(":app")
include(":partner-app")
