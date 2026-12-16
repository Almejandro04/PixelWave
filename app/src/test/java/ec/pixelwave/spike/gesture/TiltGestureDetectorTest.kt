package ec.pixelwave.spike.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TiltGestureDetectorTest {
    @Test
    fun calibrationNeedsQuietWindowAndMinimumSamples() {
        val detector = TiltGestureDetector(minimumCalibrationSamples = 8)
        assertNull(detector.update(0f, 0))
        repeat(6) { detector.update(0f, (it + 1) * 40L) }
        assertFalse(detector.isCalibrated)
        detector.update(0f, 260)
        assertTrue(detector.isCalibrated)
        assertTrue(detector.isArmed)
    }

    @Test
    fun positiveIsRightAndNegativeIsLeftAfterSustainedTilt() {
        val rightDetector = calibratedDetector()
        assertNull(rightDetector.update(30f, 300))
        assertNull(rightDetector.update(30f, 399))
        assertEquals(TiltDirection.RIGHT, rightDetector.update(30f, 400))

        val leftDetector = calibratedDetector()
        assertNull(leftDetector.update(-30f, 300))
        assertEquals(TiltDirection.LEFT, leftDetector.update(-30f, 400))
    }

    @Test
    fun changingDirectionRestartsTheHoldWindow() {
        val detector = calibratedDetector()
        assertNull(detector.update(30f, 300))
        assertNull(detector.update(30f, 350))
        assertNull(detector.update(-30f, 360))
        assertNull(detector.update(-30f, 459))
        assertEquals(TiltDirection.LEFT, detector.update(-30f, 460))
    }

    @Test
    fun mustReturnToNeutralAndWaitForCooldownBeforeRearming() {
        val detector = calibratedDetector()
        detector.update(30f, 300)
        assertEquals(TiltDirection.RIGHT, detector.update(30f, 400))
        assertNull(detector.update(2f, 500))
        assertNull(detector.update(-30f, 600))
        assertNull(detector.update(-30f, 700))
        for (timestamp in 800L..1_600L step 100L) detector.update(2f, timestamp)
        assertNull(detector.update(-30f, 1_700))
        assertEquals(TiltDirection.LEFT, detector.update(-30f, 1_800))
    }

    @Test
    fun neutralDuringCooldownDoesNotCountAndOppositeBounceNeedsStableReturnInBothDirections() {
        for (sign in listOf(1f, -1f)) {
            val detector = calibratedDetector()
            val first = if (sign > 0f) TiltDirection.RIGHT else TiltDirection.LEFT
            val opposite = if (sign > 0f) TiltDirection.LEFT else TiltDirection.RIGHT
            detector.update(sign * 30f, 300)
            assertEquals(first, detector.update(sign * 30f, 400))
            assertFalse(detector.isArmed)

            for (timestamp in 500L..1_100L step 100L) {
                assertNull(detector.update(0f, timestamp))
            }
            assertNull(detector.update(0f, 1_190))
            assertNull(detector.update(-sign * 30f, 1_200))
            assertNull(detector.update(-sign * 30f, 1_300))
            assertNull(detector.update(-sign * 30f, 1_400))
            assertFalse(detector.isArmed)

            for (timestamp in 1_500L..1_800L step 100L) {
                assertNull(detector.update(0f, timestamp))
            }
            assertTrue(detector.isArmed)
            assertNull(detector.update(-sign * 30f, 1_900))
            assertEquals(opposite, detector.update(-sign * 30f, 2_000))
        }
    }

    @Test
    fun longGapDuringTiltPreservesCalibrationAndRequiresFreshNeutralDwell() {
        val detector = calibratedDetector()
        assertNull(detector.update(30f, 300))
        assertNull(detector.update(30f, 401))
        assertTrue(detector.isCalibrated)

        for (timestamp in 402L..702L step 100L) {
            assertNull(detector.update(2f, timestamp))
        }
        assertTrue(detector.isArmed)
        assertNull(detector.update(-30f, 703))
        assertEquals(TiltDirection.LEFT, detector.update(-30f, 803))
    }

    @Test
    fun longGapDuringCooldownNeutralRestartsDwellWithoutTriggering() {
        val detector = calibratedDetector()
        detector.update(30f, 300)
        assertEquals(TiltDirection.RIGHT, detector.update(30f, 400))

        assertNull(detector.update(2f, 500))
        assertNull(detector.update(2f, 601))
        assertNull(detector.update(-30f, 602))
        assertNull(detector.update(-30f, 702))
        assertNull(detector.update(-30f, 802))

        assertNull(detector.update(2f, 900))
        assertNull(detector.update(2f, 1_000))
        assertNull(detector.update(2f, 1_100))
        for (timestamp in 1_200L..1_500L step 100L) {
            assertNull(detector.update(2f, timestamp))
        }
        assertNull(detector.update(-30f, 1_600))
        assertEquals(TiltDirection.LEFT, detector.update(-30f, 1_700))
    }

    @Test
    fun wrapsAcrossPositiveAndNegative180Degrees() {
        val detector = calibratedDetector(179f)
        assertEquals(2f, detector.relativeRollDegrees(-179f)!!, 0.01f)
        assertNull(detector.update(-179f, 300))
        assertNull(detector.update(-150f, 400))
        assertEquals(TiltDirection.RIGHT, detector.update(-150f, 500))
        assertEquals(0f, detector.relativeRollDegrees(179f)!!, 0.01f)
    }

    @Test
    fun nonFiniteInputAndExplicitResetRequireFreshCalibration() {
        val detector = calibratedDetector()
        assertNull(detector.update(Float.NaN, 300))
        assertFalse(detector.isCalibrated)
        calibrate(detector, 0f, 400)
        assertTrue(detector.isCalibrated)
        detector.beginCalibration()
        assertFalse(detector.isCalibrated)
        calibrate(detector, 0f, 700)
        assertTrue(detector.isCalibrated)
        assertNull(detector.update(30f, 1_000))
        assertNull(detector.update(-30f, 999))
        assertFalse(detector.isCalibrated)
    }

    @Test
    fun continuousSamplesDoNotRearmOnBriefNeutralCrossing() {
        // No gaps: isolate dwell from sample-gap protection, in both directions.
        for (sign in listOf(1f, -1f)) {
            val detector = calibratedDetector()
            val first = if (sign > 0f) TiltDirection.RIGHT else TiltDirection.LEFT
            val opposite = if (sign > 0f) TiltDirection.LEFT else TiltDirection.RIGHT
            detector.update(sign * 30f, 300)
            assertEquals(first, detector.update(sign * 30f, 400))
            for (ts in 500L..1100L step 100L) assertNull(detector.update(sign * 30f, ts))
            assertNull(detector.update(2f, 1200))
            assertNull(detector.update(-sign * 30f, 1250))
            assertNull(detector.update(-sign * 30f, 1350))
            for (ts in 1400L..1700L step 100L) assertNull(detector.update(0f, ts))
            assertNull(detector.update(-sign * 30f, 1750))
            assertEquals(opposite, detector.update(-sign * 30f, 1850))
        }
    }

    @Test
    fun oscillationInsideNeutralBandDoesNotRearm() {
        val detector = calibratedDetector(15f)
        detector.update(45f, 300)
        assertEquals(TiltDirection.RIGHT, detector.update(45f, 400))
        for (ts in 500L..1100L step 100L) assertNull(detector.update(45f, ts))
        for (ts in 1200L..1500L step 100L) {
            val delta = if ((ts / 100L) % 2L == 0L) 9f else -9f
            assertNull(detector.update(15f + delta, ts))
        }
        assertNull(detector.update(-15f, 1550))
        assertNull(detector.update(-15f, 1650))
        for (ts in 1700L..2000L step 100L) assertNull(detector.update(15f, ts))
        assertNull(detector.update(-15f, 2050))
        assertEquals(TiltDirection.LEFT, detector.update(-15f, 2150))
    }

    @Test
    fun defaultCenterWorksWithoutCalibrationButStillNeedsNeutralFirst() {
        val detector = TiltGestureDetector(defaultNeutral = 0f)
        assertTrue(detector.isCalibrated)
        for (ts in 0L..300L step 100L) assertNull(detector.update(30f, ts))
        for (ts in 400L..700L step 100L) assertNull(detector.update(0f, ts))
        assertNull(detector.update(30f, 800))
        assertEquals(TiltDirection.RIGHT, detector.update(30f, 900))
    }

    @Test
    fun pauseKeepsTheCalibratedCenterAndCalibrationReplacesIt() {
        val detector = TiltGestureDetector(defaultNeutral = 0f)
        detector.beginCalibration()
        assertFalse(detector.isCalibrated)
        calibrate(detector, 20f, 0)
        detector.pause()
        assertFalse(detector.isArmed)
        assertEquals(5f, detector.relativeRollDegrees(25f)!!, 0.01f)
    }

    private fun calibratedDetector(neutral: Float = 0f): TiltGestureDetector =
        TiltGestureDetector().also { calibrate(it, neutral, 0) }

    private fun calibrate(detector: TiltGestureDetector, neutral: Float, startMillis: Long) {
        for (index in 0 until 8) {
            detector.update(neutral, startMillis + index * 40L)
        }
        detector.update(neutral, startMillis + 280L)
    }
}
