package io.github.zyrouge.symphony.ui.view.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.i18n.Strings
import io.github.zyrouge.symphony.ui.model.UiLyrics
import io.github.zyrouge.symphony.ui.theme.bento.BentoMotion
import io.github.zyrouge.symphony.ui.theme.bento.BentoTypography
import io.github.zyrouge.symphony.ui.theme.bento.LocalBentoColors

/** 每次换歌都丢弃前一首的异步结果和滚动位置。点击手势由外层舞台处理。 */
@Composable
fun PlayerLyrics(
    songId: String,
    positionMs: Long,
    strings: Strings,
    modifier: Modifier = Modifier,
    load: suspend () -> UiLyrics?,
) = key(songId) {
    val colors = LocalBentoColors.current
    val lyrics by produceState<UiLyrics?>(null) {
        value = load() ?: UiLyrics(emptyList(), false)
    }
    val content = lyrics
    Box(
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.08f to Color.Black,
                        0.92f to Color.Black,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (content == null || content.lines.isEmpty()) {
            Text(
                if (content == null) strings.Loading else strings.NoLyrics,
                style = BentoTypography.body,
                color = colors.mutedText,
            )
        } else {
            val state = rememberLazyListState()
            val active = content.activeIndex(positionMs)
            LaunchedEffect(active) {
                if (!content.synced || state.isScrollInProgress) return@LaunchedEffect
                val before = state.layoutInfo.visibleItemsInfo.size / 3
                state.animateScrollToItem((active - before).coerceAtLeast(0))
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = state,
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 42.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(content.lines) { index, line ->
                    val tint by animateColorAsState(
                        if (index == active || !content.synced) colors.fg else colors.mutedText,
                        tween(BentoMotion.LEVEL_CONTENT_FADE.durationMs),
                    )
                    Text(
                        line.second,
                        style = BentoTypography.title,
                        color = tint,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
