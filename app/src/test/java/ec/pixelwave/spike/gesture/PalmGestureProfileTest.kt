package ec.pixelwave.spike.gesture

import org.junit.Assert.*
import org.junit.Test

class PalmGestureProfileTest {
    @Test fun partialShadowAndQuickShadowDoNotPause() {
        val d = PalmGestureProfile.light()
        assertFalse(d.update(24f, 0))
        assertFalse(d.update(8f, 1000))
        assertFalse(d.update(24f, 1600))
        assertFalse(d.update(2f, 2000))
        assertFalse(d.update(24f, 2200))
    }

    @Test fun clearIntentionalCoverStillWorksAndCannotDoubleTrigger() {
        val d = PalmGestureProfile.light()
        d.update(24f, 0)
        assertFalse(d.update(3f, 1000))
        assertTrue(d.update(24f, 1600))
        assertFalse(d.update(2f, 2000))
        assertFalse(d.update(24f, 2600))
        assertFalse(d.update(3f, 3000))
        assertTrue(d.update(24f, 3600))
    }

    @Test fun recordedIntentionalPalmCoverAtTwentyFourLuxIsDetected() {
        val d = PalmGestureProfile.light()
        d.update(24.640308f, 0)
        val gesture = listOf(
            11.002501f to 160L, 9.990001f to 320L, 8.0325f to 480L,
            7.0200005f to 640L, 17.01f to 800L, 20.9925f to 960L
        )
        val detected = gesture.map { (lux, time) -> d.update(lux,time) }
        assertEquals(listOf(false,false,false,false,false,true), detected)
    }

    @Test fun recordedLongShadowFromS23DoesNotPause() {
        val d = PalmGestureProfile.light()
        d.update(24.975f, 0)
        val samples = listOf(
            22.005f to 2740L, 19.98f to 2900L, 18.9675f to 3060L,
            18.0225f to 3220L, 7.02f to 3380L, 9.99f to 3700L,
            6.0075f to 3860L, 4.995f to 4020L, 7.02f to 4500L,
            8.0325f to 4660L, 9.99f to 4980L, 13.0275f to 5140L,
            19.98f to 5300L, 24.975f to 5500L
        )
        samples.forEach { (lux, time) -> assertFalse("lux=$lux time=$time", d.update(lux,time)) }
    }

    @Test fun movementCancelsCoverAndRequiresUncoverBeforeNextGesture() {
        val d = PalmGestureProfile.light()
        d.update(25f, 0)
        assertFalse(d.update(3f, 1000))
        d.suppressForMotion(1100, PalmGestureProfile.LIGHT_MOTION_QUIET_MS)
        assertFalse(d.update(25f, 1300))
        assertFalse(d.update(3f, 1600))
        assertFalse(d.update(25f, 2200))
        assertFalse(d.update(3f, 2500))
        assertTrue(d.update(25f, 3100))
    }

    @Test fun motionWithoutShadowDoesNotConsumeNextIntentionalGesture() {
        val d = PalmGestureProfile.light()
        d.update(25f, 0)
        d.suppressForMotion(1000, PalmGestureProfile.LIGHT_MOTION_QUIET_MS)
        assertFalse(d.update(25f, 1300))
        assertFalse(d.update(3f, 1600))
        assertTrue(d.update(25f, 2200))
    }

    @Test fun ambientChangeAfterMotionCanRecalibrateWithoutTrigger() {
        val d = PalmGestureProfile.light()
        d.update(100f, 0)
        d.suppressForMotion(1000, PalmGestureProfile.LIGHT_MOTION_QUIET_MS)
        assertFalse(d.update(5f, 1100))
        assertFalse(d.update(25f, 1600))
        assertEquals(25f, d.baselineLux!!, 0f)
        assertFalse(d.update(3f, 2000))
        assertTrue(d.update(25f, 2600))
    }

    @Test fun tiltRequiresBiggerSustainedIntentFromNeutral() {
        val d = PalmGestureProfile.tilt()
        // The center is fixed, so the gesture arms after resting upright for the neutral dwell.
        (-200L..280L step 40).forEach { assertNull(d.update(2f,it)) }
        assertTrue(d.isArmed)
        (320L..720L step 80L).forEach { assertNull(d.update(29f,it)) }
        assertNull(d.update(34f, 800))
        assertNull(d.update(34f, 880))
        assertNull(d.update(2f, 960))
        assertNull(d.update(-34f, 1040))
        assertNull(d.update(-34f, 1120))
        assertNull(d.update(-34f, 1200))
        assertEquals(TiltDirection.LEFT,d.update(-34f, 1220))
    }

    @Test fun proximityIgnoresShortNearAndStillAllowsDeliberateCover() {
        val d = PalmGestureProfile.proximity()
        assertFalse(d.update(5f,5f,0))
        assertFalse(d.update(0f,5f,1000))
        assertFalse(d.update(5f,5f,1120))
        assertFalse(d.update(0f,5f,2000))
        assertTrue(d.update(5f,5f,2400))
    }
}
