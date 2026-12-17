package ec.pixelwave.spike.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StageModelTest {
    private val full = StageModel.visibleHalf(1080, 6)
    private val travel = 58f

    @Test
    fun pixelsAreWholeAndCoverTheView() {
        for ((width, height) in listOf(720 to 900, 1080 to 1060, 1220 to 1300, 1440 to 1800, 1080 to 2000)) {
            val pixel = StageModel.pixelSize(width, height)
            assertTrue(StageModel.ART_WIDTH * pixel >= width)
            assertTrue(StageModel.ART_HEIGHT * pixel >= height)
        }
        assertEquals(6, StageModel.pixelSize(1080, 1060))
        assertEquals(1, StageModel.pixelSize(0, 0))
    }

    @Test
    fun sucoFollowsTheTiltAndStopsAtTheArrows() {
        assertEquals(StageModel.CENTER_X, StageModel.targetX(0f, 0, null, full), 0.01f)
        assertEquals(StageModel.CENTER_X + travel, StageModel.targetX(3f, 0, null, full), 0.01f)
        assertEquals(StageModel.CENTER_X - travel / 2, StageModel.targetX(-0.5f, 0, null, full), 0.01f)
    }

    @Test
    fun sucoStaysOnScreenWhenTheSidesAreCropped() {
        val half = StageModel.visibleHalf(1080, StageModel.pixelSize(1080, 1346))
        val x = StageModel.targetX(1f, 0, null, half)
        assertTrue(half < StageModel.ART_WIDTH / 2f)
        assertTrue(x + 22f < StageModel.CENTER_X + half)
    }

    @Test
    fun buttonSendsSucoToItsSideThenHopsAndReturns() {
        val hopPeak = StageModel.WALK_OUT_MS + StageModel.HOP_MS / 2
        assertEquals(StageModel.CENTER_X - travel, StageModel.targetX(0f, -1, 100, full), 0.01f)
        assertEquals(0, StageModel.hopOffset(-1, 100))
        assertTrue(StageModel.hopOffset(-1, hopPeak) > 0)
        assertEquals(StageModel.CENTER_X, StageModel.targetX(0f, -1, 1_000, full), 0.01f)
        assertTrue(StageModel.hopOffset(0, StageModel.HOP_MS / 2) > 0)
    }

    @Test
    fun poseMatchesMusicAndMovement() {
        fun pose(mood: StageMood, distance: Float = 0f, lean: Float = 0f, hopping: Boolean = false) =
            StageModel.pose(mood, distance, lean, hopping, clock = 0)
        assertEquals(SucoPose.SIT, pose(StageMood.WAITING))
        assertEquals(SucoPose.SIT, pose(StageMood.PAUSED))
        assertEquals(SucoPose.DANCE_1, pose(StageMood.PLAYING))
        assertEquals(SucoPose.WALK_1, pose(StageMood.PLAYING, distance = 10f))
        assertEquals(SucoPose.STAND, pose(StageMood.PLAYING, lean = 0.5f))
        assertEquals(SucoPose.HOP, pose(StageMood.PAUSED, hopping = true))
    }

    @Test
    fun coveringTheSensorAlwaysDarkensTheShop() {
        for (mood in StageMood.entries) {
            assertTrue(StageModel.light(mood, covered = true) < StageModel.light(mood, covered = false))
        }
    }

    @Test
    fun narrowScreensKeepSucoCentered() {
        assertEquals(90f, StageModel.targetX(1f, 0, null, 20f), 0f)
        assertEquals(90f, StageModel.targetX(0f, -1, 10L, 20f), 0f)
    }

    @Test
    fun breathingMovesOnePixelAndReturns() {
        assertEquals(0, StageModel.breathOffset(0))
        assertEquals(1, StageModel.breathOffset(1600))
        assertEquals(0, StageModel.breathOffset(3200))
    }
}
