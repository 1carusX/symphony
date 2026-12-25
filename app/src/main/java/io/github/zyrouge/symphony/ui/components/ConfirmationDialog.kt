package io.github.zyrouge.symphony.ui.components

import androidx.compose.runtime.Composable
import io.github.zyrouge.symphony.ui.helpers.ViewContext

@Composable
fun ConfirmationDialog(
    context: ViewContext,
    title: @Composable () -> Unit,
    description: @Composable () -> Unit,
    onResult: (Boolean) -> Unit,
    confirmLabel: String? = null,
    cancelLabel: String? = null,
) {
    BentoConfirmationDialog(
        title = title,
        description = description,
        onResult = onResult,
        confirmLabel = confirmLabel ?: context.symphony.t.Yes,
        cancelLabel = cancelLabel ?: context.symphony.t.No,
    )
}
