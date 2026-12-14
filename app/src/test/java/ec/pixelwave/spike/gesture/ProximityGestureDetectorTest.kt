package ec.pixelwave.spike.gesture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProximityGestureDetectorTest {
    @Test
    fun exactlyFarNearFarEventsUseTheirDwellForDebounce() {
        val detector = ProximityGestureDetector()
        assertFalse(detector.update(5f, 5f, 0))
        assertFalse(detector.update(0f, 5f, 100))
        assertTrue(detector.update(5f, 5f, 190))
    }

    @Test
    fun initialNearAndLeavingPocketDoNotTrigger() {
        val detector = ProximityGestureDetector()
        assertFalse(detector.update(0f, 5f, 0))
        assertFalse(detector.update(5f, 5f, 500))
        assertFalse(detector.update(0f, 5f, 700))
        assertTrue(detector.update(5f, 5f, 790))
    }

    @Test
    fun rejectsDwellUnderNinetyMillisAndOverThreeSeconds() {
        val short = ProximityGestureDetector()
        short.update(5f, 5f, 0)
        short.update(0f, 5f, 100)
        assertFalse(short.update(5f, 5f, 189))

        val long = ProximityGestureDetector()
        long.update(5f, 5f, 0)
        long.update(0f, 5f, 100)
        assertFalse(long.update(5f, 5f, 3_101))
    }

    @Test
    fun cooldownPreventsRepeatedThreeEventGestures() {
        val detector = ProximityGestureDetector()
        detector.update(5f, 5f, 0)
        assertTrue(gesture(detector, 10))
        assertFalse(gesture(detector, 500))
        assertTrue(gesture(detector, 1_000))
    }

    @Test
    fun hysteresisSupportsContinuousAndBinaryReadings() {
        val continuous = ProximityGestureDetector()
        continuous.update(4f, 4f, 0)
        continuous.update(0.5f, 4f, 10)
        assertFalse(continuous.update(2f, 4f, 80))
        assertTrue(continuous.update(3.5f, 4f, 100))

        val binary = ProximityGestureDetector()
        binary.update(1f, 0f, 0)
        binary.update(0f, 0f, 10)
        assertTrue(binary.update(1f, 0f, 100))
    }

    @Test
    fun resetRequiresFreshFarBaseline() {
        val detector = ProximityGestureDetector()
        detector.update(5f, 5f, 0)
        detector.update(0f, 5f, 10)
        detector.reset()
        assertFalse(detector.update(0f, 5f, 100))
        assertFalse(detector.update(5f, 5f, 110))
        assertFalse(detector.update(0f, 5f, 200))
        assertTrue(detector.update(5f, 5f, 290))
    }

    private fun gesture(detector: ProximityGestureDetector, nearAt: Long): Boolean {
        detector.update(0f, 5f, nearAt)
        return detector.update(5f, 5f, nearAt + 90)
    }
}
