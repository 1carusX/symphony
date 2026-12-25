package io.github.zyrouge.symphony.ui.model

data class UiLyrics(val lines: List<Pair<Long, String>>, val synced: Boolean) {
    fun activeIndex(positionMs: Long): Int {
        if (!synced) return -1
        val found = lines.binarySearch { it.first.compareTo(positionMs) }
        return if (found >= 0) found else -found - 2
    }
}
