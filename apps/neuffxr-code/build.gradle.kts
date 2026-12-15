// Plugins are declared once here so every module shares one Kotlin plugin, and each module
// applies only what it needs, so the plain-Kotlin core module can be built and tested on a
// machine that has no Android SDK (see settings.gradle.kts).
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.compiler) apply false
}
