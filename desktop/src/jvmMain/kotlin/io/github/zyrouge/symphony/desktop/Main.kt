package io.github.zyrouge.symphony.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.zyrouge.symphony.desktop.ui.DesktopApp
import io.github.zyrouge.symphony.desktop.ui.DesktopSettingsStore
import io.github.zyrouge.symphony.desktop.ui.hasExplicitDesktopScale
import io.github.zyrouge.symphony.desktop.ui.initialDesktopWindowSize
import io.github.zyrouge.symphony.desktop.ui.playbackToggleKey
import io.github.zyrouge.symphony.desktop.ui.rememberDesktopScale
import io.github.zyrouge.symphony.desktop.ui.trackX11CanvasPosition
import io.github.zyrouge.symphony.services.locales.localeTag
import java.awt.Desktop
import java.nio.file.Path
import java.util.Locale

fun main(args: Array<String>) {
    // 读取已保存的语言前先保留系统语言，以便切回“系统”。
    val systemLocale = Locale.getDefault()
    DesktopSettingsStore().load().language?.let { language ->
        Locale.setDefault(Locale.forLanguageTag(localeTag(language)))
    }
    val initialDirectory = (args.firstOrNull() ?: System.getenv("SYMPHONY_DESKTOP_LIBRARY"))
        ?.takeIf { it.isNotBlank() }
        ?.let { Path.of(it) }
    val explicitScale = hasExplicitDesktopScale()
    application {
        if (DesktopPlatform.current == DesktopPlatform.MACOS && Desktop.isDesktopSupported()) {
            // 通过 Compose 退出，让 Command + Q 与关闭窗口一样先保存播放位置。
            DisposableEffect(Unit) {
                val desktop = Desktop.getDesktop()
                val canQuit = desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)
                if (canQuit) {
                    desktop.setQuitHandler { _, response ->
                        response.cancelQuit()
                        exitApplication()
                    }
                }
                onDispose { if (canQuit) desktop.setQuitHandler(null) }
            }
        }
        var shortcuts by remember { mutableStateOf<((KeyEvent) -> Boolean)?>(null) }
        val scale = rememberDesktopScale(explicitScale)
        val initialSize = remember { initialDesktopWindowSize(scale) }
        Window(
            onCloseRequest = ::exitApplication,
            title = "Symphony Desktop",
            state = rememberWindowState(size = initialSize),
            // 先拦截播放快捷键，避免焦点按钮再次点击。其余组合键让文本框先处理。
            onPreviewKeyEvent = { event -> event.key == playbackToggleKey() && shortcuts?.invoke(event) == true },
            onKeyEvent = { event -> shortcuts?.invoke(event) ?: false },
        ) {
            trackX11CanvasPosition(window)
            DesktopApp(
                initialDirectory = initialDirectory,
                displayScale = scale,
                onExit = ::exitApplication,
                systemLocale = systemLocale,
                onShortcutsAvailable = { shortcuts = it },
            )
        }
    }
}
