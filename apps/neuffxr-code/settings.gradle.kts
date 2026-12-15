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

// The app module needs the Android SDK and the PICO Spatial SDK. Set NEUFFXR_CORE_ONLY=1
// to build and test only the core module where those are not available.
if (System.getenv("NEUFFXR_CORE_ONLY") == null) {
    include(":app")
}
