package io.github.zyrouge.symphony.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.desktop.player.DesktopSleepTimer
import io.github.zyrouge.symphony.i18n.Strings
import io.github.zyrouge.symphony.ui.components.BentoMiniPlayerCapsule
import io.github.zyrouge.symphony.ui.components.BentoPlayerExtraButton
import io.github.zyrouge.symphony.ui.components.BentoPlayerIconButton
import io.github.zyrouge.symphony.ui.components.BentoPlayerQueue
import io.github.zyrouge.symphony.ui.components.BentoPlayerTitle
import io.github.zyrouge.symphony.ui.components.BentoPlayerTransport
import io.github.zyrouge.symphony.ui.components.BentoSeekRow
import io.github.zyrouge.symphony.ui.components.BentoSlider
import io.github.zyrouge.symphony.ui.components.MiniPlayerActions
import io.github.zyrouge.symphony.ui.components.MiniPlayerLabels
import io.github.zyrouge.symphony.ui.components.PlayerMode
import io.github.zyrouge.symphony.ui.components.QueueEntry
import io.github.zyrouge.symphony.ui.components.formatBentoDurationMinutes
import io.github.zyrouge.symphony.ui.model.UiLyrics
import io.github.zyrouge.symphony.ui.model.UiPlaybackPosition
import io.github.zyrouge.symphony.ui.model.UiSong
import io.github.zyrouge.symphony.ui.theme.bento.BentoSizes
import io.github.zyrouge.symphony.ui.theme.bento.BentoTypography
import io.github.zyrouge.symphony.ui.theme.bento.BentoWindowClass
import io.github.zyrouge.symphony.ui.theme.bento.LocalBentoColors
import io.github.zyrouge.symphony.ui.theme.bento.rememberBentoWindowClass
import io.github.zyrouge.symphony.ui.view.player.BentoPlayerLevel
import io.github.zyrouge.symphony.ui.view.player.BentoPlayerStage
import io.github.zyrouge.symphony.ui.view.player.BentoRunningTimerDialog
import io.github.zyrouge.symphony.ui.view.player.BentoSetTimerDialog
import io.github.zyrouge.symphony.ui.view.player.PlayerPanelLayout
import io.github.zyrouge.symphony.ui.view.player.PlayerLyrics
import io.github.zyrouge.symphony.ui.view.player.PlayerStage
import io.github.zyrouge.symphony.ui.view.player.bentoSleepTimerMinutesLeft
import io.github.zyrouge.symphony.ui.view.player.bentoSleepTimerNextMinuteDelayMs
import io.github.zyrouge.symphony.ui.view.player.nextBentoSleepTimerMinutes
import io.github.zyrouge.symphony.ui.view.player.playerTransportLabels
import io.github.zyrouge.symphony.ui.view.player.playerTransportPlayModeLabel
import io.github.zyrouge.symphony.utils.DurationUtils
import java.nio.file.Path
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
internal fun NowPlayingBar(
    strings: Strings,
    song: UiSong,
    isPlaying: Boolean,
    mode: PlayerMode,
    positionMs: Long,
    durationMs: Long,
    volume: Int,
    artwork: @Composable (UiSong, Modifier) -> Unit,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onCycleMode: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onVolume: (Int) -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        val narrow = maxWidth < 760.dp
        val width = if (narrow) maxWidth else maxWidth - 216.dp
        val alignment = if (maxWidth < 992.dp && !narrow) Alignment.CenterStart else Alignment.Center
        Box(modifier = Modifier.align(alignment).widthIn(max = minOf(width, 560.dp))) {
            BentoMiniPlayerCapsule(
                song = song,
                isPlaying = isPlaying,
                progressRatio = when {
                    durationMs > 0 -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                    else -> 0f
                },
                artwork = { modifier -> artwork(song, modifier) },
                short = false,
                showPrevious = true,
                trackControls = true,
                seekControls = false,
                textMarquee = true,
                seekBackSeconds = 15,
                seekForwardSeconds = 30,
                labels = MiniPlayerLabels(
                    play = strings.Play,
                    pause = strings.Pause,
                    previous = strings.Previous,
                    next = strings.Next,
                    seekBack = strings.BackXSeconds("15"),
                    seekForward = strings.ForwardXSeconds("30"),
                ),
                actions = MiniPlayerActions(
                    onOpen = onOpen,
                    onPlayPause = onTogglePlay,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onSeekBack = {},
                    onSeekForward = {},
                ),
            )
        }
        if (!narrow) {
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BentoPlayerIconButton(
                    icon = when (mode) {
                        PlayerMode.REPEAT_ONE -> Icons.Rounded.RepeatOne
                        PlayerMode.SHUFFLE -> Icons.Rounded.Shuffle
                        else -> Icons.Rounded.Repeat
                    },
                    label = playerTransportPlayModeLabel(strings, mode),
                    size = BentoSizes.ICON_BUTTON.dp,
                    iconSize = BentoSizes.ICON.dp,
                    tint = if (mode == PlayerMode.REPEAT_OFF) {
                        LocalBentoColors.current.sub
                    } else {
                        LocalBentoColors.current.accent
                    },
                    onClick = onCycleMode,
                )
                VolumeControl(strings, volume, onVolume, Modifier.width(154.dp))
            }
        }
    }
}

/** 窄窗使用底部面板，宽窗使用浮动播放器。 */
@Composable
internal fun DesktopPlayerHost(
    strings: Strings,
    song: UiSong,
    source: String,
    favorite: Boolean,
    loadLyrics: suspend (UiSong) -> UiLyrics?,
    onToggleFavorite: () -> Unit,
    isPlaying: Boolean,
    mode: PlayerMode,
    positionMs: Long,
    durationMs: Long,
    volume: Int,
    level: BentoPlayerLevel,
    stage: BentoPlayerStage,
    queueEntries: List<QueueEntry>,
    onLevelChange: (BentoPlayerLevel) -> Unit,
    onStageChange: (BentoPlayerStage) -> Unit,
    onClose: () -> Unit,
    onCycleMode: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolume: (Int) -> Unit,
    onQueueEntryClick: (QueueEntry) -> Unit,
    onQueueEntryRemove: (QueueEntry) -> Unit,
    onClearUpNext: () -> Unit,
    onSaveQueue: () -> Unit,
    timer: DesktopSleepTimer,
) {
    val running by timer.running.collectAsState()
    var showTimer by remember { mutableStateOf(false) }
    val timerMinutes by produceState<Int?>(null, running) {
        val current = running
        value = null
        if (current != null) {
            while (true) {
                val left = timer.remaining(current)
                value = bentoSleepTimerMinutesLeft(left, 0L)
                delay(bentoSleepTimerNextMinuteDelayMs(left, 0L) ?: break)
            }
        }
    }
    if (showTimer) {
        DesktopTimerDialog(strings, timer, running) { showTimer = false }
    }
    val colors = LocalBentoColors.current
    val windowClass = rememberBentoWindowClass()
    val compact = windowClass == BentoWindowClass.COMPACT
    val position = UiPlaybackPosition(positionMs, durationMs)

    Box(modifier = Modifier.fillMaxSize()) {
        if (compact) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrim)
                    .clickable(onClick = onClose),
            )
        }
        PlayerPanelLayout(
            strings = strings,
            song = song,
            source = source,
            level = level,
            compact = compact,
            short = windowClass == BentoWindowClass.SHORT_HEIGHT,
            canResize = true,
            seekControls = false,
            navigationBottomInset = 0.dp,
            shortWindowSideInset = 0.dp,
            onLevelChange = onLevelChange,
            onClose = onClose,
            onScrimAlphaChange = {},
            artwork = { modifier -> DesktopArtwork(Path.of(song.path), modifier) },
            stage = { stageModifier ->
                PlayerStage(
                    stage = stage,
                    onStageChange = onStageChange,
                    modifier = stageModifier,
                    cover = { modifier -> DesktopArtwork(Path.of(song.path), modifier) },
                    lyrics = { modifier ->
                        PlayerLyrics(song.id, positionMs, strings, modifier) { loadLyrics(song) }
                    },
                    queue = { modifier ->
                        BentoPlayerQueue(
                            entries = queueEntries,
                            upNextLabel = strings.UpNext,
                            countLabel = when {
                                queueEntries.isEmpty() -> strings.EndOfQueue
                                else -> strings.XSongs(queueEntries.size.toString())
                            },
                            endOfQueueLabel = strings.EndOfQueue,
                            saveQueueLabel = strings.SaveQueue,
                            clearUpNextLabel = strings.ClearUpNext,
                            durationText = { DurationUtils.formatMs(it.durationMillis) },
                            removeContentDescription = { strings.RemoveX(it.title) },
                            artwork = { entrySong, artworkModifier ->
                                DesktopArtwork(Path.of(entrySong.path), artworkModifier)
                            },
                            onEntryClick = onQueueEntryClick,
                            onEntryRemove = onQueueEntryRemove,
                            onClearUpNext = onClearUpNext,
                            onSaveQueue = onSaveQueue,
                            modifier = modifier,
                        )
                    },
                )
            },
            title = {
                BentoPlayerTitle(
                    song = song,
                    isFavorite = favorite,
                    favoriteLabel = strings.Favorite,
                    unfavoriteLabel = strings.Unfavorite,
                    formatLine = null,
                    onToggleFavorite = onToggleFavorite,
                )
            },
            seek = {
                BentoSeekRow(
                    position = position,
                    playing = isPlaying,
                    seekable = durationMs > 0,
                    timeText = { DurationUtils.formatMs(it) },
                    onSeek = onSeek,
                )
            },
            transport = { short ->
                BentoPlayerTransport(
                    mode = mode,
                    isPlaying = isPlaying,
                    short = short,
                    labels = playerTransportLabels(strings, mode, 0, 0, timerMinutes),
                    seekControls = false,
                    seekBackSeconds = 0,
                    seekForwardSeconds = 0,
                    sleepTimerBadge = timerMinutes?.let { strings.XMinutesShort(it.toString()) },
                    sleepTimerActive = running != null,
                    onCycleMode = onCycleMode,
                    onPrevious = onPrevious,
                    onSeekBack = {},
                    onPlayPause = onTogglePlay,
                    onSeekForward = {},
                    onNext = onNext,
                    onSleepTimerClick = {
                        val next = nextBentoSleepTimerMinutes(running?.duration)
                        if (next == null) timer.clear() else timer.start(next, running?.quit ?: false)
                    },
                    onSleepTimerLongClick = { showTimer = true },
                )
            },
            extras = {
                DesktopPlayerExtras(strings, stage, onStageChange, volume, onVolume)
            },
        )
    }
}

@Composable
private fun VolumeControl(
    strings: Strings,
    volume: Int,
    onVolume: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.AutoMirrored.Rounded.VolumeUp,
            null,
            tint = LocalBentoColors.current.sub,
            modifier = Modifier.size(20.dp),
        )
        BentoSlider(
            title = strings.Volume,
            value = volume.toFloat(),
            range = 0f..100f,
            step = 1f,
            label = { "${it.toInt()}%" },
            onChange = { onVolume(it.toInt()) },
            modifier = Modifier.weight(1f).padding(start = 8.dp),
        )
    }
}

@Composable
private fun DesktopPlayerExtras(
    strings: Strings,
    stage: BentoPlayerStage,
    onStageChange: (BentoPlayerStage) -> Unit,
    volume: Int,
    onVolume: (Int) -> Unit,
) {
    fun toggle(target: BentoPlayerStage) {
        onStageChange(if (stage == target) BentoPlayerStage.COVER else target)
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val textWidth = listOf(strings.Lyrics, strings.Queue).sumOf {
            measurer.measure(it, BentoTypography.secondary.copy(fontWeight = FontWeight.SemiBold)).size.width
        }
        val showLabels = with(density) { textWidth.toDp() } + 248.dp <= maxWidth
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BentoPlayerExtraButton(
                icon = { Icon(Icons.AutoMirrored.Outlined.Article, null) },
                label = strings.Lyrics,
                selected = stage == BentoPlayerStage.LYRICS,
                showLabel = showLabels,
                onClick = { toggle(BentoPlayerStage.LYRICS) },
            )
            BentoPlayerExtraButton(
                icon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                label = strings.Queue,
                selected = stage == BentoPlayerStage.QUEUE,
                showLabel = showLabels,
                onClick = { toggle(BentoPlayerStage.QUEUE) },
            )
            Spacer(Modifier.weight(1f))
            VolumeControl(strings, volume, onVolume, Modifier.widthIn(max = 154.dp))
        }
    }
}

@Composable
private fun DesktopTimerDialog(
    strings: Strings,
    timer: DesktopSleepTimer,
    running: DesktopSleepTimer.Running?,
    onDismiss: () -> Unit,
) {
    val formatMinutes: (Int) -> String = { formatBentoDurationMinutes(it * 60_000L, strings) }
    if (running == null) {
        val pauseAtEnd by timer.pauseAtEnd.collectAsState()
        BentoSetTimerDialog(
            strings = strings,
            pauseOnCurrentSongEnd = pauseAtEnd,
            formatMinutes = formatMinutes,
            formatReadout = {
                if (it < 60) it.toString() else "%d:%02d".format(Locale.getDefault(), it / 60, it % 60)
            },
            onPauseAtEndChange = timer::setPauseAtEnd,
            onStart = timer::start,
            onDismissRequest = onDismiss,
        )
    } else {
        val remaining by produceState(timer.remaining(running), running) {
            while (true) {
                value = timer.remaining(running)
                delay(500)
            }
        }
        BentoRunningTimerDialog(
            strings = strings,
            remaining = DurationUtils.formatMs(remaining),
            quitOnEnd = running.quit,
            formatMinutes = formatMinutes,
            onExtend = timer::extend,
            onQuitChange = timer::setQuit,
            onStop = timer::clear,
            onDismissRequest = onDismiss,
        )
    }
}
