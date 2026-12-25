package io.github.zyrouge.symphony.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zyrouge.symphony.ui.theme.bento.BentoTypography
import io.github.zyrouge.symphony.ui.theme.bento.LocalBentoColors

@Composable
fun BentoConfirmationDialog(
    title: @Composable () -> Unit,
    description: @Composable () -> Unit,
    onResult: (Boolean) -> Unit,
    confirmLabel: String,
    cancelLabel: String,
    errorMessage: String? = null,
) {
    val colors = LocalBentoColors.current
    BentoSheetDialog(
        title = title,
        onDismissRequest = { onResult(false) },
        actions = {
            BentoSheetButton(
                label = cancelLabel,
                onClick = { onResult(false) },
            )
            BentoSheetButton(
                label = confirmLabel,
                primary = true,
                onClick = { onResult(true) },
            )
        },
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            ProvideTextStyle(
                BentoTypography.rowTitle.copy(
                    fontWeight = BentoTypography.body.fontWeight,
                    lineHeight = (15 * 1.45).sp,
                    color = colors.sub,
                ),
            ) {
                description()
            }
        }
        BentoSheetError(errorMessage)
    }
}
