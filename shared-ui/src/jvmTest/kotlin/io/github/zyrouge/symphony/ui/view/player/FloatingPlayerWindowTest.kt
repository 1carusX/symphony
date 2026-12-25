package io.github.zyrouge.symphony.ui.view.player

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.ui.theme.bento.BentoSizes
import io.github.zyrouge.symphony.ui.theme.bento.BentoWindowClass
import io.github.zyrouge.symphony.ui.theme.bento.resolveBentoWindowClass
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FloatingPlayerWindowTest {
    private fun bounds(
        widthPx: Int,
        heightPx: Int,
        sideInset: Dp = 0.dp,
        density: Float = 1f,
    ) = Density(density).floatingPlayerBounds(
        container = Constraints(maxWidth = widthPx, maxHeight = heightPx),
        sideInset = sideInset,
    )

    @Test
    fun `short landscape takes precedence over the compact width breakpoint`() {
        assertEquals(BentoWindowClass.SHORT_HEIGHT, resolveBentoWindowClass(480, 360))
        assertEquals(BentoWindowClass.SHORT_HEIGHT, resolveBentoWindowClass(480, 479))
        assertEquals(BentoWindowClass.COMPACT, resolveBentoWindowClass(480, 480))
        assertEquals(BentoWindowClass.COMPACT, resolveBentoWindowClass(480, 640))
        assertEquals(BentoWindowClass.MEDIUM, resolveBentoWindowClass(600, 480))
    }

    @Test
    fun `without a rail both levels use the available width up to their own caps`() {
        assertEquals(FloatingPlayerBounds(400, 464, 344), bounds(480, 360))
        assertEquals(FloatingPlayerBounds(400, 680, 344), bounds(696, 360))
        assertEquals(FloatingPlayerBounds(400, 680, 344), bounds(1200, 360))
        assertEquals(FloatingPlayerBounds(344, 344, 224), bounds(360, 240))
    }

    @Test
    fun `the rail is reserved at both levels and expansion cannot narrow the window`() {
        val rail = BentoSizes.RAIL_SHORT.dp
        assertEquals(FloatingPlayerBounds(384, 384, 344), bounds(480, 360, rail))
        assertEquals(FloatingPlayerBounds(400, 504, 344), bounds(600, 360, rail))
        assertEquals(FloatingPlayerBounds(400, 536, 344), bounds(600, 360, 48.dp))
        assertEquals(bounds(600, 360), bounds(600, 360, (-48).dp))
    }

    @Test
    fun `fractional density rounds the two margins like Compose padding`() {
        // 8 dp 在 1.2 倍密度下每边取整到 10 px，不能将 16 dp 合并取整成 19 px。
        assertEquals(FloatingPlayerBounds(480, 580, 412), bounds(600, 432, density = 1.2f))
        assertEquals(FloatingPlayerBounds(480, 484, 412), bounds(600, 432, 80.dp, 1.2f))
    }

    @Test
    fun `spring overshoot and stale measured height stay inside the current bounds`() {
        val window = bounds(1024, 420)
        assertEquals(IntSize(400, 202), window.sizeAt(0f, 0))
        assertEquals(IntSize(400, 300), window.sizeAt(-0.4f, 300))
        assertEquals(IntSize(540, 352), window.sizeAt(0.5f, 300))
        assertEquals(IntSize(680, 404), window.sizeAt(1.4f, 300))
        val resized = bounds(480, 180)
        assertEquals(IntSize(400, 164), resized.sizeAt(0f, 300))
        assertEquals(IntSize(432, 164), resized.sizeAt(0.5f, 300))
        assertEquals(IntSize(464, 164), resized.sizeAt(1f, 300))
    }

    @Test
    fun `tiny windows never generate negative or oversized measurements`() {
        for (progress in listOf(-1f, 0f, 0.5f, 1f, 2f)) {
            assertEquals(IntSize.Zero, bounds(0, 0).sizeAt(progress, 180))
            assertEquals(IntSize.Zero, bounds(15, 8).sizeAt(progress, 0))
            assertEquals(IntSize(1, 1), bounds(17, 17).sizeAt(progress, 0))
            assertEquals(IntSize(0, 44), bounds(90, 60, 80.dp).sizeAt(progress, 160))
        }
    }
}
