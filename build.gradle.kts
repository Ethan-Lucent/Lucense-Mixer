import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.PosixFilePermission
import java.security.MessageDigest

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

val buildingOnLinux = System.getProperty("os.name").lowercase().contains("linux")
val buildingOnWindows = System.getProperty("os.name").lowercase().contains("windows")

fun releasePlatform(): String {
    val arch = System.getProperty("os.arch").lowercase()
    require(arch in setOf("amd64", "x86_64", "x64")) { "Delta manifests are supported on x64 only (got $arch)" }
    return when {
        buildingOnLinux -> "linux-x64"
        buildingOnWindows -> "windows-x64"
        else -> error("Delta manifests are supported on Linux/Windows x64 only.")
    }
}

/** Writes Lucense-Mixer-<version>-<platform>-manifest.json for the in-app delta updater. */
abstract class AppManifest : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val image: DirectoryProperty

    @get:Input
    abstract val version: Property<String>

    @get:Input
    abstract val platform: Property<String>

    @get:OutputFile
    abstract val manifest: RegularFileProperty

    @TaskAction
    fun write() {
        val root = image.get().asFile.toPath()
        val platformName = platform.get()
        val versionName = version.get()
        class Entry(val path: String, val file: Path, val size: Long, val exec: Boolean)
        val entries = ArrayList<Entry>()
        Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (!attrs.isRegularFile) return FileVisitResult.CONTINUE
                val exec = platformName == "linux-x64" &&
                    PosixFilePermission.OWNER_EXECUTE in Files.getPosixFilePermissions(file)
                entries += Entry(root.relativize(file).joinToString("/"), file, attrs.size(), exec)
                return FileVisitResult.CONTINUE
            }
            override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = throw exc
        })
        entries.sortBy { it.path }

        fun quoted(text: String): String {
            val out = StringBuilder("\"")
            for (c in text) when {
                c == '"' -> out.append("\\\"")
                c == '\\' -> out.append("\\\\")
                c < ' ' -> out.append("\\u%04x".format(c.code))
                else -> out.append(c)
            }
            return out.append('"').toString()
        }

        val buffer = ByteArray(1 shl 20)
        val target = manifest.get().asFile
        target.parentFile.mkdirs()
        target.bufferedWriter(Charsets.UTF_8).use { json ->
            json.write("{\"version\":${quoted(versionName)},\"platform\":${quoted(platformName)},")
            json.write("\"zip\":${quoted("Lucense-Mixer-$versionName-$platformName.zip")},\"prefix\":\"Lucense-Mixer/\",\n\"files\":[\n")
            entries.forEachIndexed { index, entry ->
                val digest = MessageDigest.getInstance("SHA-256")
                Files.newInputStream(entry.file).use { input ->
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        digest.update(buffer, 0, n)
                    }
                }
                val sha = digest.digest().joinToString("") { "%02x".format(it) }
                json.write("{\"path\":${quoted(entry.path)},\"size\":${entry.size},\"sha256\":\"$sha\",\"exec\":${entry.exec}}")
                json.write(if (index < entries.size - 1) ",\n" else "\n")
            }
            json.write("]}\n")
        }
        logger.lifecycle("${target.name}: ${entries.size} files")
    }
}

tasks.register<AppManifest>("appManifest") {
    description = "Writes the per-file delta manifest read by the in-app auto-updater."
    group = "distribution"
    dependsOn("createDistributable")
    image.set(layout.buildDirectory.dir("compose/binaries/main/app/Lucense-Mixer"))
    version.set(mixerVersion)
    platform.set(providers.provider { releasePlatform() })
    manifest.set(layout.buildDirectory.file(platform.map { "release/Lucense-Mixer-$mixerVersion-$it-manifest.json" }))
}

if (buildingOnLinux) {
    tasks.register<Zip>("appZip") {
        description = "Zips the Linux app image with per-file entries for HTTP Range delta updates."
        group = "distribution"
        dependsOn("createDistributable")
        archiveFileName.set("Lucense-Mixer-$mixerVersion-linux-x64.zip")
        destinationDirectory.set(layout.buildDirectory.dir("release"))
        entryCompression = ZipEntryCompression.DEFLATED
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
        from(layout.buildDirectory.dir("compose/binaries/main/app/Lucense-Mixer")) { into("Lucense-Mixer") }
        includeEmptyDirs = false
    }
}
