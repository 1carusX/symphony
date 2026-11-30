package io.github.zyrouge.symphony.desktop

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class AtomicFileWriteTest {
    @Test
    fun `writes the file and leaves no temporary file`(@TempDir dir: Path) {
        val file = dir.resolve("config/settings.properties")
        writeFileAtomically(file) { it.write("one".toByteArray()) }
        writeFileAtomically(file) { it.write("two".toByteArray()) }
        assertEquals("two", Files.readString(file))
        assertEquals(listOf(file), Files.list(file.parent).use { it.toList() })
    }

    @Test
    fun `a failed write keeps the previous content and is reported`(@TempDir dir: Path) {
        val file = dir.resolve("settings.properties")
        Files.writeString(file, "previous")
        val stderr = ByteArrayOutputStream()
        val original = System.err
        System.setErr(PrintStream(stderr, true))
        try {
            writeFileAtomically(file) {
                it.write("partial".toByteArray())
                throw IOException("disk full")
            }
        } finally {
            System.setErr(original)
        }
        assertEquals("previous", Files.readString(file))
        assertEquals(listOf(file), Files.list(dir).use { it.toList() })
        assertTrue(stderr.toString().contains("disk full"))
    }
}
