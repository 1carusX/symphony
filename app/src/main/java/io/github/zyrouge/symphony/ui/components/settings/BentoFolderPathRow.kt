package io.github.zyrouge.symphony.ui.components.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.i18n.Strings
import io.github.zyrouge.symphony.ui.theme.LocalStrings
import io.github.zyrouge.symphony.ui.theme.bento.BentoRadii
import io.github.zyrouge.symphony.ui.theme.bento.BentoTypography
import io.github.zyrouge.symphony.ui.theme.bento.LocalBentoColors
import io.github.zyrouge.symphony.utils.SimpleFileSystem

internal fun SimpleFileSystem.Folder.bentoFolderLabel(strings: Strings): String = when {
    parent == null -> strings.LocalStorage
    parent?.parent == null -> bentoReadableFolderPath(name, strings.InternalStorage, strings::StorageX)
    else -> name
}

// 文档树名称可能包含斜杠，点击时直接定位祖先目录，避免拆分或重新解析路径。
internal fun SimpleFileSystem.Folder.breadcrumbs() =
    generateSequence(this) { it.parent }.toList().asReversed()

/** 文件浏览页和曲库子目录选择器共用同一个路径栏。 */
@Composable
internal fun BentoFolderPathRow(
    folder: SimpleFileSystem.Folder,
    modifier: Modifier = Modifier,
    onSelect: (SimpleFileSystem.Folder) -> Unit,
) {
    val strings = LocalStrings.current
    val colors = LocalBentoColors.current
    val folders = remember(folder) { folder.breadcrumbs() }
    val scrollState = rememberScrollState()
    LaunchedEffect(folder, scrollState.maxValue) {
        scrollState.scrollTo(scrollState.maxValue)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BentoRadii.TILE.dp))
            .background(colors.surface)
            .horizontalScroll(scrollState)
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        folders.forEach { entry ->
            val current = entry === folder
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (current) colors.tonal else Color.Transparent)
                    .clickable { onSelect(entry) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    entry.bentoFolderLabel(strings),
                    style = BentoTypography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = if (current) colors.onTonal else colors.sub,
                    maxLines = 1,
                )
            }
            if (!current) {
                Text("/", style = BentoTypography.secondary, color = colors.muted)
            }
        }
    }
}
