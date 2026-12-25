package io.github.zyrouge.symphony.ui.view.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.i18n.Strings
import io.github.zyrouge.symphony.ui.components.BentoSheetButton
import io.github.zyrouge.symphony.ui.components.BentoSheetChip
import io.github.zyrouge.symphony.ui.components.BentoSheetDialog
import io.github.zyrouge.symphony.ui.components.BentoSheetSwitchRow
import io.github.zyrouge.symphony.ui.theme.bento.BentoTypography
import io.github.zyrouge.symphony.ui.theme.bento.LocalBentoColors

private val sleepTimerPresetMinutes = listOf(15, 30, 45, 60, 120)
private val sleepTimerExtendMinutes = listOf(5, 15, 30)
private const val SLEEP_TIMER_DEFAULT_MINUTES = 30
private const val SLEEP_TIMER_STEP_MINUTES = 5
private const val SLEEP_TIMER_MAX_MINUTES = 600

/** 已启动的计时器。计时、暂停与退出由平台负责。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BentoRunningTimerDialog(
    strings: Strings,
    remaining: String,
    quitOnEnd: Boolean,
    formatMinutes: (Int) -> String,
    onExtend: (Int) -> Unit,
    onQuitChange: (Boolean) -> Unit,
    onStop: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    BentoSheetDialog(
        title = strings.SleepTimer,
        onDismissRequest = onDismissRequest,
        actions = {
            BentoSheetButton(
                label = strings.Stop,
                onClick = {
                    onStop()
                    onDismissRequest()
                },
            )
            BentoSheetButton(
                label = strings.Done,
                primary = true,
                onClick = onDismissRequest,
            )
        },
    ) {
        SleepTimerReadout(
            text = remaining,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            sleepTimerExtendMinutes.forEach { minutes ->
                BentoSheetChip(
                    label = "+" + formatMinutes(minutes),
                    selected = false,
                    onClick = { onExtend(minutes) },
                )
            }
        }
        BentoSheetSwitchRow(
            title = strings.QuitAppOnEnd,
            checked = quitOnEnd,
            onCheckedChange = onQuitChange,
        )
    }
}

/** 采用同一组预设、步进和边界，平台提供本地化的时间文本。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BentoSetTimerDialog(
    strings: Strings,
    pauseOnCurrentSongEnd: Boolean,
    formatMinutes: (Int) -> String,
    formatReadout: (Int) -> String,
    onPauseAtEndChange: (Boolean) -> Unit,
    onStart: (Int, Boolean) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var minutes by remember { mutableIntStateOf(SLEEP_TIMER_DEFAULT_MINUTES) }
    var quitOnEnd by remember { mutableStateOf(false) }
    // 曲终时播放器可能自动清除这个一次性设置，不能在确认时写回旧值。
    var pauseAtEnd by remember(pauseOnCurrentSongEnd) { mutableStateOf(pauseOnCurrentSongEnd) }

    BentoSheetDialog(
        title = strings.SleepTimer,
        onDismissRequest = onDismissRequest,
        actions = {
            BentoSheetButton(
                label = strings.Cancel,
                onClick = onDismissRequest,
            )
            BentoSheetButton(
                label = strings.Done,
                primary = true,
                onClick = {
                    if (pauseAtEnd != pauseOnCurrentSongEnd) onPauseAtEndChange(pauseAtEnd)
                    onStart(minutes, quitOnEnd)
                    onDismissRequest()
                },
            )
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SleepTimerStepButton(
                icon = Icons.Rounded.Remove,
                label = "-" + formatMinutes(SLEEP_TIMER_STEP_MINUTES),
                enabled = minutes > SLEEP_TIMER_STEP_MINUTES,
                onClick = {
                    minutes = (minutes - SLEEP_TIMER_STEP_MINUTES)
                        .coerceAtLeast(SLEEP_TIMER_STEP_MINUTES)
                },
            )
            SleepTimerReadout(
                text = formatReadout(minutes),
                modifier = Modifier.widthIn(min = 112.dp),
            )
            SleepTimerStepButton(
                icon = Icons.Rounded.Add,
                label = "+" + formatMinutes(SLEEP_TIMER_STEP_MINUTES),
                enabled = minutes < SLEEP_TIMER_MAX_MINUTES,
                onClick = {
                    minutes = (minutes + SLEEP_TIMER_STEP_MINUTES)
                        .coerceAtMost(SLEEP_TIMER_MAX_MINUTES)
                },
            )
        }
        Text(
            when {
                minutes < 60 -> strings.Minutes
                else -> "${strings.Hours} : ${strings.Minutes}"
            },
            style = BentoTypography.secondary,
            color = LocalBentoColors.current.sub,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            sleepTimerPresetMinutes.forEach { preset ->
                BentoSheetChip(
                    label = formatMinutes(preset),
                    selected = preset == minutes,
                    onClick = { minutes = preset },
                )
            }
        }
        BentoSheetSwitchRow(
            title = strings.PauseOnCurrentSongEnd,
            checked = pauseAtEnd,
            onCheckedChange = { pauseAtEnd = it },
        )
        BentoSheetSwitchRow(
            title = strings.QuitAppOnEnd,
            checked = quitOnEnd,
            onCheckedChange = { quitOnEnd = it },
        )
    }
}

@Composable
private fun SleepTimerReadout(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = BentoTypography.statLarge.copy(fontFeatureSettings = "tnum"),
        color = LocalBentoColors.current.fg,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier.padding(vertical = 8.dp),
    )
}

@Composable
private fun SleepTimerStepButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalBentoColors.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(colors.raised)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = colors.fg)
    }
}
