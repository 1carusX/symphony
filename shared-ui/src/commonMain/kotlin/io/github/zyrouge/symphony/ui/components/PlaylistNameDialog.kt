package io.github.zyrouge.symphony.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.i18n.Strings

/** 新建、导入和重命名共用输入校验、焦点及键盘提交行为。 */
@Composable
fun BentoPlaylistNameDialog(
    strings: Strings,
    onConfirm: (String) -> Unit,
    onDismissRequest: () -> Unit,
    initialTitle: String = "",
    dialogTitle: String = strings.NewPlaylist,
    subtitle: String? = null,
    rename: Boolean = false,
    errorMessage: String? = null,
) {
    var input by remember(initialTitle) {
        mutableStateOf(TextFieldValue(initialTitle, TextRange(initialTitle.length)))
    }
    val focusRequester = remember { FocusRequester() }
    val title = input.text.trim()
    val valid = title.isNotEmpty() && (!rename || title != initialTitle)

    fun submit() {
        if (valid) onConfirm(title)
    }

    BentoSheetDialog(
        title = dialogTitle,
        subtitle = subtitle,
        onDismissRequest = onDismissRequest,
        actions = {
            BentoSheetButton(
                label = strings.Cancel,
                onClick = onDismissRequest,
            )
            BentoSheetButton(
                label = if (rename) strings.Rename else strings.Done,
                primary = true,
                enabled = valid,
                onClick = ::submit,
            )
        },
    ) {
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }
        BentoSheetTextField(
            value = input,
            onValueChange = { input = it },
            label = strings.Name,
            placeholder = strings.Playlist,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .focusRequester(focusRequester),
        )
        BentoSheetError(errorMessage)
    }
}
