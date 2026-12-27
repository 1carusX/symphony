package io.github.zyrouge.symphony.desktop

import java.nio.file.Path

internal enum class DesktopPlatform {
    LINUX, WINDOWS, MACOS, OTHER;

    companion object {
        fun fromName(name: String): DesktopPlatform = when {
            name.startsWith("Windows", ignoreCase = true) -> WINDOWS
            name.startsWith("Mac", ignoreCase = true) || name.equals("Darwin", ignoreCase = true) -> MACOS
            name.equals("Linux", ignoreCase = true) -> LINUX
            else -> OTHER
        }

        val current = fromName(System.getProperty("os.name"))
    }
}

/** 配置可随账户漫游，队列和上次使用的本地曲库只保存在当前设备。 */
internal data class DesktopDirectories(val config: Path, val state: Path) {
    companion object {
        val current by lazy {
            resolve(DesktopPlatform.current, Path.of(System.getProperty("user.home")), System.getenv())
        }

        fun resolve(platform: DesktopPlatform, home: Path, environment: Map<String, String>): DesktopDirectories {
            fun directory(name: String): Path? = environment[name]?.let {
                runCatching { Path.of(it) }.getOrNull()?.takeIf(Path::isAbsolute)
            }
            // 冒烟测试与便携安装使用独立目录，不接触用户的正常会话。
            directory("SYMPHONY_DATA_HOME")?.let {
                return DesktopDirectories(it.resolve("config"), it.resolve("state"))
            }
            return when (platform) {
                DesktopPlatform.WINDOWS -> DesktopDirectories(
                    (directory("APPDATA") ?: home.resolve("AppData/Roaming")).resolve("Symphony"),
                    (directory("LOCALAPPDATA") ?: home.resolve("AppData/Local")).resolve("Symphony"),
                )
                DesktopPlatform.MACOS -> {
                    val support = home.resolve("Library/Application Support/Symphony")
                    DesktopDirectories(support, support)
                }
                else -> DesktopDirectories(
                    (directory("XDG_CONFIG_HOME") ?: home.resolve(".config")).resolve("symphony"),
                    (directory("XDG_STATE_HOME") ?: home.resolve(".local/state")).resolve("symphony"),
                )
            }
        }
    }
}
