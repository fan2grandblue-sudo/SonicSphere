pluginManagement {
    repositories {
        google()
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

rootProject.name = "SonicSphere"
include(":app")
// v0.16 external capture experiment: isolated prototype apps, not part of the Sonic Sphere APK.
include(":capturelab", ":capturelab-source")
