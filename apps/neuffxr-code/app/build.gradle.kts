import java.net.URI
import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

// Signing material stays out of git. See README, "Signing a release".
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}

android {
    namespace = "com.mkneuffer.neuffxrcode"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mkneuffer.neuffxrcode"
        minSdk = 35
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters.add("arm64-v8a") }
        // The demo's reply relay (see relay/README.md). An address, not a secret. Empty = scripted replies only.
        resValue("string", "relay_url", (project.findProperty("relayUrl") as String?).orEmpty())
    }

    signingConfigs {
        if (keystoreProperties.containsKey("storeFile")) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

// About shows the repository's NOTICE, so the APK always carries the same text.
val noticeRes = layout.buildDirectory.dir("generated/notice/res")
val copyNotice = tasks.register<Copy>("copyNotice") {
    from(rootProject.file("NOTICE"))
    into(noticeRes.map { it.dir("raw") })
    rename { "notice.txt" }
}
android.sourceSets["main"].res.srcDir(noticeRes)
tasks.named("preBuild") { dependsOn(copyNotice) }

// Voice replies are transcribed on the device. The speech model is data, not source: it is
// fetched once at build time, checked against its hash, and packaged as an asset.
abstract class FetchSpeechModel : DefaultTask() {
    @get:Input abstract val url: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:Input abstract val rootFolder: Property<String>
    @get:OutputDirectory abstract val assets: DirectoryProperty
    @get:Internal abstract val archive: RegularFileProperty
    @get:Inject abstract val files: FileSystemOperations
    @get:Inject abstract val archives: ArchiveOperations

    @TaskAction
    fun fetch() {
        val zip = archive.get().asFile
        if (!zip.exists()) {
            zip.parentFile.mkdirs()
            URI(url.get()).toURL().openStream().use { input -> zip.outputStream().use(input::copyTo) }
        }
        val digest = MessageDigest.getInstance("SHA-256")
        zip.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { byte -> String.format("%02x", byte) }
        if (actual != sha256.get()) {
            zip.delete()
            throw GradleException("Speech model hash mismatch: expected ${sha256.get()}, got $actual")
        }
        val root = rootFolder.get()
        files.sync {
            from(archives.zipTree(zip)) { eachFile { path = path.removePrefix("$root/") } }
            includeEmptyDirs = false
            into(assets.dir("speech-model"))
        }
    }
}

val speechAssets = layout.buildDirectory.dir("generated/speech/assets")
val fetchSpeechModel = tasks.register<FetchSpeechModel>("fetchSpeechModel") {
    url = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"
    sha256 = "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498"
    rootFolder = "vosk-model-small-en-us-0.15"
    archive = layout.buildDirectory.file("downloads/speech-model.zip")
    assets = speechAssets
    // -PskipSpeechModel builds without the model and without the download; the app then offers no Speak.
    onlyIf { !project.hasProperty("skipSpeechModel") }
}
android.sourceSets["main"].assets.srcDir(speechAssets)
tasks.named("preBuild") { dependsOn(fetchSpeechModel) }

dependencies {
    implementation(project(":core"))
    implementation(libs.vosk.android)
    implementation(libs.okhttp)
    implementation(libs.coroutines.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.spatial.bom))
    implementation(libs.spatial.core)
    implementation(libs.spatial.ui.platform)
    implementation(libs.spatial.ui.foundation)
    implementation(libs.spatial.ui.design)
    implementation(libs.spatial.sense)
    implementation(libs.spatial.tracking)
}

// The PICO SDK ships its own builds of these Compose libraries.
configurations.all {
    resolutionStrategy {
        exclude("androidx.compose.ui", "ui")
        exclude("androidx.compose.ui", "ui-graphics")
        exclude("androidx.compose.ui", "ui-text")
        exclude("androidx.compose.foundation", "foundation")
    }
}
