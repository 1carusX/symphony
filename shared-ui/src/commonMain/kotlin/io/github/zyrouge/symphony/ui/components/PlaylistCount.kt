package io.github.zyrouge.symphony.ui.components

/** 仅当部分已存歌曲无法解析时显示分母，普通歌单仍使用原来的数量和复数规则。 */
fun playlistCountValue(available: Int, stored: Int): String =
    if (stored > available) "$available/$stored" else available.toString()

/** 已选列表可能含有无法解析的 ID。另行保留的条目没有 ID，只计入保存数。 */
internal fun playlistSelectionCountValue(
    selected: List<String>,
    libraryIds: Set<String>,
    unavailableCount: Int,
): String = playlistCountValue(
    available = selected.count { it in libraryIds },
    stored = selected.size + unavailableCount,
)
