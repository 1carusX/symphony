package io.github.zyrouge.symphony.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.desktop.DesktopPlatform
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import java.beans.PropertyChangeListener
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardWatchEventKinds.ENTRY_CREATE
import java.nio.file.StandardWatchEventKinds.ENTRY_DELETE
import java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY
import java.nio.file.StandardWatchEventKinds.OVERFLOW
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

private const val WINDOW_SCALE = "gnome.Gdk/WindowScalingFactor"
private const val FONT_DPI = "gnome.Gdk/UnscaledDPI"
private const val SCALED_DPI = "gnome.Xft/DPI"
internal const val X11_TOOLKIT = "sun.awt.X11.XToolkit"
private val scaleProperties = listOf(WINDOW_SCALE, FONT_DPI, SCALED_DPI)

/** 系统绝对比例和用户在应用中选择的相对比例分开保存，避免换屏后重复缩放。 */
internal data class DesktopDisplayScale(val display: Float = 1f, val text: Float? = null) {
    fun density(base: Density, contentScale: Float, fontScale: Float) = Density(
        density = maxOf(base.density, display) * contentScale,
        fontScale = (text ?: base.fontScale) * fontScale,
    )

    fun initialSize(nativeScale: Float, width: Int, height: Int): DpSize {
        // AWT 窗口尺寸使用逻辑坐标，只补上运行时未处理的比例，并给桌面装饰留出空间。
        val correction = maxOf(1f, display / nativeScale)
        return DpSize(
            (980 * correction).coerceAtMost(width * 0.95f).dp,
            (660 * correction).coerceAtMost(height * 0.9f).dp,
        )
    }
}

internal fun initialDesktopWindowSize(scale: DesktopDisplayScale): DpSize {
    val environment = GraphicsEnvironment.getLocalGraphicsEnvironment()
    val screen = environment.defaultScreenDevice.defaultConfiguration
    val area = screen.bounds
    val insets = Toolkit.getDefaultToolkit().getScreenInsets(screen)
    return scale.initialSize(
        nativeScale = screen.defaultTransform.scaleX.toFloat(),
        width = area.width - insets.left - insets.right,
        height = area.height - insets.top - insets.bottom,
    )
}

internal fun resolveDesktopScale(
    desktop: String,
    wayland: Boolean,
    windowScale: Int?,
    unscaledDpi: Int?,
    scaledDpi: Int?,
    kdeScale: Float?,
): DesktopDisplayScale {
    val session = desktop.uppercase().split(':')
    val window = windowScale?.takeIf { it in 1..8 }?.toFloat()
    // XSETTINGS 将 DPI 乘 1024。只有已知窗口倍率时，才能从 Xft/DPI 中分离字号。
    fun textFactor(dpi: Float?) = dpi?.div(96f * 1024)?.takeIf { it in 0.5f..4f }
    val text = textFactor(unscaledDpi?.toFloat())
        ?: window?.let { textFactor(scaledDpi?.div(it)) }
    return when {
        "KDE" in session && !wayland -> {
            // Plasma X11 可能把整体缩放也映射到 GTK 的字体 DPI，不能再乘一次字号。
            val factor = kdeScale?.takeIf { it in 1f..8f } ?: maxOf(window ?: 1f, text ?: 1f)
            DesktopDisplayScale(factor)
        }
        "GNOME" in session -> DesktopDisplayScale(window ?: 1f, text)
        // Wayland 由合成器与当前窗口协商比例，不能套用上一次 X11 的全局设置。
        else -> DesktopDisplayScale()
    }
}

internal enum class KdeScaleSource(val fileName: String, val section: String, val key: String) {
    X11("kdeglobals", "KScreen", "ScaleFactor"),
    XWAYLAND("kwinrc", "Xwayland", "Scale"),
}

/** 原生 Wayland 窗口由工具包和合成器协商密度，不能套用 XWayland 的全局比例。 */
internal fun kdeScaleSource(wayland: Boolean, toolkit: String): KdeScaleSource? = when {
    !wayland -> KdeScaleSource.X11
    toolkit == X11_TOOLKIT -> KdeScaleSource.XWAYLAND
    else -> null
}

private fun kdeEntry(path: Path, section: String, key: String): String? {
    if (!Files.isRegularFile(path)) return null
    return try {
        Files.newBufferedReader(path).useLines { lines ->
            var active = false
            for (raw in lines) {
                val line = raw.trim()
                if (line.startsWith('[')) active = line == "[$section]"
                if (active && line.substringBefore('=').trim() == key) {
                    return@useLines line.substringAfter('=').trim()
                }
            }
            null
        }
    } catch (_: IOException) {
        null
    }
}

internal fun readKdeScale(directory: Path, source: KdeScaleSource): Float? {
    if (source == KdeScaleSource.XWAYLAND) {
        // 切换到系统代为缩放时，KWin 会删除 Scale。过渡期间也不能继续使用旧值。
        val clientsScale = kdeEntry(directory.resolve("kdeglobals"), "KScreen", "XwaylandClientsScale")
        if (clientsScale?.lowercase() in setOf("false", "no", "off", "0")) return null
    }
    return kdeEntry(directory.resolve(source.fileName), source.section, source.key)
        ?.toFloatOrNull()?.takeIf { it in 1f..8f }
}

// Skiko 在 application 启动时会设置 uiScale，因此只能在进入 Compose 之前检查用户覆盖项。
internal fun hasExplicitDesktopScale(
    property: String? = System.getProperty("sun.java2d.uiScale"),
    enabled: String? = System.getProperty("sun.java2d.uiScale.enabled"),
    environment: String? = System.getenv("J2D_UISCALE"),
): Boolean {
    if (enabled.equals("false", ignoreCase = true)) return true
    return listOfNotNull(property, environment).any { raw ->
        val value = raw.trim().removeSuffix("x").removeSuffix("dpi").removeSuffix("%").toFloatOrNull()
        value != null && value.isFinite() && value > 0f
    }
}

/** Plasma 可能只原子替换配置文件，并不发送 GTK 字体变更。 */
@Composable
private fun rememberKdeScale(source: KdeScaleSource): Float? {
    val directory = remember {
        val home = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
            ?: System.getProperty("user.home") + "/.config"
        Path.of(home)
    }
    var factor by remember(source) { mutableStateOf(readKdeScale(directory, source)) }
    LaunchedEffect(directory, source) {
        withContext(Dispatchers.IO) {
            try {
                val names = setOf("kdeglobals", source.fileName)
                directory.fileSystem.newWatchService().use { watcher ->
                    directory.register(watcher, ENTRY_CREATE, ENTRY_MODIFY, ENTRY_DELETE)
                    factor = readKdeScale(directory, source)
                    while (isActive) {
                        val key = runInterruptible { watcher.take() }
                        if (key.pollEvents().any { it.kind() == OVERFLOW || it.context().toString() in names }) {
                            factor = readKdeScale(directory, source)
                        }
                        if (!key.reset()) break
                    }
                }
            } catch (_: IOException) {
                // 配置目录不可读或监听资源耗尽时，仍可使用启动值和 XSETTINGS。
            }
        }
    }
    return factor
}

@Composable
internal fun rememberDesktopScale(explicitDisplay: Boolean = false): DesktopDisplayScale {
    if (DesktopPlatform.current != DesktopPlatform.LINUX) return DesktopDisplayScale()
    val desktop = System.getenv("XDG_CURRENT_DESKTOP").orEmpty()
    val wayland = System.getenv("XDG_SESSION_TYPE") == "wayland" ||
        !System.getenv("WAYLAND_DISPLAY").isNullOrBlank()
    val session = desktop.uppercase().split(':')
    val useKde = "KDE" in session && !explicitDisplay
    if (!useKde && "GNOME" !in session) return DesktopDisplayScale()
    val toolkit = Toolkit.getDefaultToolkit()
    val source = if (useKde) kdeScaleSource(wayland, toolkit.javaClass.name) else null
    val kdeScale = source?.let { rememberKdeScale(it) }
    // KDE 会把 XWayland 的窗口倍率折算进字体 DPI。合成器接管时不能回退到该 DPI。
    if (useKde && wayland) return DesktopDisplayScale(kdeScale ?: 1f)
    fun read(): DesktopDisplayScale {
        fun number(key: String) = (toolkit.getDesktopProperty(key) as? Number)?.toInt()
        return resolveDesktopScale(
            desktop, wayland, number(WINDOW_SCALE), number(FONT_DPI), number(SCALED_DPI), kdeScale,
        )
    }

    var scale by remember(kdeScale) { mutableStateOf(read()) }
    DisposableEffect(toolkit, kdeScale) {
        val listener = PropertyChangeListener { scale = read() }
        scaleProperties.forEach { toolkit.addPropertyChangeListener(it, listener) }
        onDispose {
            scaleProperties.forEach { toolkit.removePropertyChangeListener(it, listener) }
        }
    }
    // 显式指定 Java2D 的窗口比例时仍尊重 GNOME 独立的无障碍字号。
    return if (explicitDisplay) DesktopDisplayScale(text = scale.text) else scale
}

/** 让布局断点和实际控件使用同一份密度，保留窗口焦点、按键和像素尺寸等原始信息。 */
@Composable
internal fun rememberScaledWindowInfo(density: Density): WindowInfo {
    val window = LocalWindowInfo.current
    return remember(window, density) {
        object : WindowInfo by window {
            override val containerDpSize: DpSize
                get() = with(density) {
                    DpSize(window.containerSize.width.toDp(), window.containerSize.height.toDp())
                }
        }
    }
}
