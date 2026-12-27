package io.github.zyrouge.symphony.desktop.player

import io.github.zyrouge.symphony.desktop.DesktopPlatform
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class VlcRuntimeTest {
    @TempDir
    lateinit var resources: Path

    @Test
    fun bundledLayoutMatchesEachInstaller() {
        val runtime = Files.createDirectories(resources.resolve("中文 目录/vlc-runtime"))
        val parent = runtime.parent.toString()
        assertEquals(runtime, vlcLibraryDirectory(DesktopPlatform.WINDOWS, null, null, parent))
        assertEquals(runtime.resolve("lib"), vlcLibraryDirectory(DesktopPlatform.MACOS, "", null, parent))
        assertEquals(runtime.resolve("lib"), vlcLibraryDirectory(DesktopPlatform.LINUX, null, " ", parent))
    }

    @Test
    fun developerOverridesTakePrecedenceOverPackagedFiles() {
        Files.createDirectory(resources.resolve("vlc-runtime"))
        val property = resources.resolve("Custom VLC")
        val env = resources.resolve("AppImage/lib")
        for (platform in DesktopPlatform.entries) {
            assertEquals(
                property,
                vlcLibraryDirectory(platform, property.toString(), env.toString(), resources.toString()),
            )
            assertEquals(env, vlcLibraryDirectory(platform, " ", env.toString(), resources.toString()))
            assertNull(vlcLibraryDirectory(platform, null, "", null))
            assertNull(vlcLibraryDirectory(platform, null, null, resources.resolve("empty").toString()))
        }
    }
}
