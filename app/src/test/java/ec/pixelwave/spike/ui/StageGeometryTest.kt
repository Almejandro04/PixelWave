package ec.pixelwave.spike.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StageGeometryTest {
    @Test fun tallScreenPreservesTableAndFillsHeight() {
        val g = StageGeometry(360f, 760f)
        assertEquals(0f, g.x(0f), 0.01f)
        assertEquals(360f, g.x(340f), 0.01f)
        assertEquals(760f, g.y(510f), 0.01f)
        assertEquals(21f * g.scale, g.y(431f) - g.y(410f), 0.01f)
        assertTrue(g.y(380f) > 380f * g.scale)
    }
    @Test fun shortScreenKeepsButtonTargetsInside() {
        val g = StageGeometry(400f, 500f)
        assertTrue(g.x(4f) >= 0f)
        assertTrue(g.x(336f) <= 400f)
        assertTrue(g.y(468f) < 500f)
    }
}
