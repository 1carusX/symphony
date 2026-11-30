package io.github.zyrouge.symphony.desktop

import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Writes [file] through a temporary file in the same directory that then
 * replaces it, so a failed write leaves the previous content intact. A
 * failure is reported on stderr and otherwise ignored.
 */
internal fun writeFileAtomically(file: Path, write: (OutputStream) -> Unit) {
    runCatching {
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
    }.onFailure { System.err.println("Symphony: could not save $file: $it") }
}
