package io.github.zyrouge.symphony.utils

data class TimedContent(
    val pairs: List<Pair<Long, String>>,
    val isSynced: Boolean = pairs.firstOrNull()?.first != pairs.lastOrNull()?.first,
) {
    companion object {
        private val timestamp = Regex("""\[\s*(\d{1,8}):([0-5]?\d)(?:\.(\d{1,3}))?\s*]""")
        private val offset = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
        private val metadata = Regex("""\[(?:ar|al|ti|au|by|length|re|ve|offset):.*]""", RegexOption.IGNORE_CASE)

        fun fromLyrics(content: String): TimedContent {
            val lines = content.removePrefix("\uFEFF").lineSequence().map { it.trim() }.toList()
            val offsetMs = lines.firstNotNullOfOrNull {
                offset.matchEntire(it)?.groupValues?.get(1)?.toIntOrNull()
            }?.toLong() ?: 0L
            val timed = mutableListOf<Pair<Long, String>>()
            val plain = mutableListOf<String>()
            for (line in lines) {
                if (metadata.matches(line)) continue
                var cursor = 0
                val times = mutableListOf<Long>()
                while (true) {
                    val match = timestamp.matchAt(line, cursor) ?: break
                    val (minutes, seconds, fraction) = match.destructured
                    val elapsed = (minutes.toLong() * 60 + seconds.toLong()) * 1_000
                    // LRC 小数部分按秒的十进制处理，正偏移表示提前显示。
                    times += (elapsed + fraction.padEnd(3, '0').toLong() - offsetMs).coerceAtLeast(0L)
                    cursor = match.range.last + 1
                }
                val text = line.substring(cursor).trim()
                if (times.isEmpty()) {
                    plain += text
                    if (text.isNotEmpty() && timed.isNotEmpty()) timed += timed.last().first to text
                } else {
                    times.forEach { timed += it to text }
                }
            }
            if (timed.isEmpty()) {
                return TimedContent(plain.dropLastWhile { it.isBlank() }.map { 0L to it }, false)
            }
            // 同一时间的原文和译文合在一行，多个时间标签按播放顺序展开。
            val grouped = timed.groupBy({ it.first }, { it.second }).toSortedMap()
            return TimedContent(
                grouped.map { (time, texts) -> time to texts.joinToString("\n") },
                true,
            )
        }
    }
}
