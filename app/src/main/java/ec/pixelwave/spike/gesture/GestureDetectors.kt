package ec.pixelwave.spike.gesture

class ProximityGestureDetector(
    private val debounceMillis: Long = 90L,
    private val maxNearMillis: Long = 3_000L,
    private val cooldownMillis: Long = 700L
) {
    private var stableNear: Boolean? = null
    private var nearStartedAt: Long? = null
    private var lastTriggeredAt: Long? = null
    private var lastTimestamp: Long? = null

    val isNear: Boolean?
        get() = stableNear

    fun update(value: Float, maximumRange: Float, timestampMillis: Long): Boolean {
        if (!value.isFinite() || !maximumRange.isFinite() || maximumRange < 0f) return false
        val previousTimestamp = lastTimestamp
        if (previousTimestamp != null && timestampMillis < previousTimestamp) {
            reset()
            return false
        }
        lastTimestamp = timestampMillis

        val reading = classify(value, maximumRange) ?: return false
        val stable = stableNear
        if (stable == null) {
            stableNear = reading
            return false
        }
        if (reading == stable) return false

        stableNear = reading
        if (reading) {
            nearStartedAt = timestampMillis
            return false
        }

        val startedAt = nearStartedAt
        nearStartedAt = null
        if (startedAt == null) return false
        val nearDuration = timestampMillis - startedAt
        if (nearDuration !in debounceMillis..maxNearMillis) return false
        val lastTrigger = lastTriggeredAt
        if (lastTrigger != null && timestampMillis - lastTrigger < cooldownMillis) return false

        lastTriggeredAt = timestampMillis
        return true
    }

    fun reset() {
        stableNear = null
        nearStartedAt = null
        lastTriggeredAt = null
        lastTimestamp = null
    }

    private fun classify(value: Float, maximumRange: Float): Boolean? {
        if (maximumRange == 0f) return value <= 0f
        val nearThreshold = maximumRange * 0.25f
        val farThreshold = maximumRange * 0.75f
        return when {
            value <= nearThreshold -> true
            value >= farThreshold -> false
            else -> null
        }
    }
}

enum class TiltDirection {
    LEFT,
    RIGHT
}

class TiltGestureDetector(
    private val calibrationMillis: Long = 250L,
    private val minimumCalibrationSamples: Int = 8,
    private val maximumSampleGapMillis: Long = 100L,
    private val quietDegrees: Float = 3f,
    private val triggerDegrees: Float = 25f,
    private val neutralDegrees: Float = 10f,
    private val holdMillis: Long = 100L,
    private val cooldownMillis: Long = 800L,
    private val neutralDwellMillis: Long = 300L,
    /** Center used until the person calibrates; null waits for a calibration. */
    private val defaultNeutral: Float? = null
) {
    private var calibrationAnchor: Float? = null
    private var calibrationStartedAt: Long? = null
    private var calibrationOffsetSum = 0f
    private var calibrationSamples = 0
    private var neutral: Float? = defaultNeutral
    private var armed = false
    private var candidateDirection: TiltDirection? = null
    private var candidateStartedAt: Long? = null
    private var neutralStartedAt: Long? = null
    private var neutralAnchor: Float? = null
    private var lastTriggeredAt: Long? = null
    private var lastTimestamp: Long? = null

    val isCalibrated: Boolean
        get() = neutral != null

    val isArmed: Boolean
        get() = armed

    val samplesCollectedForCalibration: Int
        get() = calibrationSamples

    fun relativeRollDegrees(rollDegrees: Float): Float? {
        val calibration = neutral ?: return null
        if (!rollDegrees.isFinite()) return null
        return wrap180(wrap180(rollDegrees) - calibration)
    }

    fun beginCalibration() {
        reset()
        neutral = null
    }

    /** Forgets the gesture in progress but keeps the center the person chose. */
    fun pause() {
        val center = neutral
        reset()
        neutral = center ?: defaultNeutral
    }

    fun update(rollDegrees: Float, timestampMillis: Long): TiltDirection? {
        if (!rollDegrees.isFinite()) {
            reset()
            return null
        }
        val previousTimestamp = lastTimestamp
        if (previousTimestamp != null && timestampMillis < previousTimestamp) {
            reset()
            return null
        }
        if (previousTimestamp != null && exceedsSampleGap(previousTimestamp, timestampMillis)) {
            if (neutral != null) {
                armed = false
                candidateDirection = null
                candidateStartedAt = null
                neutralStartedAt = null
                neutralAnchor = null
                lastTimestamp = timestampMillis
                return null
            }
            reset()
            lastTimestamp = timestampMillis
            calibrate(wrap180(rollDegrees), timestampMillis)
            return null
        }
        lastTimestamp = timestampMillis

        val current = wrap180(rollDegrees)
        val currentNeutral = neutral
        if (currentNeutral == null) {
            calibrate(current, timestampMillis)
            return null
        }

        val delta = wrap180(current - currentNeutral)
        if (kotlin.math.abs(delta) <= neutralDegrees) {
            candidateDirection = null
            candidateStartedAt = null
            val lastTrigger = lastTriggeredAt
            val cooldownComplete = lastTrigger == null ||
                hasElapsed(timestampMillis, lastTrigger, cooldownMillis)
            if (!cooldownComplete) {
                neutralStartedAt = null
                neutralAnchor = null
                return null
            }

            val anchor = neutralAnchor
            if (anchor == null || kotlin.math.abs(delta - anchor) > quietDegrees) {
                neutralAnchor = delta
                neutralStartedAt = timestampMillis
            }
            val neutralStart = neutralStartedAt ?: timestampMillis
            if (hasElapsed(timestampMillis, neutralStart, neutralDwellMillis)) {
                armed = true
            }
            return null
        }
        neutralStartedAt = null
        neutralAnchor = null
        if (!armed || kotlin.math.abs(delta) < triggerDegrees) {
            candidateDirection = null
            candidateStartedAt = null
            return null
        }

        val direction = if (delta > 0f) TiltDirection.RIGHT else TiltDirection.LEFT
        if (candidateDirection != direction) {
            candidateDirection = direction
            candidateStartedAt = timestampMillis
            return null
        }
        val startedAt = candidateStartedAt ?: timestampMillis
        if (!hasElapsed(timestampMillis, startedAt, holdMillis)) return null

        lastTriggeredAt = timestampMillis
        armed = false
        candidateDirection = null
        candidateStartedAt = null
        return direction
    }

    fun reset() {
        calibrationAnchor = null
        calibrationStartedAt = null
        calibrationOffsetSum = 0f
        calibrationSamples = 0
        neutral = defaultNeutral
        armed = false
        candidateDirection = null
        candidateStartedAt = null
        neutralStartedAt = null
        neutralAnchor = null
        lastTriggeredAt = null
        lastTimestamp = null
    }

    private fun calibrate(value: Float, timestampMillis: Long) {
        val anchor = calibrationAnchor
        if (anchor == null || kotlin.math.abs(wrap180(value - anchor)) > quietDegrees) {
            calibrationAnchor = value
            calibrationStartedAt = timestampMillis
            calibrationOffsetSum = 0f
            calibrationSamples = 1
            return
        }

        calibrationOffsetSum += wrap180(value - anchor)
        calibrationSamples++
        val startedAt = calibrationStartedAt ?: timestampMillis
        if (hasElapsed(timestampMillis, startedAt, calibrationMillis) &&
            calibrationSamples >= minimumCalibrationSamples
        ) {
            val averageOffset = calibrationOffsetSum / calibrationSamples
            neutral = wrap180(anchor + averageOffset)
            armed = true
            candidateDirection = null
            candidateStartedAt = null
        }
    }

    private fun wrap180(degrees: Float): Float {
        var wrapped = (degrees + 180f) % 360f
        if (wrapped < 0f) wrapped += 360f
        return wrapped - 180f
    }

    private fun exceedsSampleGap(previous: Long, current: Long): Boolean {
        if (current <= previous) return false
        if (maximumSampleGapMillis < 0L) return true
        return previous <= Long.MAX_VALUE - maximumSampleGapMillis &&
            current > previous + maximumSampleGapMillis
    }

    private fun hasElapsed(current: Long, startedAt: Long, duration: Long): Boolean {
        if (current < startedAt) return false
        if (duration <= 0L) return true
        return startedAt <= Long.MAX_VALUE - duration && current >= startedAt + duration
    }
}
