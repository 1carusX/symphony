package io.github.zyrouge.symphony.desktop.player

import io.github.zyrouge.symphony.desktop.DesktopPlatform
import java.nio.file.Files
import java.nio.file.Path
import uk.co.caprica.vlcj.binding.lib.LibC
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.factory.discovery.strategy.LinuxNativeDiscoveryStrategy
import uk.co.caprica.vlcj.factory.discovery.strategy.NativeDiscoveryStrategy
import uk.co.caprica.vlcj.factory.discovery.strategy.OsxNativeDiscoveryStrategy
import uk.co.caprica.vlcj.factory.discovery.strategy.WindowsNativeDiscoveryStrategy

/** 显式指定的库目录优先，其次是安装包中的运行库，开发环境和 Deb 可使用系统 VLC。 */
internal fun vlcLibraryDirectory(
    platform: DesktopPlatform = DesktopPlatform.current,
    property: String? = System.getProperty("symphony.vlc.path"),
    environment: String? = System.getenv("SYMPHONY_VLC_PATH"),
    resources: String? = System.getProperty("compose.application.resources.dir"),
): Path? {
    val override = sequenceOf(property, environment).firstOrNull { !it.isNullOrBlank() }
    if (override != null) return Path.of(override).toAbsolutePath().normalize()
    if (resources.isNullOrBlank()) return null
    val runtime = Path.of(resources).resolve("vlc-runtime")
    if (!Files.isDirectory(runtime)) return null
    return when (platform) {
        DesktopPlatform.WINDOWS -> runtime
        DesktopPlatform.MACOS, DesktopPlatform.LINUX -> runtime.resolve("lib")
        DesktopPlatform.OTHER -> null
    }
}

private fun discovery(platform: DesktopPlatform, directory: Path): NativeDiscovery {
    require(Files.isDirectory(directory)) { "找不到 VLC 运行库目录 $directory" }
    // 复用 VLCJ 的平台实现。macOS 要预加载 libvlccore，Windows 使用本机环境变量接口。
    val strategy = when (platform) {
        DesktopPlatform.WINDOWS -> WindowsNativeDiscoveryStrategy()
        DesktopPlatform.MACOS -> OsxNativeDiscoveryStrategy()
        else -> LinuxNativeDiscoveryStrategy()
    }
    return NativeDiscovery(object : NativeDiscoveryStrategy by strategy {
        override fun discover(): String = directory.toString()

        override fun onSetPluginPath(path: String): Boolean {
            if (platform == DesktopPlatform.LINUX) {
                // AppImage 用的是 lib/ 和 vlc/plugins/ 并列的布局。
                val plugins = directory.resolve("../vlc/plugins").normalize()
                if (Files.isDirectory(plugins)) {
                    return LibC.INSTANCE.setenv("VLC_PLUGIN_PATH", plugins.toString(), 1) == 0
                }
            }
            return strategy.onSetPluginPath(path)
        }
    })
}

internal fun createVlcFactory(): MediaPlayerFactory {
    val directory = vlcLibraryDirectory()
    val discovery = directory?.let { discovery(DesktopPlatform.current, it) } ?: NativeDiscovery()
    val options = buildList {
        add("--quiet")
        add("--no-video")
        // 无声卡的构建机仍需真实解码、定位并接收播放事件。
        if (java.lang.Boolean.getBoolean("symphony.vlc.dummy")) {
            add("--aout=dummy")
            add("--file-caching=50")
        }
    }
    return MediaPlayerFactory(discovery, *options.toTypedArray())
}
