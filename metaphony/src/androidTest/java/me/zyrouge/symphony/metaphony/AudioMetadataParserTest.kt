package me.zyrouge.symphony.metaphony

import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AudioMetadataParserTest {
    @Test
    fun testFlac() = assertMetadata("audio.flac")

    @Test
    fun testOgg() = assertMetadata("audio.ogg")

    @Test
    fun testMp3() = assertMetadata("audio.mp3")

    @Test
    fun testMp3Id23() = assertMetadata("audio-id3v2.3.mp3")

    @Test
    fun testMp3Id24() = assertMetadata("audio-id3v2.4.mp3")

    private fun readFixture(name: String): AudioMetadata {
        // openFd 返回 APK 本身的描述符和区段偏移。JNI 接收的是从零开始的独立音频文件。
        val context = InstrumentationRegistry.getInstrumentation().context
        val audio = File.createTempFile("taglib-", name, context.cacheDir)
        try {
            context.assets.open(name).use { input ->
                audio.outputStream().use { output -> input.copyTo(output) }
            }
            return ParcelFileDescriptor.open(audio, ParcelFileDescriptor.MODE_READ_ONLY).use { file ->
                // 与应用路径相同，TagLib 接管并关闭描述符。
                checkNotNull(AudioMetadataParser.parse(name, file.detachFd()))
            }
        } finally {
            audio.delete()
        }
    }

    private fun assertMetadata(name: String) {
        val metadata = readFixture(name)
        assertEquals("Demo Audio", metadata.title)
        assertEquals("Demo Album", metadata.album)
        val artists = if (name == "audio-id3v2.4.mp3") {
            setOf("Demo Artist 1", "Demo Artist 2")
        } else {
            setOf("Demo Artist 1; Demo Artist 2")
        }
        assertEquals(artists, metadata.artists)
        assertEquals(setOf("Demo Artist 2"), metadata.albumArtists)
        assertTrue(metadata.composers.isEmpty())
        assertEquals(setOf("Rap", "Rock"), metadata.genres)
        assertNull(metadata.discNumber)
        assertNull(metadata.discTotal)
        assertEquals(1, metadata.trackNumber)
        assertEquals(2, metadata.trackTotal)
        assertNull(metadata.date)
        assertNull(metadata.lyrics)
        // 一秒静音样本扣除元数据，FLAC 剩 162 字节，Vorbis 剩 279 字节。
        // 三份 MP3 的 Info 头都记录了 40 帧、16926 字节，每帧 1152 个采样。
        val expectedKbps = when (name) {
            "audio.flac" -> 1
            "audio.ogg" -> 2
            else -> 130
        }
        assertEquals(expectedKbps, metadata.bitrate)
        assertEquals(1, metadata.lengthInSeconds)
        assertEquals(44100, metadata.sampleRate)
        assertEquals(2, metadata.channels)
        val cover = metadata.pictures.single()
        assertEquals("Front Cover", cover.pictureType)
        assertEquals("image/png", cover.mimeType)
        assertTrue(cover.data.isNotEmpty())
    }
}
