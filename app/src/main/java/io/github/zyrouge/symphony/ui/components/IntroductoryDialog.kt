package io.github.zyrouge.symphony.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.ui.helpers.ViewContext
import io.github.zyrouge.symphony.ui.theme.bento.BentoTypography
import io.github.zyrouge.symphony.ui.theme.bento.LocalBentoColors

@Composable
fun IntroductoryDialog(
    context: ViewContext,
    onDismissRequest: () -> Unit,
) {
    val strings = context.symphony.t
    val settings = context.symphony.settings
    val checkForUpdates by settings.checkForUpdates.flow.collectAsState()
    val showUpdateToast by settings.showUpdateToast.flow.collectAsState()

    BentoSheetDialog(
        title = "👋 ${strings.HelloThere}",
        onDismissRequest = onDismissRequest,
        actions = {
            BentoSheetButton(
                label = strings.Done,
                primary = true,
                onClick = onDismissRequest,
            )
        },
    ) {
        Text(
            text = strings.IntroductoryMessage.trim(),
            style = BentoTypography.body,
            color = LocalBentoColors.current.sub,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
        BentoSheetSwitchRow(
            title = strings.CheckForUpdates,
            checked = checkForUpdates,
            onCheckedChange = settings.checkForUpdates::setValue,
        )
        BentoSheetSwitchRow(
            title = strings.ShowUpdateToast,
            checked = showUpdateToast,
            enabled = checkForUpdates,
            onCheckedChange = settings.showUpdateToast::setValue,
        )
    }
}
