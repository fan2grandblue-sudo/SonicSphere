plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// v0.16 capture experiment: minimal "source app" that explicitly opts in to AudioPlaybackCapture.
// It is NOT part of Sonic Sphere and is never shipped in the Sonic Sphere APK.
android {
    namespace = "com.sonicsphere.capturelab.source"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sonicsphere.capturelab.source"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.16.0-lab"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}
