package io.github.zyrouge.symphony.desktop.ui

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DesktopDisplayScaleTest {
    @Test
    fun `plasma x11 fractional scale applies once to text icons and the initial window`() {
        val scale = resolveDesktopScale("KDE", false, 1, 144 * 1024, null, 1.5f)
        assertEquals(DesktopDisplayScale(1.5f), scale)
        assertEquals(Density(1.5f, 1f), scale.density(Density(1f), 1f, 1f))
        assertEquals(DpSize(1470.dp, 990.dp), scale.initialSize(1f, 3840, 2160))
        assertEquals(DpSize(980.dp, 660.dp), scale.initialSize(1.5f, 2560, 1440))
        assertEquals(1.5f, scale.density(Density(1.5f), 1f, 1f).density)
    }

    @Test
    fun `gnome accessibility text is independent from window and application scale`() {
        val scale = resolveDesktopScale("ubuntu:GNOME", false, 2, 120 * 1024, 240 * 1024, null)
        assertEquals(DesktopDisplayScale(2f, 1.25f), scale)
        assertEquals(Density(2f, 1.25f), scale.density(Density(2f, 1.25f), 1f, 1f))
        assertEquals(Density(3f, 1.875f), scale.density(Density(2f), 1.5f, 1.5f))
        assertEquals(scale, resolveDesktopScale("GNOME", true, 2, null, 240 * 1024, null))
    }

    @Test
    fun `gnome checks independent dpi before falling back to known window scale`() {
        val expected = DesktopDisplayScale(2f, 1.25f)
        assertEquals(expected, resolveDesktopScale("GNOME", false, 2, -1, 240 * 1024, null))
        assertEquals(expected, resolveDesktopScale("GNOME", false, 2, 120 * 1024, 192 * 1024, null))
        val partial = resolveDesktopScale("GNOME", false, null, null, 240 * 1024, null)
        assertEquals(Density(2f, 1.1f), partial.density(Density(2f, 1.1f), 1f, 1f))
        assertEquals(DesktopDisplayScale(1f, 1.25f), resolveDesktopScale("GNOME", false, 0, 120 * 1024, null, null))
    }

    @Test
    fun `KDE scale wins even if GTK only reports default dpi`() {
        assertEquals(
            DesktopDisplayScale(1.5f),
            resolveDesktopScale("KDE", false, 1, 96 * 1024, 96 * 1024, 1.5f),
        )
    }

    @Test
    fun `java2d overrides require a usable value or explicit opt out`() {
        for (property in listOf("1", "2.0", "1.25x", "144dpi", "125%")) {
            assertTrue(hasExplicitDesktopScale(property, null, null))
        }
        for (property in listOf(null, "", "-1", "0", "NaN", "Infinity", "bad")) {
            assertFalse(hasExplicitDesktopScale(property, "true", null))
        }
        assertTrue(hasExplicitDesktopScale(null, "false", null))
        assertTrue(hasExplicitDesktopScale(null, null, "2"))
    }

    @Test
    fun `wayland and unknown desktops do not inherit plasma x11 values`() {
        assertEquals(DesktopDisplayScale(), resolveDesktopScale("KDE", true, 1, 144 * 1024, null, 1.5f))
        val native = resolveDesktopScale("other", false, 2, 240 * 1024, null, 1.25f)
        assertEquals(Density(2f, 1.2f), native.density(Density(2f, 1.2f), 1f, 1f))
    }

    @Test
    fun `invalid inputs fall back to native density and oversize windows fit the work area`() {
        val scale = resolveDesktopScale("KDE", false, 1, 144 * 1024, null, Float.NaN)
        assertEquals(1.5f, scale.display)
        assertEquals(DpSize(1140.dp, 720.dp), scale.initialSize(1f, 1200, 800))
        assertEquals(DesktopDisplayScale(), resolveDesktopScale("GNOME", false, 0, -1, null, null))
        assertEquals(DesktopDisplayScale(), resolveDesktopScale("KDE", false, null, null, null, null))
    }

    @Test
    fun `kdeglobals reads only the global scale in the KScreen section`(@TempDir root: Path) {
        val path = root.resolve("kdeglobals")
        assertNull(readKdeScale(root, KdeScaleSource.X11))
        Files.writeString(path, "[Other]\nScaleFactor=1\n[KScreen]\nScaleFactor = 1.25\n[General]\nScaleFactor=2")
        assertEquals(1.25f, readKdeScale(root, KdeScaleSource.X11))
        Files.writeString(path, "[Other]\nScaleFactor=2\n[KScreen]\nScaleFactor=bad")
        assertNull(readKdeScale(root, KdeScaleSource.X11))
    }

    @Test
    fun `only the X toolkit consumes KWin scale under Wayland`() {
        assertEquals(KdeScaleSource.X11, kdeScaleSource(false, "sun.awt.X11.XToolkit"))
        assertEquals(KdeScaleSource.XWAYLAND, kdeScaleSource(true, "sun.awt.X11.XToolkit"))
        assertNull(kdeScaleSource(true, "sun.awt.wl.WLToolkit"))
        assertNull(kdeScaleSource(true, "unknown"))
    }

    @Test
    fun `KWin scale stays independent of stale X11 preferences and GTK text`(@TempDir root: Path) {
        Files.writeString(root.resolve("kdeglobals"), "[KScreen]\nScaleFactor=2")
        val kwin = root.resolve("kwinrc")
        Files.writeString(kwin, "[General]\nScale=1\n[Xwayland]\nScale=1.5")
        assertEquals(2f, readKdeScale(root, KdeScaleSource.X11))
        val scale = DesktopDisplayScale(requireNotNull(readKdeScale(root, KdeScaleSource.XWAYLAND)))
        assertEquals(Density(1.5f, 1f), scale.density(Density(1f), 1f, 1f))
        assertEquals(Density(2f, 1f), scale.density(Density(2f), 1f, 1f))
        Files.writeString(kwin, "[Xwayland]\nScale=1.25")
        assertEquals(1.25f, readKdeScale(root, KdeScaleSource.XWAYLAND))
    }

    @Test
    fun `compositor scaling ignores missing invalid and leftover client scale`(@TempDir root: Path) {
        val globals = root.resolve("kdeglobals")
        val kwin = root.resolve("kwinrc")
        Files.writeString(globals, "[KScreen]\nScaleFactor=1.5")
        assertNull(readKdeScale(root, KdeScaleSource.XWAYLAND))
        for (bad in listOf("0", "NaN", "Infinity", "9", "bad")) {
            Files.writeString(kwin, "[Xwayland]\nScale=$bad")
            assertNull(readKdeScale(root, KdeScaleSource.XWAYLAND))
        }
        Files.writeString(kwin, "[Xwayland]\nScale=1.5")
        Files.writeString(globals, "[KScreen]\nXwaylandClientsScale=false")
        assertNull(readKdeScale(root, KdeScaleSource.XWAYLAND))
        Files.writeString(globals, "[KScreen]\nXwaylandClientsScale=true")
        assertEquals(1.5f, readKdeScale(root, KdeScaleSource.XWAYLAND))
    }
}
