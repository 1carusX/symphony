package io.github.zyrouge.symphony.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.zyrouge.symphony.desktop.ui.DesktopApp
import io.github.zyrouge.symphony.desktop.ui.DesktopSettingsStore
import io.github.zyrouge.symphony.desktop.ui.hasExplicitDesktopScale
import io.github.zyrouge.symphony.desktop.ui.initialDesktopWindowSize
import io.github.zyrouge.symphony.desktop.ui.rememberDesktopScale
import io.github.zyrouge.symphony.desktop.ui.trackX11CanvasPosition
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
    val explicitScale = hasExplicitDesktopScale()
    application {
        var shortcuts by remember { mutableStateOf<((KeyEvent) -> Boolean)?>(null) }
        val scale = rememberDesktopScale(explicitScale)
        val initialSize = remember { initialDesktopWindowSize(scale) }
        Window(
            onCloseRequest = ::exitApplication,
            title = "Symphony Desktop",
            state = rememberWindowState(size = initialSize),
            // After focused text fields, so their own Ctrl keys (word moves) win.
            onKeyEvent = { event -> shortcuts?.invoke(event) ?: false },
        ) {
            trackX11CanvasPosition(window)
            DesktopApp(
                window = window,
                initialDirectory = initialDirectory,
                displayScale = scale,
                systemLocale = systemLocale,
                onShortcutsAvailable = { shortcuts = it },
            )
        }
    }
}
