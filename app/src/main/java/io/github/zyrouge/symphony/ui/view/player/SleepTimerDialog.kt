package io.github.zyrouge.symphony.ui.view.player

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import io.github.zyrouge.symphony.services.radio.Radio
import io.github.zyrouge.symphony.ui.helpers.ViewContext
import io.github.zyrouge.symphony.utils.DurationUtils
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun NowPlayingSleepTimerDialog(
    context: ViewContext,
    sleepTimer: Radio.SleepTimer,
    onDismissRequest: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    fun remaining() = (sleepTimer.endsAt - System.currentTimeMillis()).coerceAtLeast(0L)
    var endsIn by remember(sleepTimer) { mutableLongStateOf(remaining()) }
    var quitOnEnd by remember(sleepTimer) { mutableStateOf(sleepTimer.quitOnEnd) }
    LaunchedEffect(sleepTimer) {
        while (true) {
            endsIn = remaining()
            delay(500L)
        }
    }
    BentoRunningTimerDialog(
        strings = context.symphony.t,
        remaining = DurationUtils.formatMs(endsIn),
        quitOnEnd = quitOnEnd,
        formatMinutes = { formatSleepTimerMinutes(locale, it) },
        onExtend = { context.symphony.radio.setSleepTimer(remaining() + it * 60_000L, quitOnEnd) },
        onQuitChange = {
            quitOnEnd = it
            sleepTimer.quitOnEnd = it
        },
        onStop = context.symphony.radio::clearSleepTimer,
        onDismissRequest = onDismissRequest,
    )
}

@Composable
fun NowPlayingSleepTimerSetDialog(
    context: ViewContext,
    onDismissRequest: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val radio = context.symphony.radio
    val pauseAtEnd by radio.observatory.pauseOnCurrentSongEnd.collectAsState()
    BentoSetTimerDialog(
        strings = context.symphony.t,
        pauseOnCurrentSongEnd = pauseAtEnd,
        formatMinutes = { formatSleepTimerMinutes(locale, it) },
        formatReadout = {
            if (it < 60) it.toString() else "%d:%02d".format(locale, it / 60, it % 60)
        },
        onPauseAtEndChange = radio::setPauseOnCurrentSongEnd,
        onStart = { minutes, quit -> radio.setSleepTimer(minutes * 60_000L, quit) },
        onDismissRequest = onDismissRequest,
    )
}

/** 通过 Android ICU 按当前语言格式化预设时长。 */
private fun formatSleepTimerMinutes(locale: Locale, minutes: Int): String {
    val format = MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT)
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours == 0 -> format.format(Measure(minutes, MeasureUnit.MINUTE))
        rest == 0 -> format.format(Measure(hours, MeasureUnit.HOUR))
        else -> format.formatMeasures(
            Measure(hours, MeasureUnit.HOUR),
            Measure(rest, MeasureUnit.MINUTE),
        )
    }
}
