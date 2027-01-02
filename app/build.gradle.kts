import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing. Values come from keystore.properties (project root, git-ignored)
// or from environment variables (CI secrets). No secret is stored in a versioned file.
// Without them, assembleRelease still works and produces an unsigned APK.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        FileInputStream(keystorePropertiesFile).use { load(it) }
    }
}

fun signingValue(propertyName: String, envName: String): String? =
    (keystoreProperties.getProperty(propertyName) ?: System.getenv(envName))?.trim()?.takeIf { it.isNotEmpty() }

val releaseStorePath = signingValue("storeFile", "RELEASE_KEYSTORE_FILE")
val releaseStorePassword = signingValue("storePassword", "RELEASE_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "RELEASE_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "RELEASE_KEY_PASSWORD")
val releaseKeystoreFile = releaseStorePath?.let { rootProject.file(it) }
val hasReleaseSigning = releaseKeystoreFile != null && releaseKeystoreFile.isFile &&
    releaseStorePassword != null && releaseKeyAlias != null && releaseKeyPassword != null

android {
    namespace = "com.sonicsphere"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sonicsphere"
        minSdk = 29
        targetSdk = 35
        versionCode = 49
        versionName = "0.42.0-alpha01"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            // x86_64 for the emulator + arm64-v8a for physical devices (ONNX Runtime native libs).
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
        release {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else null
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // v0.16: the release APK targets 64-bit ARM (Pixel 6a and current phones). Keeping
            // armeabi-v7a/x86 would add ~26 MB of ONNX Runtime libraries for a negligible audience.
            ndk { abiFilters += listOf("arm64-v8a") }
        }
    }

    androidResources {
        // CLAP2-M ONNX model is memory-mapped from the APK asset: it must stay un-compressed.
        noCompress += listOf("onnx")
    }

    sourceSets {
        // Instrumented tests read the JVM parity references (src/test/resources/musicai) from test assets.
        getByName("androidTest").assets.srcDirs("src/test/resources")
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
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/AL2.0",
                "META-INF/LGPL2.1"
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // v0.5 music player: decoding/transport (Media3 ExoPlayer, Apache-2.0) and media session.
    // The DSP itself remains the original Kotlin EngineCore, inserted as an ExoPlayer AudioProcessor.
    implementation("androidx.media3:media3-exoplayer:1.9.5")
    implementation("androidx.media3:media3-session:1.9.5")

    // v0.11 real on-device AI: YAMNet TFLite (Apache 2.0) for AudioSet tag / musical-mood inference.
    // Runs off the audio thread inside AiAnalysisHost; the model file ships in assets/ (no INTERNET permission).
    implementation("org.tensorflow:tensorflow-lite:2.16.1")

    // v0.16 real on-device music-emotion model: CLAP2-M audio tower (int8 ONNX, Apache-2.0) and
    // emotion42 heads (CC-BY-4.0, pure Kotlin). ONNX Runtime Android (MIT) runs off the audio thread.
    // onnxruntime-mobile:1.18.0 was evaluated first but has no zero-copy ByteBuffer session loading;
    // onnxruntime-android is the maintained line (ByteBuffer mmap of the 68.6 MB APK asset).
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")

    // Unit tests run on the JVM; org.json is provided by Android at runtime
    // and by this artifact in JVM tests.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    // v0.35 JVM-test-only decoders (NOT packaged in the APK; Android path uses MediaExtractor/MediaCodec)
    testImplementation("com.googlecode.soundlibs:jlayer:1.0.1.4")
    testImplementation("de.sfuhrm:jaad:0.8.7")

    // Instrumented tests (emulator API 35): real CLAP2-M ONNX inference through the Android path.
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    // v0.20: real Compose UI tests of the SMART Immersive 2.0 panel (emulator/device).
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
