import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO

/** 三个平台共用原始图标。安装包格式直接封装 PNG，避免仓库维护重复的二进制文件。 */
abstract class DesktopIcons : DefaultTask() {
    @get:InputFile abstract val source: RegularFileProperty
    @get:OutputDirectory abstract val destination: DirectoryProperty

    @TaskAction
    fun generate() {
        val directory = destination.get().asFile.apply { mkdirs() }
        var image = ImageIO.read(source.get().asFile)
        val sizes = listOf(1024, 512, 256, 128, 64, 32, 16)
        val png = sizes.associateWith { size ->
            val target = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
            val graphics = target.createGraphics()
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                graphics.drawImage(image, 0, 0, size, size, null)
            } finally {
                graphics.dispose()
            }
            image = target
            ByteArrayOutputStream().apply { ImageIO.write(image, "png", this) }.toByteArray()
        }
        directory.resolve("symphony.png").writeBytes(png.getValue(512))

        val mac = mapOf("ic10" to 1024, "ic09" to 512, "ic08" to 256, "ic07" to 128,
            "icp6" to 64, "icp5" to 32, "icp4" to 16)
        DataOutputStream(directory.resolve("symphony.icns").outputStream()).use { out ->
            out.writeBytes("icns")
            out.writeInt(8 + mac.values.sumOf { 8 + png.getValue(it).size })
            for ((type, size) in mac) {
                val bytes = png.getValue(size)
                out.writeBytes(type)
                out.writeInt(bytes.size + 8)
                out.write(bytes)
            }
        }

        // ICO 的目录使用小端字节序，宽高字段的 0 表示 256 像素。
        val windows = png.filterKeys { it <= 256 }
        val header = ByteBuffer.allocate(6 + 16 * windows.size).order(ByteOrder.LITTLE_ENDIAN)
        header.putShort(0).putShort(1).putShort(windows.size.toShort())
        var offset = header.capacity()
        for ((size, bytes) in windows) {
            header.put(size.toByte()).put(size.toByte()).putShort(0)
                .putShort(1).putShort(32).putInt(bytes.size).putInt(offset)
            offset += bytes.size
        }
        directory.resolve("symphony.ico").outputStream().use { out ->
            out.write(header.array())
            windows.values.forEach(out::write)
        }
    }
}
