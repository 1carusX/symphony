package io.github.zyrouge.symphony.desktop.library

import io.github.zyrouge.symphony.desktop.writeFileAtomically
import io.github.zyrouge.symphony.ui.contracts.UiLoopMode
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DesktopSessionStoreTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `round trip retains special paths duplicates favorites and shuffle order`() {
        val first = directory.toString() + directory.fileSystem.separator + "行\n=,尾.flac"
        val second = directory.resolve(" another.mp3").toString()
        val saved = DesktopSession(
            directory,
            QueueSnapshot(
                listOf(first, first, second), 1, 8_125L, UiLoopMode.QUEUE,
                listOf(2, 1, 0),
            ),
            linkedSetOf(second, first),
            0,
        )
        val store = DesktopSessionStore(directory.resolve("state/session.properties"))
        assertEquals(DesktopSession(), store.load())
        store.save(saved)
        assertEquals(saved, store.load())
        store.save(DesktopSession(directory))
        assertEquals(DesktopSession(directory), store.load())
    }

    @Test
    fun `interrupted writes keep the old session intact and remove staging files`() {
        val file = directory.resolve("session.properties")
        val store = DesktopSessionStore(file)
        val old = DesktopSession(directory, QueueSnapshot(listOf("a", "a"), 1, 7000))
        store.save(old)
        assertFalse(writeFileAtomically(file) { stream ->
            stream.write(0)
            throw IOException("interrupted")
        })
        assertEquals(old, store.load())
        assertEquals(listOf(file), Files.list(directory).use { it.toList() })
    }

    @Test
    fun `deleted files preserve the active occurrence of a repeated song`() {
        val saved = QueueSnapshot(listOf("x", "b", "a", "b"), 3, 1100L, originalIndices = listOf(1, 2, 0, 3))
        val result = saved.reconcile(setOf("b", "a"))
        assertEquals(listOf("b", "a", "b"), result.queue)
        assertEquals(2, result.index)
        assertEquals(1100L, result.positionMs)
        assertEquals(listOf(1, 0, 2), result.originalIndices)
    }

    @Test
    fun `deleted current song selects the next available song without seeking`() {
        val saved = QueueSnapshot(listOf("a", "b", "c"), 1, 1100L)
        assertEquals(QueueSnapshot(listOf("a", "c"), 1), saved.reconcile(setOf("a", "c")))
        assertEquals(QueueSnapshot(listOf("a"), 0), saved.reconcile(setOf("a")))
        assertEquals(QueueSnapshot(), saved.reconcile(emptySet()))
    }

    @Test
    fun `invalid metadata cannot cause unsafe queue indices or reintroduce lost tracks`() {
        val file = directory.resolve("state")
        Files.writeString(file, "root=relative\nvolume=222\nindex=9000\nloop=unused\nqueue.0=a\noriginal.0=b\n")
        val saved = DesktopSessionStore(file).load()
        assertNull(saved.root)
        assertEquals(100, saved.volume)
        assertEquals(QueueSnapshot(listOf("a"), 0), saved.playback.reconcile(setOf("a", "b")))
        Files.writeString(file, "index=\\u12xx")
        assertEquals(DesktopSession(), DesktopSessionStore(file).load())
    }

    @Test
    fun `duplicate and out of range shuffle positions fall back to the visible order`() {
        val saved = QueueSnapshot(listOf("a", "b"), 1)
        for (indices in listOf(listOf(0, 0), listOf(-1, 1), listOf(1, 2), listOf(1))) {
            assertEquals(saved, saved.copy(originalIndices = indices).reconcile(setOf("a", "b")))
        }
    }

    @Test
    fun `picker browses only directories and rejects incomplete paths`() {
        val b = Files.createDirectory(directory.resolve("b"))
        val a = Files.createDirectory(directory.resolve("A"))
        val hidden = Files.createDirectory(directory.resolve(".test"))
        val file = Files.createFile(directory.resolve("audio.mp3"))
        assertEquals(listOf(a, b), listFolders(directory.toString())?.children)
        assertEquals(hidden, listFolders(hidden.toString())?.directory)
        assertNull(listFolders(file.toString()))
        assertNull(listFolders("relative"))
        assertNull(listFolders("\u0000"))
    }
}
