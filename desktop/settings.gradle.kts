// The Windows desktop app is its own Gradle build, so it never touches the Android build.
// Build it from the repo root with:  ./gradlew -p desktop run   (or packageMsi on Windows)
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}
rootProject.name = "ai-buddy-desktop"
