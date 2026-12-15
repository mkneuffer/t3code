pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        maven {
            name = "PicoSpatial"
            url = uri("https://artifact.bytedance.com/repository/Volcengine")
        }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        google()
        maven {
            name = "PicoSpatial"
            url = uri("https://artifact.bytedance.com/repository/Volcengine")
        }
    }
}

rootProject.name = "neuffxr-code"

include(":core")
include(":app")
