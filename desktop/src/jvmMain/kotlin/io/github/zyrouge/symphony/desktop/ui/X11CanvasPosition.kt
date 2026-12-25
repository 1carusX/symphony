package io.github.zyrouge.symphony.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import java.awt.Canvas
import java.awt.Container
import java.awt.EventQueue
import java.awt.Window
import java.beans.PropertyChangeListener

/** JBR 25 的 X11 窗口切换显示器时，即使密度没变，也可能丢失 Swing 父容器的偏移。 */
@Composable
internal fun trackX11CanvasPosition(window: Window) {
    if (window.toolkit.javaClass.name != X11_TOOLKIT) return
    DisposableEffect(window) {
        val listener = PropertyChangeListener {
            // 图形配置先更新窗口，再更新子组件。等这一轮事件结束后才能读到实际位置。
            EventQueue.invokeLater {
                if (window.isShowing) {
                    window.alignX11Canvases()
                    window.validate()
                }
            }
        }
        window.addPropertyChangeListener("graphicsConfiguration", listener)
        onDispose { window.removePropertyChangeListener("graphicsConfiguration", listener) }
    }
}

internal fun Container.alignX11Canvases() {
    for (child in components) {
        if (!child.isShowing) continue
        when (child) {
            is Container -> child.alignX11Canvases()
            is Canvas -> {
                val origin = locationOnScreen
                val actual = child.locationOnScreen.apply { translate(-origin.x, -origin.y) }
                val expected = child.location
                if (actual != expected) {
                    // AWT 会跳过同值定位。先同步实际位置，再按父容器坐标恢复，不改变外框。
                    child.location = actual
                    child.location = expected
                }
            }
        }
    }
}
