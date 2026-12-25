package io.github.zyrouge.symphony.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.i18n.rememberStrings
import io.github.zyrouge.symphony.ui.components.SearchPage
import io.github.zyrouge.symphony.ui.model.UiSong
import io.github.zyrouge.symphony.ui.model.UiSongSort
import io.github.zyrouge.symphony.ui.theme.bento.BentoColorScheme
import io.github.zyrouge.symphony.ui.theme.bento.BentoPrimaryHue
import io.github.zyrouge.symphony.ui.theme.bento.BentoTheme
import io.github.zyrouge.symphony.ui.theme.bento.BentoThemeMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

@OptIn(ExperimentalComposeUiApi::class)
class SearchPageLayoutTest {
    @ParameterizedTest
    @CsvSource("1024,700,0,2", "768,600,96,2", "767,600,96,1", "390,844,96,1", "844,390,96,1")
    fun `wrapped genres stay apart and the last rows clear the player`(
        width: Int, height: Int, bottomInset: Int, columns: Int,
    ) {
        val genres = (1..60).map { "Genre $it" }
        val songs = (1..30).map {
            UiSong(
                "id-$it", "Song $it", null, setOf("Studio"), emptySet(), emptySet(),
                120_000L, 0L, null, null, "", null,
            )
        }
        val requester = FocusRequester()
        val scene = ImageComposeScene(width, height, density = Density(1f)) {
            MaterialTheme {
                BentoTheme(BentoThemeMode.LIGHT, BentoColorScheme.VIVID, BentoPrimaryHue.GREEN) {
                    SearchPage(
                        strings = rememberStrings("en"),
                        terms = "", onTermsChange = {}, focusRequester = requester, autoFocus = false,
                        sortBy = UiSongSort.TITLE, sortReverse = false,
                        onSortByChange = {}, onSortReverseChange = {},
                        filterCounts = emptyMap(), selectedFilter = null, onFilterChange = {},
                        genreNames = genres, selectedGenre = null, onGenreChange = {},
                        songs = songs, hits = emptyList(), ready = true, narrowed = false,
                        playingSongId = null, isPlaying = false, nowMs = 0L,
                        durationText = { "2:00" }, artwork = { _, modifier -> Box(modifier) },
                        hitArtwork = { _, _ -> },
                        onPlayAll = {}, onShuffleAll = {}, onSongClick = {}, onHitClick = {},
                        bottomInset = bottomInset.dp,
                    )
                }
            }
        }
        try {
            fun nodes() = scene.semanticsOwners.single().rootSemanticsNode.descendants()
            scene.render(0L).close()
            val lists = nodes().filter {
                it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null
            }
            assertEquals(columns, lists.size)
            // 两栏独立滚动。推进离屏时钟，等待滚动动画结束。
            lists.forEach { list ->
                assertTrue(list.config[SemanticsActions.ScrollBy].action!!(0f, 10_000f))
            }
            for (frame in 1..20) scene.render(frame * 50_000_000L).close()

            val rows = nodes()
            val last = rows.single { it.label == songs.last().title }.boundsInRoot
            // 单栏的结果卡片末尾另有 8 dp 的圆角收边。
            assertEquals(bottomInset + if (columns == 2) 0f else 8f, height - last.bottom)
            if (columns == 2) {
                val chips = rows.filter { it.label in genres }.map { it.boundsInRoot }
                assertEquals(bottomInset.toFloat(), height - chips.last().bottom)
                // 根据实际换行位置取相邻两行，不假设每行有几个标签。
                val visible = chips.filter { it.height > 0f }.distinctBy { it.top }
                assertTrue(visible.size >= 2)
                assertEquals(8f, visible.last().top - visible[visible.lastIndex - 1].bottom)
            }
        } finally {
            scene.close()
        }
    }

    private val SemanticsNode.label
        get() = config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    private fun SemanticsNode.descendants(): List<SemanticsNode> =
        children + children.flatMap { it.descendants() }
}
