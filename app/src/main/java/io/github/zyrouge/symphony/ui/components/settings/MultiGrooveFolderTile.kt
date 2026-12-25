package io.github.zyrouge.symphony.ui.components.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.zyrouge.symphony.ui.components.BentoSheetActionRow
import io.github.zyrouge.symphony.ui.components.BentoSheetButton
import io.github.zyrouge.symphony.ui.components.BentoSheetDialog
import io.github.zyrouge.symphony.ui.components.BentoSheetIconWell
import io.github.zyrouge.symphony.ui.components.SubtleCaptionText
import io.github.zyrouge.symphony.ui.components.bentoScrollbar
import io.github.zyrouge.symphony.ui.helpers.ViewContext
import io.github.zyrouge.symphony.ui.theme.bento.LocalBentoColors
import io.github.zyrouge.symphony.utils.SimpleFileSystem
import io.github.zyrouge.symphony.utils.SimplePath

@Composable
fun GrooveFolderPickerDialog(
    context: ViewContext,
    explorer: SimpleFileSystem.Folder,
    onSelect: (SimplePath?) -> Unit,
) {
    val strings = context.symphony.t
    var current by remember(explorer) { mutableStateOf(explorer) }
    val children = remember(current) {
        current.children.values.filterIsInstance<SimpleFileSystem.Folder>().sortedBy { it.name }
    }
    val cancel = { onSelect(null) }
    BentoSheetDialog(
        title = strings.PickFolder,
        onDismissRequest = cancel,
        onBack = current.parent?.let { parent -> { current = parent } },
        scrollable = false,
        tall = true,
        actions = {
            BentoSheetButton(label = strings.Cancel, onClick = cancel)
            BentoSheetButton(
                label = strings.Done,
                primary = true,
                onClick = { onSelect(current.fullPath) },
            )
        },
    ) {
        BentoFolderPathRow(folder = current, onSelect = { current = it })
        if (children.isEmpty()) {
            SubtleCaptionText(strings.NoFoldersFound)
        } else {
            val listState = key(current) { rememberLazyListState() }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .bentoScrollbar(listState, LocalBentoColors.current.muted),
            ) {
                items(children, key = { it.name }) { folder ->
                    BentoSheetActionRow(
                        title = folder.bentoFolderLabel(strings),
                        subtitle = strings.XFolders(folder.childFoldersCount.toString()),
                        leading = { BentoSheetIconWell(Icons.Filled.Folder) },
                        onClick = { current = folder },
                    )
                }
            }
        }
    }
}
