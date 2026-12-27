package io.github.zyrouge.symphony.desktop.library

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.api.io.TempDir

class DesktopM3uTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun portableNamesAvoidReservedCharactersAndDevices() {
        assertEquals("_CON.live", DesktopM3u.fileBase("CON.live"))
        assertEquals("_lpt9", DesktopM3u.fileBase("lpt9. "))
        assertEquals("Symphony", DesktopM3u.fileBase("..."))
        assertEquals("听_ _A_B_", DesktopM3u.fileBase("听: \"A|B\""))
        assertEquals("a".repeat(59), DesktopM3u.fileBase("a".repeat(59) + "🎶"))
    }

    @Test
    fun readsRelativeWindowsPathsWithoutProbingTheEntry() {
        val source = Files.writeString(directory.resolve("mix.m3u8"), ".\\音乐\\1.mp3\n./音乐/1.mp3")
        val id = directory.resolve("音乐/1.mp3").toString()
        assertEquals(listOf(id, id), DesktopM3u.read(source, setOf(id))?.trackIds)
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    fun windowsPreservesTheOriginalIdWhenCaseDiffers() {
        val id = directory.resolve("Track.MP3").toString()
        val source = Files.writeString(directory.resolve("mix.m3u8"), "track.mp3")
        assertEquals(listOf(id), DesktopM3u.read(source, setOf(id))?.trackIds)
    }

    @Test
    fun `local references match the library in order with duplicates and unmatched counts`() {
        val a = directory.resolve("中文 song.mp3")
        val b = directory.resolve("song.flac")
        val source = Files.writeString(
            directory.resolve("evening.set.M3U"),
            "\uFEFF#EXTM3U\r\n#EXTINF:1,Song\r\n./中文 song.mp3\r\n" +
                "$b\n${a.toUri()}\nhttp://example.org/test.mp3\n../outside.mp3\n\u0000\n",
        )
        val result = DesktopM3u.read(source, setOf(a.toString(), b.toString()))
        assertEquals(ImportedPlaylist("evening.set", listOf(a, b, a).map { it.toString() }, 6), result)
    }

    @Test
    fun `empty and oversized playlists do not create entries`() {
        val source = directory.resolve("bad.m3u8")
        Files.writeString(source, "#EXTM3U\nmissing.mp3")
        assertNull(DesktopM3u.read(source, emptySet()))
        Files.writeString(source, "a.mp3\n" + "x".repeat(4 * 1024 * 1024))
        assertNull(DesktopM3u.read(source, setOf(directory.resolve("a.mp3").toString())))
        assertNull(DesktopM3u.read(directory, emptySet()))
    }

    @Test
    fun `export never overwrites files and round trips hash names and relative references`() {
        val target = Files.createDirectory(directory.resolve("mix"))
        val a = Files.createFile(target.resolve("#1.flac")).toString()
        val b = Files.createFile(directory.resolve("2.mp3")).toString()
        val ids = listOf(b, a, b)
        val existing = Files.writeString(target.resolve("Set.m3u8"), "original")
        val output = DesktopM3u.write(target, "Set", ids)
        assertEquals("original", Files.readString(existing))
        assertEquals("Set (2).m3u8", output.fileName.toString())
        assertEquals("./../2.mp3\n./#1.flac\n./../2.mp3", Files.readString(output))
        assertEquals(ids, DesktopM3u.read(output, ids.toSet())?.trackIds)
        val unsafe = DesktopM3u.write(target, "../trick", ids)
        assertEquals(target, unsafe.parent)
    }

    @Test
    fun nestedAliasesKeepPortableReferencesAndTheOriginalLibraryId() {
        val real = Files.createDirectories(directory.resolve("private/var"))
        val alias = Files.createSymbolicLink(directory.resolve("var"), real)
        val album = Files.createDirectories(alias.resolve("Music/Album"))
        val id = Files.createFile(album.resolve("1.mp3")).toString()
        val output = DesktopM3u.write(album, "mix", listOf(id))
        assertEquals(album, output.parent)
        assertEquals("./1.mp3", Files.readString(output))
        val secondLink = Files.createSymbolicLink(alias.resolve("MusicLink"), album.parent)
        val linked = secondLink.resolve("Album/mix.m3u8")
        assertEquals(listOf(id), DesktopM3u.read(linked, setOf(id))?.trackIds)
    }

    @Test
    fun `playlists in a linked root resolve to the same ids as the scan`() {
        val real = Files.createDirectory(directory.resolve("real"))
        val link = Files.createSymbolicLink(directory.resolve("music"), real)
        val id = Files.createFile(real.resolve("1.mp3")).toString()
        val output = DesktopM3u.write(link, "list", listOf(id))
        assertEquals("./1.mp3", Files.readString(output))
        assertEquals(listOf(id), DesktopM3u.read(link.resolve("list.m3u8"), setOf(id))?.trackIds)
    }

    @Test
    fun `relative entries prefer the scanned path when a parent is a symbolic link`() {
        val real = Files.createDirectory(directory.resolve("real"))
        val sub = Files.createDirectory(real.resolve("sub"))
        val link = Files.createSymbolicLink(directory.resolve("link"), real)
        val selected = link.resolve("sub")
        val source = Files.writeString(selected.resolve("list.m3u8"), "./1.mp3\nmissing.mp3\n./1.mp3")
        // 只有已扫描的 ID，故意不创建音频文件，验证导入不会逐项查询磁盘。
        val original = selected.resolve("1.mp3").toString()
        val resolved = sub.resolve("1.mp3").toString()
        val both = setOf(original, resolved)
        assertEquals(listOf(original, original), DesktopM3u.read(source, both)?.trackIds)
        assertEquals(listOf(original, original), DesktopM3u.read(source, setOf(original))?.trackIds)
        assertEquals(listOf(resolved, resolved), DesktopM3u.read(source, setOf(resolved))?.trackIds)
    }

    @Test
    fun `failed export identifies the unreadable file and leaves no partial output`() {
        val missing = directory.resolve("missing.flac")
        val valid = Files.createFile(directory.resolve("song.flac"))
        val error = assertThrows(UnreadablePlaylistTrack::class.java) {
            DesktopM3u.write(directory, "mix", listOf(valid.toString(), missing.toString()))
        }
        assertEquals(missing, error.file)
        assertTrue(Files.notExists(directory.resolve("mix.m3u8")))
    }

    @Test
    fun `missing or multiline tracks fail before creating an output file`() {
        // Windows 在解析文件名时就会拒绝换行，Unix 则在导出检查阶段拒绝。
        val bad = directory.toString() + "/a\nb.flac"
        if (directory.fileSystem.separator == "/") Files.createFile(Path.of(bad))
        for (ids in listOf(listOf(bad), listOf("/missing"), emptyList())) {
            assertThrows(IllegalArgumentException::class.java) { DesktopM3u.write(directory, "mix", ids) }
        }
        assertTrue(Files.notExists(directory.resolve("mix.m3u8")))
    }
}
