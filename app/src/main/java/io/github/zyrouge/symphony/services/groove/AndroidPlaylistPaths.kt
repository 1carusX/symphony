package io.github.zyrouge.symphony.services.groove

/** 只查找 SAF 曲库已经索引的路径。原始文档 ID 和歌单内容不做持久化改写。 */
internal class AndroidPlaylistPaths(
    playlistPath: String?,
    private val songs: Map<String, String>,
) {
    private val parent = playlistPath?.let(::documentPath)?.let { path ->
        val volume = path.substringBefore(':', "primary")
        val directory = path.substringAfter(':').substringBeforeLast('/', "")
        "$volume:$directory"
    }

    fun resolve(entry: String): String? {
        songs[entry]?.let { return it }
        if (entry.isBlank() || "://" in entry) return null
        val path = documentPath(entry)
        if (':' in path.substringBefore('/')) return lookup(path)
        if (path.startsWith('/')) {
            val absolute = path.removePrefix("/")
            lookup(absolute.replaceFirst("/", ":"))?.let { return it }
            return lookup("primary:$absolute")
        }
        return parent?.let { lookup("$it/$path") } ?: lookup("primary:$path")
    }

    /** 编辑面板只删除可见项、在末尾追加新选择。无法解析的路径按原顺序留在歌单中。 */
    fun applySelection(
        storedPaths: List<String>,
        selectedIds: List<String>,
        pathOf: (String) -> String?,
    ): List<String>? = buildList {
        var next = 0
        for (path in storedPaths) {
            val id = resolve(path)
            if (id == null) {
                add(path)
            } else if (id == selectedIds.getOrNull(next)) {
                add(path)
                next++
            }
        }
        // 重扫使新增项的 ID 失效时，放弃整次编辑，避免只写入部分选择。
        for (i in next until selectedIds.size) add(pathOf(selectedIds[i]) ?: return null)
    }

    private fun lookup(path: String): String? {
        val volume = path.substringBefore(':')
        val segments = mutableListOf<String>()
        for (part in path.substringAfter(':').split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (segments.removeLastOrNull() == null) return null
                else -> segments.add(part)
            }
        }
        val relative = segments.joinToString("/")
        return songs["$volume:$relative"] ?: songs["$volume:/$relative"]
    }

    private companion object {
        // 小米的单文件选择器在 primary: 后保留了完整的模拟存储前缀，目录选择器没有。
        val emulatedStorage = Regex("^(?:primary:)?/storage/emulated/[0-9]+/")

        fun documentPath(value: String) = value.replace('\\', '/').replaceFirst(emulatedStorage, "primary:")
    }
}
