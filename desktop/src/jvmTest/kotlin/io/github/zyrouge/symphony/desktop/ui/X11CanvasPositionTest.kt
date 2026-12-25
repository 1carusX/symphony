package io.github.zyrouge.symphony.desktop.ui

import java.awt.Canvas
import java.awt.Container
import java.awt.Point
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class X11CanvasPositionTest {
    private class Panel : Container() {
        override fun getLocationOnScreen() = Point(4520, 310)
        override fun isShowing() = true
    }

    private class Surface(private val screen: Point?) : Canvas() {
        val moves = mutableListOf<Point>()

        override fun isShowing() = screen != null
        override fun getLocationOnScreen() = Point(checkNotNull(screen))

        override fun setLocation(point: Point) {
            moves.add(point)
            super.setLocation(point)
        }
    }

    @Test
    fun `restore the canvas relative to its immediate parent after crossing screens`() {
        val frame = Container()
        val panel = Panel()
        val surface = Surface(Point(4520, 256))
        frame.add(panel)
        panel.add(surface)
        surface.setBounds(4, 9, 1460, 960)
        frame.alignX11Canvases()
        assertEquals(listOf(Point(0, -54), Point(4, 9)), surface.moves)
        assertEquals(Point(4, 9), surface.location)
        assertEquals(1460, surface.width)
        assertEquals(960, surface.height)
    }

    @Test
    fun `leave aligned and hidden canvases untouched`() {
        val panel = Panel()
        val aligned = Surface(Point(4524, 319))
        val hidden = Surface(null)
        panel.add(aligned)
        panel.add(hidden)
        aligned.setBounds(4, 9, 1460, 960)
        panel.alignX11Canvases()
        assertTrue(aligned.moves.isEmpty())
        assertTrue(hidden.moves.isEmpty())
    }
}
