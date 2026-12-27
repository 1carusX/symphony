package io.github.zyrouge.symphony.desktop.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.type
import io.github.zyrouge.symphony.desktop.DesktopPlatform

// macOS 的 Command + 空格用于系统搜索，播放切换改用 Command + P。
internal fun playbackToggleKey(platform: DesktopPlatform = DesktopPlatform.current): Key =
    if (platform == DesktopPlatform.MACOS) Key.P else Key.Spacebar

internal fun KeyEvent.hasPlaybackModifier(): Boolean =
    type == KeyEventType.KeyDown && !isAltPressed && !isShiftPressed &&
        matchesPlaybackModifier(DesktopPlatform.current, isCtrlPressed, isMetaPressed)

internal fun matchesPlaybackModifier(platform: DesktopPlatform, ctrl: Boolean, meta: Boolean): Boolean =
    if (platform == DesktopPlatform.MACOS) meta && !ctrl else ctrl && !meta
