package io.github.zyrouge.symphony.ui.components.settings

import io.github.zyrouge.symphony.i18n.Strings
import io.github.zyrouge.symphony.utils.SimpleFileSystem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BentoFolderNamesTest {
    @Test
    fun `internal storage paths read as folders`() {
        assertEquals("Internal storage › Music", bentoReadableFolderPath("primary:Music"))
        assertEquals("Internal storage › Music › Live", bentoReadableFolderPath("primary:Music/Live"))
    }

    @Test
    fun `the volume root alone is the volume name`() {
        assertEquals("Internal storage", bentoReadableFolderPath("primary:"))
    }

    @Test
    fun `other volumes are named by id`() {
        assertEquals("Storage 1A2B-3C4D › Albums", bentoReadableFolderPath("1A2B-3C4D:Albums"))
    }

    @Test
    fun `paths without a volume keep their folders`() {
        assertEquals("Music › Live", bentoReadableFolderPath("Music/Live"))
    }

    @Test
    fun `folder breadcrumbs preserve document tree names and real ancestors`() {
        val root = SimpleFileSystem.Folder()
        val tree = root.addChildFolder("primary:Music/SymphonyQA")
        val subfolder = tree.addChildFolder("Dawn")
        val terminal = subfolder.addChildFolder("Dawn")
        assertEquals(listOf(root), root.breadcrumbs())
        assertEquals(listOf(root, tree, subfolder, terminal), terminal.breadcrumbs())
        assertEquals("root/primary:Music/SymphonyQA/Dawn/Dawn", terminal.fullPath.pathString)
    }

    @Test
    fun `folder labels localize only storage roots without rewriting user names`() {
        val strings = Strings(mapOf("LocalStorage" to "本地存储", "InternalStorage" to "内部存储"), "zh-CN")
        val root = SimpleFileSystem.Folder()
        val tree = root.addChildFolder("primary:Music/SymphonyQA")
        val leaf = tree.addChildFolder("12:00")
        assertEquals("本地存储", root.bentoFolderLabel(strings))
        assertEquals("内部存储 › Music › SymphonyQA", tree.bentoFolderLabel(strings))
        assertEquals("12:00", leaf.bentoFolderLabel(strings))
    }
}
