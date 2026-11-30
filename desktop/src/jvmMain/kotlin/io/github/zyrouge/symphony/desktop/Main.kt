package io.github.zyrouge.symphony.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.zyrouge.symphony.desktop.ui.DesktopApp
import io.github.zyrouge.symphony.desktop.ui.DesktopSettingsStore
import io.github.zyrouge.symphony.services.locales.localeTag
import java.nio.file.Path
import java.util.Locale

fun main(args: Array<String>) {
    // The saved language replaces the default locale; "System" needs the original.
    val systemLocale = Locale.getDefault()
    DesktopSettingsStore().load().language?.let { language ->
        Locale.setDefault(Locale.forLanguageTag(localeTag(language)))
    }
    val initialDirectory = (args.firstOrNull() ?: System.getenv("SYMPHONY_DESKTOP_LIBRARY"))
        ?.takeIf { it.isNotBlank() }
        ?.let { Path.of(it) }
    application {
        var shortcuts by remember { mutableStateOf<((KeyEvent) -> Boolean)?>(null) }
        Window(
            onCloseRequest = ::exitApplication,
            title = "Symphony Desktop",
            state = rememberWindowState(width = 980.dp, height = 660.dp),
            // After focused text fields, so their own Ctrl keys (word moves) win.
            onKeyEvent = { event -> shortcuts?.invoke(event) ?: false },
        ) {
            DesktopApp(
                window = window,
                initialDirectory = initialDirectory,
                systemLocale = systemLocale,
                onShortcutsAvailable = { shortcuts = it },
            )
        }
    }
}
