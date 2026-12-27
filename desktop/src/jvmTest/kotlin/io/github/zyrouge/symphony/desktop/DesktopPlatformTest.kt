package io.github.zyrouge.symphony.desktop

import androidx.compose.ui.input.key.Key
import io.github.zyrouge.symphony.desktop.ui.folderPrefix
import io.github.zyrouge.symphony.desktop.ui.matchesPlaybackModifier
import io.github.zyrouge.symphony.desktop.ui.playbackToggleKey
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DesktopPlatformTest {
    @TempDir
    lateinit var home: Path

    @Test
    fun linuxPreservesXdgLocationsAndDefaults() {
        val platform = DesktopPlatform.fromName("Linux")
        assertEquals(
            DesktopDirectories(home.resolve(".config/symphony"), home.resolve(".local/state/symphony")),
            DesktopDirectories.resolve(platform, home, mapOf("XDG_CONFIG_HOME" to "relative", "XDG_STATE_HOME" to "")),
        )
        val env = mapOf(
            "XDG_CONFIG_HOME" to home.resolve("custom").toString(),
            "XDG_STATE_HOME" to home.resolve("state").toString(),
        )
        assertEquals(
            DesktopDirectories(home.resolve("custom/symphony"), home.resolve("state/symphony")),
            DesktopDirectories.resolve(platform, home, env),
        )
    }

    @Test
    fun windowsSeparatesRoamingSettingsAndLocalSession() {
        val platform = DesktopPlatform.fromName("Windows 11")
        val env = mapOf(
            "APPDATA" to home.resolve("配置").toString(),
            "LOCALAPPDATA" to home.resolve("Local files").toString(),
        )
        assertEquals(
            DesktopDirectories(home.resolve("配置/Symphony"), home.resolve("Local files/Symphony")),
            DesktopDirectories.resolve(platform, home, env),
        )
        assertEquals(
            DesktopDirectories(home.resolve("AppData/Roaming/Symphony"), home.resolve("AppData/Local/Symphony")),
            DesktopDirectories.resolve(platform, home, emptyMap()),
        )
    }

    @Test
    fun macUsesApplicationSupportAndTestsHaveIsolatedStorage() {
        val support = home.resolve("Library/Application Support/Symphony")
        for (name in listOf("Mac OS X", "macOS", "Darwin")) {
            assertEquals(
                DesktopDirectories(support, support),
                DesktopDirectories.resolve(DesktopPlatform.fromName(name), home, emptyMap()),
            )
        }
        for (platform in DesktopPlatform.entries) {
            val env = mapOf("SYMPHONY_DATA_HOME" to home.resolve("qa").toString())
            assertEquals(
                DesktopDirectories(home.resolve("qa/config"), home.resolve("qa/state")),
                DesktopDirectories.resolve(platform, home, env),
            )
        }
    }

    @Test
    fun shortcutsRequireExactlyOnePlatformModifier() {
        for (platform in DesktopPlatform.entries) {
            val mac = platform == DesktopPlatform.MACOS
            assertTrue(matchesPlaybackModifier(platform, !mac, mac))
            assertFalse(matchesPlaybackModifier(platform, mac, !mac))
            assertFalse(matchesPlaybackModifier(platform, true, true))
            assertFalse(matchesPlaybackModifier(platform, false, false))
            assertEquals(if (mac) Key.P else Key.Spacebar, playbackToggleKey(platform))
        }
    }

    @Test
    fun folderSelectionIncludesDescendantsAndExcludesSiblingPrefixes() {
        assertEquals("/", folderPrefix("/", '/'))
        assertEquals("D:\\", folderPrefix("D:\\", '\\'))
        val prefix = folderPrefix("D:\\音乐", '\\')
        assertTrue("D:\\音乐\\专辑\\01.flac".startsWith(prefix))
        assertFalse("D:\\音乐原件\\01.flac".startsWith(prefix))
        assertEquals("\\\\host\\music\\", folderPrefix("\\\\host\\music\\", '\\'))
    }
}
