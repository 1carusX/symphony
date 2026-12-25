package io.github.zyrouge.symphony.services.groove

/**
 * 将展示行定位回原歌单。稳定排序不会改变同一首歌各次出现的先后，整体倒序则从末尾计数。
 * 只在选择操作时查找，不为每一行建立副本。失联曲目仍占用原歌单位置。
 */
fun playlistSourceIndex(
    storedIds: List<String?>,
    displayedIds: List<String>,
    displayedIndex: Int,
    reversed: Boolean = false,
): Int? {
    val id = displayedIds.getOrNull(displayedIndex) ?: return null
    var earlier = (0 until displayedIndex).count { displayedIds[it] == id }
    val positions = if (reversed) storedIds.indices.reversed() else storedIds.indices
    for (position in positions) {
        if (storedIds[position] != id) continue
        if (earlier == 0) return position
        earlier--
    }
    return null
}
