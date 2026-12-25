package io.github.zyrouge.symphony.ui

import io.github.zyrouge.symphony.ui.model.UiSong
import io.github.zyrouge.symphony.ui.view.PlaylistViewRoute
import java.io.File
import java.util.jar.JarFile
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UiClassCollisionTest {
    @Test
    fun `android adapters and shared ui never shadow each other's bytecode`() {
        val android = uiClasses(PlaylistViewRoute::class.java)
        val shared = uiClasses(UiSong::class.java)
        val duplicates = android.intersect(shared)
        assertTrue(duplicates.isEmpty()) { "Android 与共享 UI 的同名类会相互覆盖：$duplicates" }
    }

    // 检查实际编译结果，覆盖顶层函数生成的文件类及 Compose 编译器生成的类。
    private fun uiClasses(marker: Class<*>): Set<String> {
        val origin = File(checkNotNull(marker.protectionDomain?.codeSource?.location).toURI())
        fun isUiClass(path: String) = path.startsWith("io/github/zyrouge/symphony/ui/") && path.endsWith(".class")
        val classes = if (origin.isDirectory) {
            origin.walkTopDown().filter { it.isFile }
                .map { it.relativeTo(origin).invariantSeparatorsPath }.filter(::isUiClass).toSet()
        } else {
            JarFile(origin).use { jar ->
                jar.entries().asSequence().map { it.name }.filter(::isUiClass).toSet()
            }
        }
        check(marker.name.replace('.', '/') + ".class" in classes)
        return classes
    }
}
