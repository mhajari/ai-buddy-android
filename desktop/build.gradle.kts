import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.1.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0"
    id("org.jetbrains.compose") version "1.7.3"
}

group = "com.aibuddy"
version = "1.3.0"

// Runs on the JDK that builds it (17 in CI); bytecode stays Java 17 compatible.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

// Shared with the Android apps: the Claude brain and the animated character.
val core = "../core/src"
sourceSets {
    main {
        kotlin.srcDir("$core/main/java/com/aibuddy/assistant/brain")
        kotlin.srcDir("$core/main/java/com/aibuddy/assistant/ui")
    }
    test {
        kotlin.srcDir("$core/test/java/com/aibuddy/assistant/brain")
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("com.anthropic:anthropic-java:3.21.0")
    implementation("org.json:json:20240303")

    testImplementation("junit:junit:4.13.2")
}

compose.desktop {
    application {
        mainClass = "com.aibuddy.desktop.MainKt"
        jvmArgs += listOf("-Dfile.encoding=UTF-8")

        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "AI Buddy"
            packageVersion = project.version.toString()
            description = "AI Buddy voice assistant"
            vendor = "AI Buddy"
            includeAllModules = true

            windows {
                iconFile.set(project.file("icon/buddy.ico"))
                menu = true
                menuGroup = "AI Buddy"
                shortcut = true
                perUserInstall = true // installs without admin rights
                dirChooser = false
                // Never change: lets new versions upgrade the installed one in place.
                upgradeUuid = "6c3c4f0e-5d1a-4b8e-9a51-2f7d1b9e4a10"
            }
            linux { iconFile.set(project.file("icon/buddy.png")) }
        }
    }
}
