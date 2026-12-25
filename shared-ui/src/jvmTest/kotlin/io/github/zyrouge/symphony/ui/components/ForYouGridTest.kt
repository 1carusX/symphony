package io.github.zyrouge.symphony.ui.components

import androidx.compose.ui.unit.Density
import io.github.zyrouge.symphony.ui.theme.bento.BentoGridClass
import io.github.zyrouge.symphony.ui.theme.bento.BentoSpacing
import io.github.zyrouge.symphony.ui.theme.bento.BentoTypography
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ForYouGridTest {
    @Test
    fun `statistics use available height instead of forcing a second line on tablet`() {
        fun lines(width: Float, height: Float, textScale: Float = 1f): Int {
            val size = resolveBentoTileSizeClass(width, height)
            val geometry = BentoTileGeometry(0f, 0f, width, height, size)
            return with(Density(2.75f, textScale)) {
                bentoStatSubLines(
                    geometry,
                    BentoTypography.secondary.lineHeight.toDp(),
                    bentoStatValueStyle(size, null).lineHeight.toDp(),
                )
            }
        }

        assertEquals(2, lines(168f, 110f))
        assertEquals(2, lines(197f, 112f))
        assertEquals(1, lines(244f, 112f))
        assertEquals(0, lines(176f, 84f))
        assertEquals(0, lines(244f, 112f, textScale = 1.5f))
    }

    @Test
    fun `every library statistic has at least two columns and no tiles overlap`() {
        for (grid in BentoGridClass.entries) {
            val tiles = forYouPlacements(grid)
            assertTrue(tiles.single { it.tileId == "stat" }.columnSpan >= 2)
            val occupied = mutableSetOf<Pair<Int, Int>>()
            for (tile in tiles) {
                for (col in tile.column until tile.column + tile.columnSpan) {
                    assertTrue(col in 1..grid.columns)
                    for (row in tile.row until tile.row + tile.rowSpan) {
                        assertTrue(occupied.add(col to row), "$grid ${tile.tileId} ($col, $row)")
                    }
                }
            }
        }
    }

    @Test
    fun `eight column breakpoint leaves room for duration and refresh even with larger text`() {
        val grid = BentoGridClass.C8
        val innerWidth = 880f - 2 * BentoSpacing.GUTTER_OTHER
        for (textScale in listOf(1f, 1.25f, 1.5f)) {
            val layout = measureBentoGrid(forYouPlacements(grid), grid, innerWidth, rowScale = textScale)
            val tile = layout.tiles.getValue("stat").second
            assertEquals(196f, tile.width, 0.01f)
            assertEquals(112f * textScale, tile.height, 0.01f)
        }
    }
}
