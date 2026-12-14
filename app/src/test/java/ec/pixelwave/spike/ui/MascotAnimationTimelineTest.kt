package ec.pixelwave.spike.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MascotAnimationTimelineTest {
    @Test
    fun commandWalksThenPressesAndReturnsToObservedPlaybackPose() {
        assertEquals(MascotPose.WALK_1, MascotAnimationTimeline.commandPose(0, playing = false))
        assertEquals(MascotPose.WALK_2, MascotAnimationTimeline.commandPose(100, playing = true))
        assertEquals(MascotPose.PRESS, MascotAnimationTimeline.commandPose(400, playing = false))
        assertEquals(MascotPose.WALK_2, MascotAnimationTimeline.commandPose(800, playing = false))
        assertEquals(MascotPose.SIT, MascotAnimationTimeline.commandPose(1_100, playing = false))
        assertEquals(MascotPose.DANCE_1, MascotAnimationTimeline.commandPose(1_100, playing = true))
    }

    @Test
    fun reducedMotionCanUseStaticRestingPose() {
        assertEquals(MascotPose.SIT, MascotAnimationTimeline.restingPose(0, playing = false))
        assertEquals(MascotPose.DANCE_2, MascotAnimationTimeline.restingPose(180, playing = true))
    }

    @Test
    fun waitingScreensOnlySitAndBreathe() {
        for (connecting in listOf(false, true)) {
            for (elapsed in 0L..10000L step 125L) {
                assertEquals(MascotPose.SIT, MascotAnimationTimeline.waitingPose(elapsed, connecting))
            }
        }
        assertEquals(1f, MascotAnimationTimeline.seatedBreathingScale(0), 0.001f)
        assertEquals(1.022f, MascotAnimationTimeline.seatedBreathingScale(600), 0.001f)
        assertEquals(0.978f, MascotAnimationTimeline.seatedBreathingScale(1800), 0.001f)
    }
}