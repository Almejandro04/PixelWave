package ec.pixelwave.spike.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StageGeometryTest {
    @Test fun tallScreenPreservesUniformAspectAndAnchorsBottom() {
        val g = StageGeometry(360f, 760f)
        val renderedWidth = g.x(340f) - g.x(0f)
        val renderedHeight = g.y(510f) - g.y(0f)
        assertEquals(0f, g.x(0f), 0.01f)
        assertEquals(360f, g.x(340f), 0.01f)
        assertEquals(760f, g.y(510f), 0.01f)
        assertEquals(510f / 340f, renderedHeight / renderedWidth, 0.001f)
        assertTrue(g.y(0f) > 0f)
    }

    @Test fun shortScreenPreservesAspectAndKeepsButtonTargetsInside() {
        val g = StageGeometry(400f, 500f)
        val renderedWidth = g.x(340f) - g.x(0f)
        val renderedHeight = g.y(510f) - g.y(0f)
        assertEquals(510f / 340f, renderedHeight / renderedWidth, 0.001f)
        assertTrue(g.x(4f) >= 0f)
        assertTrue(g.x(336f) <= 400f)
        assertTrue(g.y(468f) < 500f)
        assertEquals(500f, g.y(510f), 0.01f)
    }
}
