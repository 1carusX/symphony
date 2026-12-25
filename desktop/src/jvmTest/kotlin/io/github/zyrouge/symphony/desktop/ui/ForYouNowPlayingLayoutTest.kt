package io.github.zyrouge.symphony.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import io.github.zyrouge.symphony.ui.components.BentoTilePlacement
import io.github.zyrouge.symphony.ui.components.ForYouNowPlayingLabels
import io.github.zyrouge.symphony.ui.components.ForYouNowPlayingTile
import io.github.zyrouge.symphony.ui.components.measureBentoGrid
import io.github.zyrouge.symphony.ui.model.UiPlaybackPosition
import io.github.zyrouge.symphony.ui.model.UiSong
import io.github.zyrouge.symphony.ui.theme.bento.BentoColorScheme
import io.github.zyrouge.symphony.ui.theme.bento.BentoGridClass
import io.github.zyrouge.symphony.ui.theme.bento.BentoPrimaryHue
import io.github.zyrouge.symphony.ui.theme.bento.BentoTheme
import io.github.zyrouge.symphony.ui.theme.bento.BentoThemeMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.math.roundToInt

@OptIn(ExperimentalComposeUiApi::class)
class ForYouNowPlayingLayoutTest {
    @ParameterizedTest
    @CsvSource("0.85,44", "1,44", "1.15,44", "1.3,44", "1.5,56")
    fun `long titles leave room for the badge and transport controls`(fontScale: Float, playSize: Int) {
        // 用桌面端已有的 Skia 运行库离屏绘制两端共用的 360dp 窄屏卡片。
        val geometry = measureBentoGrid(
            placements = listOf(BentoTilePlacement("np", 1, 1, 4, 2)),
            gridClass = BentoGridClass.C4,
            innerWidthDp = 328f,
            rowScale = fontScale.coerceAtLeast(1f),
        ).tiles.getValue("np").second
        val title = "Long title across two lines"
        val labels = ForYouNowPlayingLabels("Now playing", "Empty", "Previous", "Play", "Pause", "Next")
        val scene = ImageComposeScene(
            geometry.width.roundToInt(),
            geometry.height.roundToInt(),
            density = Density(1f, fontScale),
        ) {
            MaterialTheme {
                BentoTheme(BentoThemeMode.LIGHT, BentoColorScheme.VIVID, BentoPrimaryHue.GREEN) {
                    ForYouNowPlayingTile(
                        geometry = geometry,
                        song = UiSong(
                            "id", title, null, setOf("Studio"), emptySet(), emptySet(),
                            120_000L, 0L, null, null, "", null,
                        ),
                        isPlaying = false,
                        position = UiPlaybackPosition(30_000L, 120_000L),
                        seekable = true,
                        labels = labels,
                        artwork = { Box(it.background(Color.White)) },
                        timeText = { "" },
                        onOpenPlayer = {},
                        onSeek = {},
                        onPrevious = {},
                        onPlayPause = {},
                        onNext = {},
                        onVisibilityChanged = {},
                    )
                }
            }
        }
        try {
            scene.render(0L).close()
            val nodes = scene.semanticsOwners.single().unmergedRootSemanticsNode.descendants()
            fun text(label: String) = nodes.single {
                it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == label
            }.boundsInRoot
            val badge = text(labels.nowPlaying)
            val song = text(title)
            assertTrue(song.top >= badge.bottom, "badge = $badge, title = $song")
            assertTrue(song.height > 0f && song.bottom <= text("Studio").top)
            val button = nodes.single {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.singleOrNull() == labels.play
            }.parent!!.boundsInRoot
            assertEquals(playSize.toFloat(), button.width)
            assertEquals(playSize.toFloat(), button.height)
        } finally {
            scene.close()
        }
    }

    private fun SemanticsNode.descendants(): List<SemanticsNode> =
        children + children.flatMap { it.descendants() }
}
