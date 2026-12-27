package io.github.zyrouge.symphony.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.desktop.library.FolderListing
import io.github.zyrouge.symphony.desktop.library.listFolders
import io.github.zyrouge.symphony.i18n.Strings
import io.github.zyrouge.symphony.ui.components.BentoSheetActionRow
import io.github.zyrouge.symphony.ui.components.BentoSheetButton
import io.github.zyrouge.symphony.ui.components.BentoSheetDialog
import io.github.zyrouge.symphony.ui.components.BentoSheetIconWell
import io.github.zyrouge.symphony.ui.components.BentoSheetTextField
import io.github.zyrouge.symphony.ui.theme.bento.BentoTypography
import io.github.zyrouge.symphony.ui.theme.bento.LocalBentoColors
import java.io.File
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// 曲库 ID 和文件夹路径都由本机 Path 生成。保留根目录的分隔符，避免误匹配同名前缀。
internal fun folderPrefix(path: String, separator: Char = File.separatorChar) =
    path.trimEnd(separator) + separator

@Composable
internal fun DesktopFolderDialog(
    strings: Strings,
    initial: Path?,
    onOpen: (Path) -> Unit,
    onDismiss: () -> Unit,
    title: String = strings.ChooseMusicFolder,
    confirmLabel: String = strings.OpenFolder,
    pickPlaylist: Boolean = false,
) {
    fun field(path: Path) = path.toString().let { TextFieldValue(it, TextRange(it.length)) }
    var input by remember { mutableStateOf(field(initial ?: Path.of(System.getProperty("user.home")))) }
    val text = input.text
    val listing by key(text) {
        produceState<FolderListing?>(null) {
            delay(150)
            value = withContext(Dispatchers.IO) { listFolders(text, pickPlaylist) ?: FolderListing(null, emptyList()) }
        }
    }
    val valid = listing?.directory
    val colors = LocalBentoColors.current
    BentoSheetDialog(
        title = title,
        onDismissRequest = onDismiss,
        scrollable = false,
        actions = {
            BentoSheetButton(label = strings.Cancel, onClick = onDismiss)
            if (!pickPlaylist) {
                BentoSheetButton(
                    label = confirmLabel,
                    primary = true,
                    enabled = valid != null,
                    onClick = { valid?.let(onOpen) },
                )
            }
        },
    ) {
        BentoSheetTextField(
            value = input,
            onValueChange = { input = it },
            label = strings.Path,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        )
        Box(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(min = 120.dp, max = 340.dp)) {
            if (valid == null) {
                Text(
                    if (listing == null) strings.Loading else strings.FileIsNotReadable,
                    style = BentoTypography.secondary,
                    color = colors.mutedText,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                LazyColumn {
                    valid.parent?.let { parent ->
                        item {
                            BentoSheetActionRow(
                                title = "..",
                                onClick = { input = field(parent) },
                                leading = { BentoSheetIconWell(Icons.Rounded.ArrowUpward) },
                            )
                        }
                    }
                    items(listing?.otherDrives.orEmpty(), key = { it.toString() }) { drive ->
                        BentoSheetActionRow(
                            title = drive.toString(),
                            onClick = { input = field(drive) },
                            leading = { BentoSheetIconWell(Icons.Rounded.Folder) },
                        )
                    }
                    items(listing?.playlists.orEmpty(), key = { it.toString() }) { file ->
                        BentoSheetActionRow(
                            title = file.fileName.toString(),
                            onClick = { onOpen(file) },
                            leading = { BentoSheetIconWell(Icons.Rounded.MusicNote) },
                        )
                    }
                    items(listing?.children.orEmpty(), key = { it.toString() }) { folder ->
                        BentoSheetActionRow(
                            title = folder.fileName.toString(),
                            onClick = { input = field(folder) },
                            leading = { BentoSheetIconWell(Icons.Rounded.Folder) },
                        )
                    }
                }
            }
        }
    }
}
