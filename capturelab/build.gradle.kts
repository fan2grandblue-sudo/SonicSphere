plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// v0.16 capture/remplacement experiment. Standalone lab app (no dependency on :app, never shipped
// in the Sonic Sphere APK). No AndroidX dependency: plain framework Activity/Service/Views.
android {
    namespace = "com.sonicsphere.capturelab"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sonicsphere.capturelab"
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
