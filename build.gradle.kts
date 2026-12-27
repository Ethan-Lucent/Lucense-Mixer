import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    kotlin("plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
}

val mixerVersion = providers.gradleProperty("mixerVersion").get()
val mixerPackageVersion = providers.gradleProperty("mixerPackageVersion").get()

group = "com.lucense.mixer"
version = mixerVersion

repositories {
    mavenCentral()
    maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
    google()
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)

    implementation("com.googlecode.soundlibs:mp3spi:1.9.5.4")
    implementation("com.googlecode.soundlibs:vorbisspi:1.0.3.3")
    implementation("org.jflac:jflac-codec:1.5.2")
    implementation("org.json:json:20240303")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")

    testImplementation(kotlin("test-junit5"))
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = false
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

compose.desktop {
    application {
        mainClass = "com.lucense.mixer.MainKt"
        jvmArgs("-Dlucense.mixer.version=$mixerVersion")

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb, TargetFormat.Rpm)
            packageName = "Lucense-Mixer"
            packageVersion = mixerPackageVersion
            description = "Effortless Mix & Master Studio for Windows and Linux"
            copyright = "Copyright (c) 2026 Ethan Lucent"
            vendor = "Ethan Lucent"
            licenseFile.set(project.file("LICENSE"))

            modules("java.desktop", "java.logging", "java.prefs", "jdk.unsupported")

            windows {
                shortcut = true
                menu = true
                menuGroup = "Lucense Mixer"
                perUserInstall = true
                dirChooser = true
                upgradeUuid = "9f42b6c1-6e3a-4b12-9c84-51a2e7d08314"
                iconFile.set(project.file("src/main/resources/icon.ico"))
            }

            linux {
                menuGroup = "Audio;AudioVideo;"
                debMaintainer = "Ethan Lucent"
                rpmLicenseType = "MIT"
                iconFile.set(project.file("src/main/resources/icon.png"))
            }
        }
    }
}
