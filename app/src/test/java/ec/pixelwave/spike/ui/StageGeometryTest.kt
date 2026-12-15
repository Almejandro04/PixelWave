package ec.pixelwave.spike.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StageGeometryTest {
    @Test fun tallScreenPreservesUniformAspectAndCentersVertically() {
        val g = StageGeometry(360f, 760f)
        val renderedWidth = g.x(340f) - g.x(0f)
        val renderedHeight = g.y(510f) - g.y(0f)
        assertEquals(0f, g.x(0f), 0.01f)
        assertEquals(360f, g.x(340f), 0.01f)
        assertEquals(510f / 340f, renderedHeight / renderedWidth, 0.001f)
        assertEquals(380f, (g.y(0f) + g.y(510f)) / 2f, 0.01f)
        assertTrue(g.y(0f) > 0f && g.y(510f) < 760f)
    }

    @Test fun shortScreenPreservesAspectAndKeepsButtonTargetsInside() {
        val g = StageGeometry(400f, 500f)
        val renderedWidth = g.x(340f) - g.x(0f)
        val renderedHeight = g.y(510f) - g.y(0f)
        assertEquals(510f / 340f, renderedHeight / renderedWidth, 0.001f)
        assertTrue(g.x(8f) >= 0f)
        assertTrue(g.x(332f) <= 400f)
        assertTrue(g.y(468f) < 500f)
        assertEquals(0f, g.y(0f), 0.01f)
        assertEquals(500f, g.y(510f), 0.01f)
    }

    @Test fun buttonTargetsKeepSeparationAndStayInsideStage() {
        val g = StageGeometry(411f, 670f)
        val prevRight = g.x(8f + 100f)
        val playLeft = g.x(120f)
        val playRight = g.x(120f + 100f)
        val nextLeft = g.x(232f)
        assertEquals(StageGeometry.PREVIOUS_X, 8f + 50f, 0.01f)
        assertEquals(StageGeometry.PLAY_X, 120f + 50f, 0.01f)
        assertEquals(StageGeometry.NEXT_X, 232f + 50f, 0.01f)
        assertTrue(playLeft - prevRight >= 12f * g.scale - 0.01f)
        assertTrue(nextLeft - playRight >= 12f * g.scale - 0.01f)
        assertTrue(g.x(8f) >= g.x(0f))
        assertTrue(g.x(232f + 100f) <= g.x(340f))
    }
}
