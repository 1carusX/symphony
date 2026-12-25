package io.github.zyrouge.symphony.desktop.ui

import io.github.zyrouge.symphony.desktop.writeFileAtomically
import io.github.zyrouge.symphony.ui.components.BENTO_APPEARANCE_SCALE_RANGE
import io.github.zyrouge.symphony.ui.theme.bento.BentoColorScheme
import io.github.zyrouge.symphony.ui.theme.bento.BentoPrimaryHue
import io.github.zyrouge.symphony.ui.theme.bento.BentoThemeMode
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/** Desktop appearance settings. */
data class DesktopSettings(
    val themeMode: BentoThemeMode = BentoThemeMode.SYSTEM,
    val colorScheme: BentoColorScheme = BentoColorScheme.TINTED,
    val primaryHue: BentoPrimaryHue = BentoPrimaryHue.ROSE,
    val fontScale: Float = 1f,
    val contentScale: Float = 1f,
    val language: String? = null,
)

/** Stores the desktop appearance settings in the XDG config directory. */
class DesktopSettingsStore(
    private val file: Path = defaultSettingsFile(),
) {
    fun load(): DesktopSettings = runCatching {
        if (!Files.isRegularFile(file)) return DesktopSettings()
        val properties = Properties()
        Files.newInputStream(file).use(properties::load)
        DesktopSettings(
            themeMode = properties.enumValue(
                "themeMode",
                BentoThemeMode.entries,
                BentoThemeMode.SYSTEM,
            ),
            colorScheme = properties.enumValue(
                "colorScheme",
                BentoColorScheme.entries,
                BentoColorScheme.TINTED,
            ),
            primaryHue = properties.enumValue(
                "primaryHue",
                BentoPrimaryHue.entries,
                BentoPrimaryHue.ROSE,
            ),
            fontScale = properties.scale("fontScale"),
            contentScale = properties.scale("contentScale"),
            language = properties.getProperty("language")?.takeIf { it.isNotBlank() },
        )
    }.getOrElse { DesktopSettings() }

    fun save(settings: DesktopSettings) {
        runCatching {
            val properties = Properties()
            properties.setProperty("themeMode", settings.themeMode.name)
            properties.setProperty("colorScheme", settings.colorScheme.name)
            properties.setProperty("primaryHue", settings.primaryHue.name)
            properties.setProperty("fontScale", settings.fontScale.toString())
            properties.setProperty("contentScale", settings.contentScale.toString())
            settings.language?.let { properties.setProperty("language", it) }
            writeFileAtomically(file) { stream ->
                properties.store(stream, "Symphony desktop settings")
            }
        }
    }

    companion object {
        fun defaultSettingsFile(): Path {
            val configHome = System.getenv("XDG_CONFIG_HOME")
                ?.takeIf { it.isNotBlank() }
                ?: (System.getProperty("user.home") + "/.config")
            return Path.of(configHome, "symphony", "settings.properties")
        }
    }
}

private fun Properties.scale(key: String): Float =
    getProperty(key)?.toFloatOrNull()?.takeIf { it in BENTO_APPEARANCE_SCALE_RANGE } ?: 1f

private fun <T : Enum<T>> Properties.enumValue(
    key: String,
    entries: List<T>,
    fallback: T,
): T {
    val value = getProperty(key) ?: return fallback
    return entries.firstOrNull { it.name == value } ?: fallback
}
