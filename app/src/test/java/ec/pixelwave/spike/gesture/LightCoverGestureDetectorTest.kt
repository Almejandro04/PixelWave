package ec.pixelwave.spike.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LightCoverGestureDetectorTest {
    @Test
    fun sparseOnChangeSamplesDetectCoverAndUncoverDuration() {
        val detector = calibrated()

        assertFalse(detector.update(30f, 4_000))
        assertTrue(detector.update(70f, 4_250))
    }

    @Test
    fun darknessAtStartupDoesNotCalibrateOrTrigger() {
        val detector = LightCoverGestureDetector()

        assertFalse(detector.update(2f, 0))
        assertFalse(detector.update(5f, 3_000))
        assertFalse(detector.isCalibrated)
        assertFalse(detector.isActive)

        assertFalse(detector.update(100f, 4_000))
        assertFalse(detector.update(30f, 4_100))
        assertTrue(detector.update(70f, 4_250))
    }

    @Test
    fun persistentDarknessCannotCalibrate() {
        val detector = LightCoverGestureDetector()

        listOf(0f, 1f, 5f, 14.9f).forEachIndexed { index, lux ->
            assertFalse(detector.update(lux, index * 10L))
        }

        assertEquals(LightCoverState.WAITING_FOR_LIGHT, detector.state)
        assertNull(detector.baselineLux)
    }

    @Test
    fun coverShorterThanOneHundredMillisDoesNotTrigger() {
        val detector = calibrated()

        assertFalse(detector.update(30f, 1_000))
        assertFalse(detector.update(70f, 1_099))
        assertEquals(LightCoverState.READY, detector.state)
    }

    @Test
    fun minimumDurationIsInclusive() {
        val detector = calibrated()

        assertFalse(detector.update(30f, 1_000))
        assertTrue(detector.update(70f, 1_100))
    }

    @Test
    fun maximumDurationIsInclusive() {
        val detector = calibrated()

        assertFalse(detector.update(30f, 1_000))
        assertTrue(detector.update(70f, 3_000))
    }

    @Test
    fun coverLongerThanMaximumRebaselinesWithoutTriggering() {
        val detector = calibrated()

        assertFalse(detector.update(30f, 1_000))
        assertFalse(detector.update(40f, 3_001))
        assertEquals(40f, detector.baselineLux!!, 0f)
        assertFalse(detector.isActive)
    }

    @Test
    fun coverageTimesOutWithoutAnotherSensorSample() {
        val detector = calibrated()

        assertFalse(detector.update(30f, 1_000))
        assertEquals(LightCoverState.COVERED, detector.advanceTime(3_000))
        assertEquals(100f, detector.baselineLux!!, 0f)
        assertEquals(LightCoverState.WAITING_FOR_LIGHT, detector.advanceTime(3_001))
        assertNull(detector.baselineLux)
        assertFalse(detector.isActive)
    }

    @Test
    fun expiredDarkCoverWaitsForNewDimAmbientBaseline() {
        val detector = calibrated()

        assertFalse(detector.update(30f, 1_000))
        detector.advanceTime(3_001)
        assertFalse(detector.update(10f, 3_100))
        assertNull(detector.baselineLux)

        assertFalse(detector.update(20f, 3_200))
        assertEquals(20f, detector.baselineLux!!, 0f)
        assertFalse(detector.isActive)
        assertFalse(detector.update(5f, 3_300))
        assertTrue(detector.update(15f, 3_400))
    }

    @Test
    fun darknessDuringCooldownAndLaterReleaseCannotTrigger() {
        val detector = calibrated()
        assertTrue(gesture(detector, 1_000))

        assertFalse(detector.update(30f, 1_500))
        assertFalse(detector.update(70f, 2_000))
        assertEquals(LightCoverState.READY, detector.state)
    }

    @Test
    fun cooldownRequiresEightHundredMillisAfterDetection() {
        val detector = calibrated()
        assertTrue(gesture(detector, 1_000))

        assertFalse(detector.update(30f, 1_700))
        assertFalse(detector.update(70f, 1_800))
        assertFalse(detector.update(30f, 1_950))
        assertTrue(detector.update(70f, 2_100))
    }

    @Test
    fun cooldownIsActiveAtSevenHundredNinetyNineAndReadyAtEightHundred() {
        val detector = calibrated()
        assertTrue(gesture(detector, 1_000))

        assertEquals(LightCoverState.COOLDOWN, detector.advanceTime(1_949))
        assertEquals(LightCoverState.READY, detector.advanceTime(1_950))
    }

    @Test
    fun coverStartingAtSevenHundredNinetyNineIsSuppressedButEightHundredIsAllowed() {
        val detector = calibrated()
        assertTrue(gesture(detector, 1_000))

        assertFalse(detector.update(30f, 1_949))
        assertFalse(detector.update(70f, 2_049))
        assertFalse(detector.update(30f, 2_050))
        assertTrue(detector.update(70f, 2_150))
    }

    @Test
    fun cooldownExpiredBeforeCoverCanAllowNextGesture() {
        val detector = calibrated()
        assertTrue(gesture(detector, 1_000))

        assertFalse(detector.update(30f, 1_950))
        assertTrue(detector.update(70f, 2_050))
    }

    @Test
    fun invalidLuxValuesDoNotChangeCalibrationOrTrigger() {
        val detector = calibrated()
        val baseline = detector.baselineLux

        listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -1f)
            .forEachIndexed { index, lux ->
                assertFalse(detector.update(lux, 1_000L + index))
            }

        assertEquals(baseline, detector.baselineLux)
        assertFalse(detector.isActive)
        assertFalse(detector.update(30f, 2_000))
        assertTrue(detector.update(70f, 2_100))
    }

    @Test
    fun negativeTimestampIsRejectedWithoutChangingCalibration() {
        val detector = calibrated()

        assertFalse(detector.update(30f, -1))
        assertEquals(100f, detector.baselineLux!!, 0f)
        assertFalse(detector.isActive)
        assertFalse(detector.update(30f, 1_000))
        assertTrue(detector.update(70f, 1_100))
    }

    @Test
    fun insufficientLightDoesNotEndCoverOrReplaceBaseline() {
        val detector = calibrated()

        assertFalse(detector.update(30f, 1_000))
        assertFalse(detector.update(14f, 1_200))
        assertTrue(detector.isActive)
        assertEquals(100f, detector.baselineLux!!, 0f)
        assertTrue(detector.update(70f, 1_300))
    }

    @Test
    fun relativeCoverAndRecoveryThresholdsAreInclusive() {
        val detector = calibrated()

        assertFalse(detector.update(35f, 1_000))
        assertTrue(detector.update(65f, 1_100))
    }

    @Test
    fun baselineNeverAdaptsBelowFifteenLuxAndFifteenIsValid() {
        val detector = LightCoverGestureDetector()

        assertFalse(detector.update(15f, 0))
        assertFalse(detector.update(14f, 10))
        assertEquals(15f, detector.baselineLux!!, 0f)
        assertFalse(detector.update(5.25f, 100))
        assertTrue(detector.update(15f, 200))
    }

    @Test
    fun baselineMovesGraduallyDownOutsideCoverAndFreezesWhileCovered() {
        val detector = calibrated()

        assertFalse(detector.update(80f, 500))
        assertEquals(99f, detector.baselineLux!!, 0f)
        assertFalse(detector.update(30f, 1_000))
        assertFalse(detector.update(20f, 1_100))
        assertEquals(99f, detector.baselineLux!!, 0f)
    }

    @Test
    fun transientLightPeakIsCappedAndDoesNotBlockNextGesture() {
        val detector = calibrated()

        assertFalse(detector.update(1_000f, 500))
        assertEquals(125f, detector.baselineLux!!, 0f)
        assertFalse(detector.update(100f, 600))
        assertEquals(123.75f, detector.baselineLux!!, 0f)
        assertFalse(detector.update(30f, 1_000))
        assertTrue(detector.update(81f, 1_100))
    }

    @Test
    fun timestampRegressionResetsAndRequiresFreshBaseline() {
        val detector = LightCoverGestureDetector()
        assertFalse(detector.update(100f, 0))
        assertFalse(detector.update(30f, 1_000))

        assertFalse(detector.update(70f, 999))
        assertFalse(detector.isCalibrated)
        assertFalse(detector.isActive)
        assertFalse(detector.update(10f, 1_100))
        assertFalse(detector.update(100f, 1_200))
        assertFalse(detector.update(30f, 1_300))
        assertTrue(detector.update(70f, 1_400))
    }

    @Test
    fun doubleValidGestureWorksAfterCooldown() {
        val detector = calibrated()

        assertTrue(gesture(detector, 1_000))
        assertTrue(gesture(detector, 2_000))
    }

    private fun calibrated(): LightCoverGestureDetector =
        LightCoverGestureDetector().also { assertFalse(it.update(100f, 0)) }

    private fun gesture(detector: LightCoverGestureDetector, coveredAt: Long): Boolean {
        detector.update(30f, coveredAt)
        return detector.update(70f, coveredAt + 150L)
    }
}
