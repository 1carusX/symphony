package io.github.zyrouge.symphony.ui.view.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.zyrouge.symphony.ui.adapters.toUiSong
import io.github.zyrouge.symphony.ui.components.bentoSystemBottomInset
import io.github.zyrouge.symphony.ui.helpers.ViewContext
import io.github.zyrouge.symphony.ui.theme.LocalStrings

@Composable
internal fun BentoPlayerPanel(
    context: ViewContext,
    data: BentoPlayerData,
    level: BentoPlayerLevel,
    stage: BentoPlayerStage,
    compact: Boolean,
    short: Boolean,
    canResize: Boolean,
    onLevelChange: (BentoPlayerLevel) -> Unit,
    onStageChange: (BentoPlayerStage) -> Unit,
    onClose: () -> Unit,
    onScrimAlphaChange: (Float) -> Unit,
) {
    var showSpeedPitchDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    val additionalInfo by context.symphony.settings.nowPlayingAdditionalInfo.flow.collectAsState()
    val seekControls by context.symphony.settings.nowPlayingSeekControls.flow.collectAsState()

    val source by context.symphony.radio.observatory.queueSource.collectAsState()
    PlayerPanelLayout(
        strings = LocalStrings.current,
        song = data.song.toUiSong(),
        source = source,
        level = level,
        compact = compact,
        short = short,
        canResize = canResize,
        seekControls = seekControls,
        navigationBottomInset = bentoSystemBottomInset(),
        onLevelChange = onLevelChange,
        onClose = onClose,
        onScrimAlphaChange = onScrimAlphaChange,
        artwork = { modifier ->
            AsyncImage(
                data.song.createArtworkImageRequest(context.symphony).build(),
                null,
                contentScale = ContentScale.Crop,
                modifier = modifier,
            )
        },
        stage = { modifier -> BentoPlayerStageView(context, data, stage, onStageChange, modifier) },
        title = { BentoPlayerTitle(context, data) },
        seek = { BentoPlayerSeek(context, data) },
        transport = { shortControls ->
            BentoPlayerTransport(context, data, shortControls) { showSleepTimerDialog = true }
        },
        extras = { compactControls ->
            BentoPlayerExtras(
                context = context,
                data = data,
                stage = stage,
                compact = compactControls,
                onStageChange = onStageChange,
                onShowSpeed = { showSpeedPitchDialog = true },
                onShowPitch = { showSpeedPitchDialog = true },
                onShowSleepTimer = { showSleepTimerDialog = true },
                onClosePlayer = onClose,
            )
        },
        extraTitleHeight = if (additionalInfo && bentoPlayerFormatLine(context, data.song) != null) {
            PLAYER_FORMAT_LINE_HEIGHT_DP.dp
        } else {
            0.dp
        },
    )

    if (showSpeedPitchDialog) {
        NowPlayingSpeedPitchDialog(
            context = context,
            currentSpeed = data.currentSpeed,
            currentPitch = data.currentPitch,
            persistedSpeed = data.persistedSpeed,
            persistedPitch = data.persistedPitch,
            onDismissRequest = { showSpeedPitchDialog = false },
        )
    }
    if (showSleepTimerDialog) {
        data.sleepTimer?.let {
            NowPlayingSleepTimerDialog(
                context = context,
                sleepTimer = it,
                onDismissRequest = { showSleepTimerDialog = false },
            )
        } ?: NowPlayingSleepTimerSetDialog(
            context = context,
            onDismissRequest = { showSleepTimerDialog = false },
        )
    }
}
