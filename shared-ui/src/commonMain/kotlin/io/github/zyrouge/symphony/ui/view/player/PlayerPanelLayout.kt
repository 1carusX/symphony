package io.github.zyrouge.symphony.ui.view.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.i18n.Strings
import io.github.zyrouge.symphony.ui.components.bentoTransportScale
import io.github.zyrouge.symphony.ui.model.UiSong
import io.github.zyrouge.symphony.ui.theme.bento.BentoSizes
import io.github.zyrouge.symphony.ui.theme.bento.BentoSpacing
import io.github.zyrouge.symphony.ui.theme.bento.BentoTypography
import io.github.zyrouge.symphony.ui.theme.bento.LocalBentoColors

private const val MEDIUM_FIXED_CONTENT_DP = 349f

/** 窄屏底部面板、宽屏浮窗和低高度双栏共用同一组内容。平台只提供状态和操作。 */
@Composable
fun PlayerPanelLayout(
    strings: Strings,
    song: UiSong,
    source: String?,
    level: BentoPlayerLevel,
    compact: Boolean,
    short: Boolean,
    canResize: Boolean,
    seekControls: Boolean,
    navigationBottomInset: Dp,
    onLevelChange: (BentoPlayerLevel) -> Unit,
    onClose: () -> Unit,
    onScrimAlphaChange: (Float) -> Unit,
    artwork: @Composable (Modifier) -> Unit,
    stage: @Composable (Modifier) -> Unit,
    title: @Composable () -> Unit,
    seek: @Composable () -> Unit,
    transport: @Composable (short: Boolean) -> Unit,
    extras: @Composable (compact: Boolean) -> Unit,
    extraTitleHeight: Dp = 0.dp,
    shortWindowSideInset: Dp = BentoSizes.RAIL_SHORT.dp,
) {
    val inset = BentoSpacing.PLAYER_CONTENT_INSET.dp
    val smallHeader: @Composable (Modifier) -> Unit = { modifier ->
        PlayerHeaderInfo(song, artwork, modifier.padding(top = 12.dp, bottom = 4.dp))
    }
    val mediumHeader: @Composable (Modifier) -> Unit = { modifier ->
        PlayerSourceHeader(strings.PlayingFrom, source ?: strings.Queue, modifier)
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (short && !compact) {
            FloatingPlayerWindow(
                level = level,
                canResize = canResize,
                sideInset = shortWindowSideInset,
                onLevelChange = onLevelChange,
                onClose = onClose,
                header = { shownLevel, drag, onToggle ->
                    LandscapeHeader(
                        level = shownLevel,
                        drag = drag,
                        canResize = canResize,
                        onToggle = onToggle,
                        onClose = onClose,
                        closeLabel = strings.ClosePlayer,
                        content = if (shownLevel == BentoPlayerLevel.SMALL) smallHeader else mediumHeader,
                    )
                },
                small = {
                    PlayerControlsContent(seek = seek, transport = { transport(true) }, extras = { extras(false) })
                },
                medium = {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth()
                            .padding(start = inset, end = inset, top = 8.dp, bottom = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        stage(Modifier.weight(0.9f).fillMaxHeight())
                        Column(
                            modifier = Modifier.weight(1.1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                        ) {
                            title()
                            seek()
                            transport(true)
                            extras(false)
                        }
                    }
                },
            )
        } else {
            val floatingInset = if (compact) 0.dp else BentoSizes.FLOATING_PLAYER_INSET.dp
            val contentWidth = (if (compact) maxWidth else BentoSizes.FLOATING_PLAYER_WIDTH.dp) - inset * 2
            val containerHeight = (maxHeight - floatingInset * 2).coerceAtLeast(0.dp)
            val availableHeight = if (compact) {
                val topInset = maxOf(
                    BentoSizes.PHONE_SHEET_TOP_INSET_MIN.dp,
                    maxHeight * BentoSizes.PHONE_SHEET_TOP_INSET_HEIGHT_RATIO,
                )
                (maxHeight - topInset).coerceAtLeast(0.dp)
            } else {
                minOf(containerHeight, BentoSizes.FLOATING_PLAYER_MEDIUM_MAX_HEIGHT.dp)
            }
            val transportScale = bentoTransportScale(contentWidth.value, BentoSizes.PLAY_BUTTON_LG, seekControls)
            val fixedContent = MEDIUM_FIXED_CONTENT_DP.dp + extraTitleHeight -
                BentoSizes.PLAY_BUTTON_LG.dp * (1f - transportScale)
            val coverSize = minOf(contentWidth, (availableHeight - fixedContent).coerceAtLeast(160.dp))
                .coerceAtLeast(0.dp)
            PhonePlayerSheet(
                level = level,
                containerHeight = containerHeight,
                smallHeight = minOf(BentoSizes.PHONE_SHEET_SMALL_HEIGHT_MAX.dp, availableHeight),
                mediumHeight = minOf(availableHeight, coverSize + fixedContent),
                coverSize = coverSize,
                canResize = canResize,
                navigationBottomInset = navigationBottomInset,
                onLevelChange = onLevelChange,
                onClose = onClose,
                onScrimAlphaChange = onScrimAlphaChange,
                floating = !compact,
                modifier = if (compact) {
                    Modifier.align(Alignment.BottomCenter)
                } else {
                    Modifier.align(Alignment.BottomEnd).padding(floatingInset)
                        .width(BentoSizes.FLOATING_PLAYER_WIDTH.dp)
                },
                header = { progress, modifier ->
                    Row(
                        modifier = modifier.padding(start = inset, end = 8.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CrossFadeHeader(
                            progress = progress,
                            modifier = Modifier.weight(1f),
                            small = { smallHeader(Modifier) },
                            medium = { mediumHeader(Modifier) },
                        )
                        PlayerCloseButton(strings.ClosePlayer, onClose)
                    }
                },
                stage = { progress, modifier -> stage(modifier.growingSquare(coverSize, progress)) },
                title = { progress ->
                    Box(Modifier.collapseVertically(progress).padding(horizontal = inset)) {
                        Box(Modifier.padding(top = 14.dp)) { title() }
                    }
                },
                controls = {
                    PlayerControlsContent(
                        contentPadding = PaddingValues(start = inset, end = inset, top = 12.dp, bottom = 16.dp),
                        seek = seek,
                        transport = { transport(false) },
                        extras = { extras(compact) },
                    )
                },
            )
        }
    }
}

@Composable
private fun PlayerSourceHeader(label: String, source: String, modifier: Modifier) {
    val colors = LocalBentoColors.current
    Column(modifier.height(48.dp), verticalArrangement = Arrangement.Center) {
        Text(label, style = BentoTypography.label, color = colors.sub, maxLines = 1)
        Text(
            source,
            style = BentoTypography.body.copy(fontWeight = FontWeight.SemiBold),
            color = colors.fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LandscapeHeader(
    level: BentoPlayerLevel,
    drag: FloatingPlayerDrag,
    canResize: Boolean,
    onToggle: () -> Unit,
    onClose: () -> Unit,
    closeLabel: String,
    content: @Composable (Modifier) -> Unit,
) {
    val dragModifier = if (canResize) {
        Modifier
            .pointerInput(level) { detectTapGestures { onToggle() } }
            .pointerInput(level) {
                detectVerticalDragGestures(
                    onDragStart = { drag.onDragStart() },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        drag.onDrag(change.uptimeMillis, amount)
                    },
                    onDragEnd = drag.onDragEnd,
                    onDragCancel = drag.onDragEnd,
                )
            }
    } else {
        Modifier
    }
    Box(Modifier.fillMaxWidth()) {
        if (canResize) {
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 6.dp).size(36.dp, 4.dp)
                    .clip(CircleShape).background(LocalBentoColors.current.muted.copy(alpha = 0.7f)),
            )
        }
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content(Modifier.weight(1f).then(dragModifier))
            PlayerCloseButton(closeLabel, onClose)
        }
    }
}
