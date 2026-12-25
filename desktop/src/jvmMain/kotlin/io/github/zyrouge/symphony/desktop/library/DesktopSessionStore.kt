package io.github.zyrouge.symphony.desktop.library

import io.github.zyrouge.symphony.desktop.writeFileAtomically
import io.github.zyrouge.symphony.ui.contracts.UiLoopMode
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

data class DesktopSession(
    val root: Path? = null,
    val playback: QueueSnapshot = QueueSnapshot(),
    val favorites: Set<String> = emptySet(),
    val volume: Int = 80,
)

data class QueueSnapshot(
    val queue: List<String> = emptyList(),
    val index: Int = -1,
    val positionMs: Long = 0L,
    val loopMode: UiLoopMode = UiLoopMode.NONE,
    /** 随机队列每个位置对应的原始下标，区分同一首歌的多次入队。 */
    val originalIndices: List<Int>? = null,
) {
    /** 按队列位置而非歌曲 ID 修正索引，保留重复入队的同一首歌。 */
    fun reconcile(available: Set<String>): QueueSnapshot {
        return retain { queue[it] in available }
    }

    fun retain(keep: (Int) -> Boolean): QueueSnapshot {
        val kept = queue.indices.filter(keep)
        if (kept.isEmpty()) return QueueSnapshot(loopMode = loopMode)
        val next = kept.indexOfFirst { it >= index }.let { if (it < 0) kept.lastIndex else it }
        val original = originalIndices?.takeIf { indices ->
            indices.size == queue.size && indices.all { it in queue.indices } && indices.toSet().size == queue.size
        }?.let { indices ->
            // 先标出保留项，再按原顺序压缩下标，整批移除的时间复杂度为 O(n)。
            val remap = IntArray(queue.size) { -1 }
            kept.forEach { remap[indices[it]] = 0 }
            var rank = 0
            for (i in remap.indices) {
                if (remap[i] == 0) remap[i] = rank++
            }
            kept.map { remap[indices[it]] }
        }
        return copy(
            queue = kept.map(queue::get),
            index = next,
            positionMs = if (kept[next] == index) positionMs.coerceAtLeast(0L) else 0L,
            originalIndices = original,
        )
    }
}

class DesktopSessionStore(
    private val file: Path = defaultFile(),
) {
    fun load(): DesktopSession = runCatching {
        if (!Files.isRegularFile(file)) return DesktopSession()
        val data = Properties()
        Files.newInputStream(file).use(data::load)
        DesktopSession(
            root = data.getProperty("root")?.let { path ->
                runCatching { Path.of(path) }.getOrNull()?.takeIf { it.isAbsolute }
            },
            playback = QueueSnapshot(
                queue = data.tracks("queue"),
                index = data.getProperty("index")?.toIntOrNull() ?: -1,
                positionMs = data.getProperty("positionMs")?.toLongOrNull() ?: 0L,
                loopMode = UiLoopMode.entries.find { it.name == data.getProperty("loop") }
                    ?: UiLoopMode.NONE,
                originalIndices = data.tracks("original").takeIf { it.isNotEmpty() }
                    ?.map { it.toIntOrNull() ?: -1 },
            ),
            favorites = data.tracks("favorite").toSet(),
            volume = data.getProperty("volume")?.toIntOrNull()?.coerceIn(0, 100) ?: 80,
        )
    }.getOrElse { DesktopSession() }

    fun save(session: DesktopSession): Boolean {
        val data = Properties()
        session.root?.let { data.setProperty("root", it.toString()) }
        data.setProperty("index", session.playback.index.toString())
        data.setProperty("positionMs", session.playback.positionMs.toString())
        data.setProperty("loop", session.playback.loopMode.name)
        data.setProperty("volume", session.volume.toString())
        data.writeTracks("queue", session.playback.queue)
        session.playback.originalIndices?.let { data.writeTracks("original", it.map(Int::toString)) }
        data.writeTracks("favorite", session.favorites)
        return writeFileAtomically(file) { data.store(it, "Symphony") }
    }

    // 独立属性保留文件名中的换行与标点，读取时不信任外部提供的列表长度。
    private fun Properties.tracks(key: String): List<String> = buildList {
        while (true) add(getProperty("$key.$size") ?: break)
    }

    private fun Properties.writeTracks(key: String, ids: Collection<String>) {
        ids.forEachIndexed { index, id -> setProperty("$key.$index", id) }
    }

    companion object {
        fun defaultFile(): Path {
            val stateHome = System.getenv("XDG_STATE_HOME")?.takeIf { it.isNotBlank() }
                ?: (System.getProperty("user.home") + "/.local/state")
            return Path.of(stateHome, "symphony", "session.properties")
        }
    }
}
