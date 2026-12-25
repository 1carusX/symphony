package io.github.zyrouge.symphony.ui.view.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import io.github.zyrouge.symphony.ui.components.KeepScreenAwake
import io.github.zyrouge.symphony.ui.helpers.ViewContext
import io.github.zyrouge.symphony.ui.model.UiLyrics
import io.github.zyrouge.symphony.utils.TimedContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 保留系统常亮与曲库读取，歌词舞台交给共享组件。 */
@Composable
internal fun BentoPlayerStageView(
    context: ViewContext,
    data: BentoPlayerData,
    stage: BentoPlayerStage,
    onStageChange: (BentoPlayerStage) -> Unit,
    modifier: Modifier = Modifier,
) {
    PlayerStage(
        stage = stage,
        onStageChange = onStageChange,
        modifier = modifier,
        cover = { coverModifier ->
            AsyncImage(
                data.song.createArtworkImageRequest(context.symphony).build(),
                data.song.title,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = coverModifier,
            )
        },
        lyrics = { lyricsModifier ->
            val keepScreenAwake by context.symphony.settings.lyricsKeepScreenAwake.flow
                .collectAsState()
            if (keepScreenAwake) {
                KeepScreenAwake()
            }
            PlayerLyrics(
                songId = data.song.id,
                positionMs = data.playbackPosition.played,
                strings = context.symphony.t,
                modifier = lyricsModifier,
            ) {
                withContext(Dispatchers.IO) {
                    context.symphony.groove.song.getLyrics(data.song)?.let {
                        val parsed = TimedContent.fromLyrics(it)
                        UiLyrics(parsed.pairs, parsed.isSynced)
                    }
                }
            }
        },
        queue = { queueModifier ->
            BentoPlayerQueue(
                context = context,
                modifier = queueModifier,
            )
        },
    )
}
