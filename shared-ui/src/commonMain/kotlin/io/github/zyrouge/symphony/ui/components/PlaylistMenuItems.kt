package io.github.zyrouge.symphony.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.runtime.Composable
import io.github.zyrouge.symphony.i18n.Strings

@Composable
fun BentoPlaylistEditMenuItems(
    strings: Strings,
    onManageSongs: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onDismiss: () -> Unit,
) {
    fun choose(action: () -> Unit) {
        onDismiss()
        action()
    }

    BentoMenuItem(strings.ManageSongs, Icons.Outlined.Edit, { choose(onManageSongs) })
    BentoMenuItem(strings.Rename, Icons.Rounded.Title, { choose(onRename) })
    BentoMenuItem(strings.Export, Icons.Rounded.Upload, { choose(onExport) })
}

@Composable
fun BentoDeletePlaylistMenuItem(strings: Strings, onDelete: () -> Unit) {
    BentoMenuDivider()
    BentoMenuItem(
        label = strings.DeletePlaylist,
        icon = Icons.Outlined.Delete,
        destructive = true,
        onClick = onDelete,
    )
}

@Composable
fun BentoRemoveFromPlaylistMenuItem(strings: Strings, onRemove: () -> Unit) {
    BentoMenuItem(
        label = strings.RemoveFromPlaylist,
        icon = Icons.Outlined.RemoveCircleOutline,
        destructive = true,
        onClick = onRemove,
    )
}
