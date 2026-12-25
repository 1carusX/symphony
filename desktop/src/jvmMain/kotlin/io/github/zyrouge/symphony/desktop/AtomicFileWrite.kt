package io.github.zyrouge.symphony.desktop

import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** 先写入同目录临时文件，全部完成后才替换旧版本，写入失败时返回 false 以便重试。 */
internal fun writeFileAtomically(file: Path, write: (OutputStream) -> Unit): Boolean {
    return try {
        val directory = file.toAbsolutePath().parent
        Files.createDirectories(directory)
        val temp = Files.createTempFile(directory, "${file.fileName}.", ".tmp")
        try {
            Files.newOutputStream(temp).use(write)
            Files.move(
                temp,
                file,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } finally {
            Files.deleteIfExists(temp)
        }
        true
    } catch (error: Exception) {
        System.err.println("Symphony: could not save $file: $error")
        false
    }
}
