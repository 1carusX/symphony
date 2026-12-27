import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.time.Duration

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    jvm()

    jvmToolchain(21)

    sourceSets {
        val jvmMain by getting {
            dependencies {
                implementation(project(":core"))
                implementation(project(":i18n"))
                implementation(project(":shared-ui"))
                implementation(compose.desktop.currentOs)
                implementation(compose.material3)
                implementation(compose.materialIconsExtended)
                implementation(libs.jaudiotagger)
                implementation(libs.kotlinx.coroutines.core)
                implementation("uk.co.caprica:vlcj:4.12.1")
            }
        }
        val jvmTest by getting {
            dependencies {
                implementation(libs.junit.jupiter)
                runtimeOnly(libs.junit.platform.launcher)
            }
        }
    }
}

val desktopIcons = tasks.register<DesktopIcons>("desktopIcons") {
    source.set(rootProject.layout.projectDirectory.file("media/icon.png"))
    destination.set(layout.buildDirectory.dir("desktop-icons"))
}

val desktopOs = when {
    System.getProperty("os.name").startsWith("Windows") -> "windows"
    System.getProperty("os.name").startsWith("Mac") -> "macos"
    else -> "linux"
}
val desktopArch = when (val arch = System.getProperty("os.arch")) {
    "x86_64", "amd64" -> "x64"
    "aarch64", "arm64" -> "arm64"
    else -> arch
}
val runtimeTarget = "$desktopOs-$desktopArch"
val desktopResources = layout.buildDirectory.dir("desktop-resources")
val bundledVlc = desktopOs != "linux"
val prepareVlcRuntime = tasks.register<Exec>("prepareVlcRuntime") {
    group = "distribution"
    description = "校验并提取当前架构的 VideoLAN 音频运行库"
    onlyIf { bundledVlc }
    inputs.files("packaging/vlc_runtime.py", "packaging/vlc-checksums.sha256", "packaging/VLC-NOTICES.md")
    inputs.files("packaging/legal/GPL-2.txt", "packaging/legal/LGPL-2.1.txt")
    inputs.property("target", runtimeTarget)
    outputs.dir(desktopResources.map { it.dir("$runtimeTarget/vlc-runtime") })
    val python = providers.gradleProperty("desktopPython").getOrElse(if (desktopOs == "windows") "python" else "python3")
    commandLine(python, "packaging/vlc_runtime.py", runtimeTarget, "--build-dir", layout.buildDirectory.get().asFile)
    if (gradle.startParameter.isOffline) args("--offline")
}

compose.desktop {
    application {
        mainClass = "io.github.zyrouge.symphony.desktop.MainKt"
        jvmArgs += listOf("--enable-native-access=ALL-UNNAMED")

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.AppImage, TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Dmg)
            packageVersion = "0.1.0"
            if (bundledVlc) {
                packageName = "Symphony"
                appResourcesRootDir.set(desktopResources)
            }

            linux {
                packageName = "symphony-desktop"
                debMaintainer = "zyrouge@github"
                iconFile.set(desktopIcons.flatMap { it.destination.file("symphony.png") })
            }
            windows {
                iconFile.set(desktopIcons.flatMap { it.destination.file("symphony.ico") })
                menu = true
                menuGroup = "Symphony"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "bbe7e6e1-82fb-4016-98a3-986526fdbe10"
            }
            macOS {
                // JDK 25 的 jpackage 会校验 --app-version，首段不能为 0。
                packageVersion = "1.0.0"
                iconFile.set(desktopIcons.flatMap { it.destination.file("symphony.icns") })
                bundleID = "io.github.zyrouge.symphony.desktop"
                appCategory = "public.app-category.music"
            }
        }

        buildTypes.release.proguard {
            obfuscate.set(false)
        }
    }
}

if (bundledVlc) {
    tasks.matching { it.name == "prepareAppResources" || it.name == "prepareReleaseAppResources" }.configureEach {
        dependsOn(prepareVlcRuntime)
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    timeout.set(Duration.ofMinutes(15))
    if (providers.gradleProperty("desktopCi").orNull == "true") {
        testLogging.exceptionFormat = TestExceptionFormat.FULL
        systemProperty("symphony.requireVlc", "true")
        systemProperty("symphony.vlc.dummy", "true")
        if (bundledVlc) {
            dependsOn(prepareVlcRuntime)
            val resources = desktopResources.get().dir(runtimeTarget).asFile
            inputs.dir(resources)
            systemProperty("compose.application.resources.dir", resources)
        }
    }
}

tasks.register<JavaExec>("smokeUi") {
    group = "verification"
    description = "Opens the desktop window, clicks the first track and captures evidence screenshots."
    val testCompilation = kotlin.targets.getByName("jvm").compilations.getByName("test")
    classpath = files(testCompilation.output.allOutputs, testCompilation.runtimeDependencyFiles)
    mainClass.set("io.github.zyrouge.symphony.desktop.ui.DesktopUiSmokeKt")
    val uiSmokeDir = (findProperty("uiSmokeDir") as String?) ?: "$rootDir/app/src/test/resources"
    val evidence = (findProperty("uiSmokeEvidenceDir") as String?) ?: "$rootDir/.omo/evidence/symphony-d3"
    args(uiSmokeDir, evidence)
    // 冒烟测试使用独立的曲库与会话，不能覆盖用户的正常配置。
    environment("SYMPHONY_DATA_HOME", file(evidence).absolutePath)
}

tasks.register<JavaExec>("smokePlayback") {
    group = "verification"
    description = "Plays the bundled mp3 fixture through the vlcj backend for manual output checks."
    val testCompilation = kotlin.targets.getByName("jvm").compilations.getByName("test")
    classpath = files(testCompilation.output.allOutputs, testCompilation.runtimeDependencyFiles)
    mainClass.set("io.github.zyrouge.symphony.desktop.player.PlayerSmokeKt")
    (findProperty("vlcPath") as String?)?.let { systemProperty("symphony.vlc.path", it) }
    args("$rootDir/app/src/test/resources/audio.mp3")
}

tasks.register("test") {
    group = "verification"
    description = "Alias for jvmTest, matching the plain JVM module convention."
    dependsOn("jvmTest")
}

tasks.register("patchDebDependencies") {
    group = "distribution"
    description = "Appends the runtime VLC dependencies that jpackage cannot detect to the deb control file."
    dependsOn("packageDeb")
    doLast {
        val debDir = layout.buildDirectory.dir("compose/binaries/main/deb").get().asFile
        val deb = debDir.listFiles()?.firstOrNull { it.extension == "deb" }
            ?: error("no .deb found in $debDir")
        val workDir = layout.buildDirectory.dir("tmp/deb-control").get().asFile
        workDir.deleteRecursively()
        workDir.mkdirs()

        fun exec(vararg command: String) {
            val exit = ProcessBuilder(*command).inheritIO().start().waitFor()
            check(exit == 0) { "command failed (${exit}): ${command.joinToString(" ")}" }
        }

        exec("dpkg-deb", "-R", deb.absolutePath, workDir.absolutePath)
        val control = workDir.resolve("DEBIAN/control")
        val runtimeDeps = listOf("libvlc5 (>= 3.0)", "vlc-plugin-base (>= 3.0)")
        val original = control.readText()
        val patched = original.replace(Regex("(?m)^Depends:([^\\n]*)$")) { match ->
            val existing = match.groupValues[1].split(',').map { it.trim() }.filter { it.isNotEmpty() }
            "Depends: " + (existing + runtimeDeps).distinct().joinToString(", ")
        }
        check(patched.lineSequence().any { it.startsWith("Depends:") }) { "deb 缺少 Depends 字段" }
        if (patched == original) return@doLast
        control.writeText(patched)
        exec("dpkg-deb", "--root-owner-group", "-b", workDir.absolutePath, deb.absolutePath)
        println("patched ${deb.name}")
        println(patched.lineSequence().first { it.startsWith("Depends:") })
    }
}
