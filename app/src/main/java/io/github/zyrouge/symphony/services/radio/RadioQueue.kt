package io.github.zyrouge.symphony.services.radio

import io.github.zyrouge.symphony.Symphony
import io.github.zyrouge.symphony.utils.concurrentListOf
import java.util.Base64

class RadioQueue(private val symphony: Symphony) {
    enum class LoopMode {
        None,
        Queue,
        Song;

        companion object {
            val values = enumValues<LoopMode>()
        }
    }

    val originalQueue = concurrentListOf<String>()
    val currentQueue = concurrentListOf<String>()

    private val order = RadioQueueOrder()
    val currentOriginalIndex: Int
        get() = order.originalIndex(currentSongIndex)

    @Volatile
    var currentSongIndex = -1
        internal set(value) {
            field = value
            symphony.radio.onUpdate.dispatch(Radio.Events.Queue.IndexChanged)
        }

    var currentShuffleMode = false
        private set(value) {
            field = value
            symphony.radio.onUpdate.dispatch(Radio.Events.QueueOption.ShuffleModeChanged)
        }

    var currentLoopMode = LoopMode.None
        private set(value) {
            field = value
            symphony.radio.onUpdate.dispatch(Radio.Events.QueueOption.LoopModeChanged)
        }

    /**
     * What the queue was started from (an album, a playlist, ...), shown as
     * "Playing from" in the player. Null when it was started without one.
     */
    var currentSource: String? = null
        internal set

    val currentSongId: String?
        get() = getSongIdAt(currentSongIndex)

    fun hasSongAt(index: Int) = index > -1 && index < currentQueue.size
    fun getSongIdAt(index: Int) = radioSongIdAt(currentQueue, index)

    fun reset() {
        order.indices = null
        originalQueue.clear()
        currentQueue.clear()
        currentSongIndex = -1
        currentSource = null
        symphony.radio.onUpdate.dispatch(Radio.Events.Queue.Cleared)
    }

    fun add(
        songIds: List<String>,
        index: Int? = null,
        options: Radio.PlayOptions = Radio.PlayOptions(),
    ) {
        index?.let {
            originalQueue.addAll(it, songIds)
            currentQueue.addAll(it, songIds)
            order.insert(it, songIds.size)
            if (it <= currentSongIndex) {
                currentSongIndex += songIds.size
            }
        } ?: run {
            val end = currentQueue.size
            originalQueue.addAll(songIds)
            currentQueue.addAll(songIds)
            order.insert(end, songIds.size)
        }
        afterAdd(options)
    }

    fun add(
        songId: String,
        index: Int? = null,
        options: Radio.PlayOptions = Radio.PlayOptions(),
    ) = add(listOf(songId), index, options)

    private fun afterAdd(options: Radio.PlayOptions) {
        if (!symphony.radio.hasPlayer) {
            symphony.radio.play(options)
        }
        symphony.radio.onUpdate.dispatch(Radio.Events.Queue.Modified)
    }

    fun remove(index: Int) = remove(listOf(index))

    fun remove(indices: List<Int>) = remove(indices, restart = true)

    // 错误恢复由 Radio 统一选择下一首，删除坏文件不能再次触发普通移除的自动播放。
    internal fun discardCurrent() = remove(listOf(currentSongIndex), restart = false)

    private fun remove(indices: List<Int>, restart: Boolean) {
        val removed = indices.filterTo(mutableSetOf()) { it in currentQueue.indices }
        if (removed.isEmpty()) return
        val removedOriginal = removed.mapTo(mutableSetOf()) { order.originalIndex(it) }
        order.removeOriginal(removedOriginal)
        removedOriginal.sortedDescending().forEach { originalQueue.removeAt(it) }
        removed.sortedDescending().forEach { currentQueue.removeAt(it) }
        val previous = currentSongIndex
        val removedBefore = removed.count { it < previous }
        if (removedBefore > 0) currentSongIndex = previous - removedBefore
        symphony.radio.onUpdate.dispatch(Radio.Events.Queue.Modified)
        if (restart && previous in removed) {
            symphony.radio.play(Radio.PlayOptions(index = currentSongIndex))
        }
    }

    fun setLoopMode(loopMode: LoopMode) {
        currentLoopMode = loopMode
    }

    fun toggleLoopMode() {
        val next = (currentLoopMode.ordinal + 1) % LoopMode.values.size
        setLoopMode(LoopMode.values[next])
    }

    fun toggleShuffleMode() = setShuffleMode(!currentShuffleMode)

    fun setShuffleMode(to: Boolean) {
        currentShuffleMode = to
        // 普通点播也会调用 setShuffleMode(false)，此时直接保留点击的下标。
        if (to || order.indices != null) {
            val original = ArrayList(originalQueue)
            val selected = order.reorder(original.size, currentSongIndex, to)
            val visible = order.indices?.map(original::get) ?: original
            currentQueue.clear()
            currentQueue.addAll(visible)
            currentSongIndex = selected
        }
        symphony.radio.onUpdate.dispatch(Radio.Events.Queue.Modified)
    }

    fun isEmpty() = originalQueue.isEmpty()

    data class Serialized(
        val currentSongIndex: Int,
        val playedDuration: Long,
        val originalQueue: List<String>,
        val currentQueue: List<String>,
        val shuffled: Boolean,
        val originalIndices: List<Int>? = null,
        val source: String? = null,
    ) {
        internal fun pausedOptions() = Radio.PlayOptions(
            index = currentSongIndex,
            autostart = false,
            startPosition = playedDuration,
        )

        fun serialize() =
            listOfNotNull(
                currentSongIndex.toString(),
                playedDuration.toString(),
                originalQueue.joinToString(","),
                currentQueue.joinToString(","),
                shuffled.toString(),
                // 保留旧格式的前五或六列。来源可以含分号、换行和任意歌单名。
                originalIndices?.joinToString(",") ?: source?.let { "" },
                source?.let { Base64.getEncoder().encodeToString(it.toByteArray()) },
            ).joinToString(";")

        /** 过滤失联曲目时同步压缩原始下标，只有当前条目仍在时才保留进度。 */
        internal fun retainAvailable(available: (String) -> Boolean): Serialized {
            val order = RadioQueueOrder(restoredIndices())
            val removed = currentQueue.indices.filterTo(mutableSetOf()) { !available(currentQueue[it]) }
            val removedOriginal = removed.mapTo(mutableSetOf()) { order.originalIndex(it) }
            val visible = currentQueue.filterIndexed { i, _ -> i !in removed }
            // 旧版本若恰好写入了不匹配的两个队列，以实际可见的队列为准。
            val original = if (order.indices == null) visible else {
                originalQueue.filterIndexed { i, _ -> i !in removedOriginal }
            }
            order.removeOriginal(removedOriginal)
            val selected = currentSongIndex - removed.count { it < currentSongIndex }
            val keepPosition = currentSongIndex in currentQueue.indices && currentSongIndex !in removed
            return copy(
                currentSongIndex = if (selected in visible.indices) selected else 0,
                playedDuration = if (keepPosition) playedDuration.coerceAtLeast(0L) else 0L,
                originalQueue = original,
                currentQueue = visible,
                shuffled = order.indices != null,
                originalIndices = order.indices,
            )
        }

        internal fun restoredIndices(): List<Int>? {
            if (!shuffled || currentQueue.size != originalQueue.size) return null
            val saved = originalIndices
            if (saved != null && saved.size == currentQueue.size) {
                val seen = BooleanArray(originalQueue.size)
                val valid = saved.indices.all { i ->
                    val slot = saved[i]
                    if (slot !in originalQueue.indices || seen[slot] || originalQueue[slot] != currentQueue[i]) {
                        false
                    } else {
                        seen[slot] = true
                        true
                    }
                }
                if (valid) return saved
            }
            // 旧版只存歌曲 ID，按每首歌曲的出现顺序恢复，不能推断当时随机打散的重复项身份。
            val slots = mutableMapOf<String, ArrayDeque<Int>>()
            originalQueue.forEachIndexed { i, id -> slots.getOrPut(id) { ArrayDeque() }.addLast(i) }
            return currentQueue.map { slots[it]?.removeFirstOrNull() ?: return null }
        }

        companion object {
            fun create(queue: RadioQueue, playbackPosition: RadioPlayer.PlaybackPosition) =
                Serialized(
                    currentSongIndex = queue.currentSongIndex,
                    playedDuration = playbackPosition.played,
                    // ArrayList 直接使用写时复制列表的快照，避开 toList 对单元素列表的分步读取。
                    originalQueue = ArrayList(queue.originalQueue),
                    currentQueue = ArrayList(queue.currentQueue),
                    shuffled = queue.currentShuffleMode,
                    originalIndices = queue.order.indices,
                    source = queue.currentSource,
                )

            fun parse(data: String): Serialized? {
                try {
                    val semi = data.split(';', limit = 7)
                    return Serialized(
                        currentSongIndex = semi[0].toInt(),
                        playedDuration = semi[1].toLong(),
                        originalQueue = semi[2].split(","),
                        currentQueue = semi[3].split(","),
                        shuffled = semi[4].toBoolean(),
                        originalIndices = semi.getOrNull(5)?.takeIf { it.isNotEmpty() }
                            ?.split(',')?.map { it.toIntOrNull() ?: -1 },
                        source = semi.getOrNull(6)?.let {
                            try {
                                Base64.getDecoder().decode(it).decodeToString()
                            } catch (_: IllegalArgumentException) {
                                // 来源损坏时仍然保留能读取的队列和进度。
                                null
                            }
                        },
                    )
                } catch (_: Exception) {
                }
                return null
            }
        }
    }

    fun restore(serialized: Serialized, source: String? = serialized.source) {
        if (serialized.originalQueue.isNotEmpty()) {
            symphony.radio.stop(ended = false)
            currentSource = source
            originalQueue.clear()
            originalQueue.addAll(serialized.originalQueue)
            currentQueue.clear()
            currentQueue.addAll(serialized.currentQueue)
            order.indices = serialized.restoredIndices()
            symphony.radio.onUpdate.dispatch(Radio.Events.Queue.Modified)
            currentShuffleMode = serialized.shuffled
            afterAdd(serialized.pausedOptions())
        }
    }
}

/** 在主线程签发和兑现一次恢复请求。重新播放、停止或后来的请求都会使旧请求失效。 */
internal class QueueRestore(private val restore: (RadioQueue.Serialized, String?) -> Unit) {
    private var generation = 0L

    fun cancel() {
        generation++
    }

    fun request(
        source: String? = null,
        onEmpty: () -> Unit = {},
    ): (RadioQueue.Serialized?) -> Unit {
        val ticket = ++generation
        return { saved ->
            if (generation == ticket) {
                cancel()
                if (saved != null && saved.currentQueue.isNotEmpty()) {
                    restore(saved, source ?: saved.source)
                } else {
                    onEmpty()
                }
            }
        }
    }
}

/** CopyOnWriteArrayList 的单次下标读取使用同一份数组，不能先检查长度再取值。 */
internal fun radioSongIdAt(queue: List<String>, index: Int): String? {
    if (index < 0) return null
    return try {
        queue[index]
    } catch (_: IndexOutOfBoundsException) {
        // 异步媒体会话可能在队列清空或缩短后才读取旧下标。
        null
    }
}

/** 随机队列记录“可见位置 → 原始位置”，同一首歌的多次入队仍有各自的身份。 */
internal class RadioQueueOrder(@Volatile var indices: List<Int>? = null) {
    fun originalIndex(index: Int) = indices?.getOrNull(index) ?: index

    fun reorder(size: Int, current: Int, shuffle: Boolean): Int {
        val selected = originalIndex(current).takeIf { it in 0 until size } ?: 0
        if (!shuffle || size == 0) {
            indices = null
            return if (size == 0) -1 else selected
        }
        indices = MutableList(size) { it }.apply {
            removeAt(selected)
            shuffle()
            add(0, selected)
        }
        return 0
    }

    fun insert(index: Int, count: Int) {
        val previous = indices ?: return
        indices = List(previous.size + count) { i ->
            if (i in index until index + count) {
                i
            } else {
                val slot = previous[if (i < index) i else i - count]
                if (slot < index) slot else slot + count
            }
        }
    }

    fun removeOriginal(removed: Set<Int>) {
        val previous = indices ?: return
        if (removed.isEmpty()) return
        val remap = IntArray(previous.size)
        var next = 0
        for (i in remap.indices) {
            remap[i] = if (i in removed) -1 else next++
        }
        indices = previous.mapNotNull { remap[it].takeIf { slot -> slot >= 0 } }.ifEmpty { null }
    }
}
