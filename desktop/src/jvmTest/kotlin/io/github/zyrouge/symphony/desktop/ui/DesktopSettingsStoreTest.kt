package io.github.zyrouge.symphony.desktop.ui

import io.github.zyrouge.symphony.ui.theme.bento.BentoColorScheme
import io.github.zyrouge.symphony.ui.theme.bento.BentoPrimaryHue
import io.github.zyrouge.symphony.ui.theme.bento.BentoThemeMode
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DesktopSettingsStoreTest {
    @Test
    fun `invalid scales fall back independently without losing other settings`(@TempDir root: Path) {
        val file = root.resolve("settings.properties")
        val store = DesktopSettingsStore(file)
        val expected = DesktopSettings(themeMode = BentoThemeMode.DARK, language = "ja")
        for (bad in listOf("NaN", "Infinity", "-Infinity", "", "invalid", "0", "-1", "0.84", "1.51")) {
            Files.writeString(file, "themeMode=DARK\nlanguage=ja\nfontScale=$bad\ncontentScale=1.5")
            assertEquals(expected.copy(contentScale = 1.5f), store.load(), bad)
            Files.writeString(file, "themeMode=DARK\nlanguage=ja\nfontScale=0.85\ncontentScale=$bad")
            assertEquals(expected.copy(fontScale = 0.85f), store.load(), bad)
        }
        Files.writeString(file, "fontScale=1.12\ncontentScale=1.2")
        assertEquals(DesktopSettings(fontScale = 1.12f, contentScale = 1.2f), store.load())
    }

    @Test
    fun `settings round trip through the store`() {
        val directory = Files.createTempDirectory("symphony-settings")
        try {
            val store = DesktopSettingsStore(directory.resolve("settings.properties"))
            val settings = DesktopSettings(
                themeMode = BentoThemeMode.DARK,
                colorScheme = BentoColorScheme.CONTRAST,
                primaryHue = BentoPrimaryHue.BLUE,
                fontScale = 1.15f,
                contentScale = 1.3f,
                language = "ja",
            )

            store.save(settings)

            assertEquals(settings, store.load())
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `invalid values fall back to the defaults`() {
        val directory = Files.createTempDirectory("symphony-settings")
        try {
            val file = directory.resolve("settings.properties")
            Files.writeString(
                file,
                """
                themeMode=NOT_A_MODE
                colorScheme=VIVID
                primaryHue=NOT_A_HUE
                """.trimIndent(),
            )
            val settings = DesktopSettingsStore(file).load()
            assertEquals(BentoThemeMode.SYSTEM, settings.themeMode)
            assertEquals(BentoColorScheme.VIVID, settings.colorScheme)
            assertEquals(BentoPrimaryHue.ROSE, settings.primaryHue)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
