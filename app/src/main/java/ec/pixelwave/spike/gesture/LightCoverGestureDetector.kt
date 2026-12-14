package ec.pixelwave.spike.gesture

enum class LightCoverState {
    WAITING_FOR_LIGHT,
    READY,
    COVERED,
    COOLDOWN
}

class LightCoverGestureDetector(
    private val minimumBaselineLux: Float = 15f,
    private val coverRatio: Float = 0.35f,
    private val uncoverRatio: Float = 0.65f,
    private val minimumCoverMillis: Long = 100L,
    private val maximumCoverMillis: Long = 2_000L,
    private val cooldownMillis: Long = 800L,
    private val downwardBaselineAdjustment: Float = 0.05f,
    private val maximumBaselineRiseRatio: Float = 1.25f
) {
    private var baseline: Float? = null
    private var coveredAtMillis: Long? = null
    private var coverStartedDuringCooldown = false
    private var lastTriggeredAtMillis: Long? = null
    private var lastTimestampMillis: Long? = null
    private var logicalTimeMillis: Long? = null
    private var motionSuppressedUntil: Long? = null
    private var needsUncoveredAfterMotion = false

    val baselineLux: Float?
        get() = baseline

    val coverStartedAtMillis: Long?
        get() = coveredAtMillis

    val lastInputTimestampMillis: Long?
        get() = lastTimestampMillis

    val cooldownDeadlineMillis: Long?
        get() = lastTriggeredAtMillis?.plus(cooldownMillis)

    val isCalibrated: Boolean
        get() = baseline != null

    val isActive: Boolean
        get() = coveredAtMillis != null

    val state: LightCoverState
        get() = when {
            isActive -> LightCoverState.COVERED
            needsUncoveredAfterMotion || baseline == null -> LightCoverState.WAITING_FOR_LIGHT
            isInCooldown(logicalTimeMillis ?: lastTimestampMillis) -> LightCoverState.COOLDOWN
            else -> LightCoverState.READY
        }

    fun update(lux: Float, timestampMillis: Long): Boolean {
        if (!lux.isFinite() || lux < 0f || timestampMillis < 0L) return false
        val previousTimestamp = lastTimestampMillis
        if (previousTimestamp != null && timestampMillis < previousTimestamp) {
            reset()
            return false
        }
        lastTimestampMillis = timestampMillis
        logicalTimeMillis = maxOf(logicalTimeMillis ?: timestampMillis, timestampMillis)

        val currentBaseline = baseline
        // An inclination can change ambient light. Do not complete a cover
        // overlapping motion; require an uncovered reading before rearming.
        if (motionSuppressedUntil?.let { timestampMillis < it } == true) {
            if (currentBaseline == null || lux <= currentBaseline * coverRatio) {
                needsUncoveredAfterMotion = true
            }
            return false
        }
        if (needsUncoveredAfterMotion) {
            if (lux >= minimumBaselineLux) {
                needsUncoveredAfterMotion = false
                baseline = lux
            }
            return false
        }
        if (currentBaseline == null) {
            if (lux >= minimumBaselineLux) baseline = lux
            return false
        }

        val coverStartedAt = coveredAtMillis
        if (coverStartedAt == null) {
            if (lux <= currentBaseline * coverRatio) {
                coveredAtMillis = timestampMillis
                coverStartedDuringCooldown = isInCooldown(timestampMillis)
            } else if (lux >= minimumBaselineLux) {
                adaptBaseline(lux, currentBaseline)
            }
            return false
        }

        val duration = timestampMillis - coverStartedAt
        if (duration > maximumCoverMillis) {
            coveredAtMillis = null
            coverStartedDuringCooldown = false
            baseline = lux.takeIf { it >= minimumBaselineLux }
            return false
        }

        val recoveryThreshold = maxOf(minimumBaselineLux, currentBaseline * uncoverRatio)
        if (lux < recoveryThreshold) return false

        val canTrigger = duration in minimumCoverMillis..maximumCoverMillis &&
            !coverStartedDuringCooldown && !isInCooldown(timestampMillis)
        coveredAtMillis = null
        coverStartedDuringCooldown = false

        if (lux >= minimumBaselineLux) adaptBaseline(lux, currentBaseline)
        if (!canTrigger) return false

        lastTriggeredAtMillis = timestampMillis
        return true
    }

    fun suppressForMotion(timestampMillis: Long, quietMillis: Long) {
        if (timestampMillis < 0L || quietMillis <= 0L ||
            timestampMillis > Long.MAX_VALUE - quietMillis) return
        motionSuppressedUntil = maxOf(motionSuppressedUntil ?: 0L, timestampMillis + quietMillis)
        if (coveredAtMillis != null) needsUncoveredAfterMotion = true
        coveredAtMillis = null
        coverStartedDuringCooldown = false
    }

    fun advanceTime(nowMillis: Long): LightCoverState {
        if (nowMillis < 0L) return state
        val previousTime = logicalTimeMillis
        if (previousTime != null && nowMillis < previousTime) return state
        logicalTimeMillis = nowMillis

        val coverStartedAt = coveredAtMillis
        if (coverStartedAt != null && nowMillis - coverStartedAt > maximumCoverMillis) {
            coveredAtMillis = null
            coverStartedDuringCooldown = false
            baseline = null
        }
        return state
    }

    fun reset() {
        baseline = null
        coveredAtMillis = null
        coverStartedDuringCooldown = false
        lastTriggeredAtMillis = null
        lastTimestampMillis = null
        logicalTimeMillis = null
        motionSuppressedUntil = null
        needsUncoveredAfterMotion = false
    }

    private fun adaptBaseline(lux: Float, currentBaseline: Float) {
        baseline = if (lux > currentBaseline) {
            maxOf(minimumBaselineLux, minOf(lux, currentBaseline * maximumBaselineRiseRatio))
        } else {
            maxOf(
                minimumBaselineLux,
                currentBaseline + (lux - currentBaseline) * downwardBaselineAdjustment
            )
        }
    }

    private fun isInCooldown(timestampMillis: Long?): Boolean {
        val lastTriggered = lastTriggeredAtMillis ?: return false
        val now = timestampMillis ?: return false
        return now >= lastTriggered && now - lastTriggered < cooldownMillis
    }
}
