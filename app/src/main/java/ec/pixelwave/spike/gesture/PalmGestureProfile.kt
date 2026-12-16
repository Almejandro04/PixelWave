package ec.pixelwave.spike.gesture

/** Conservative defaults for a phone held in the hand. */
object PalmGestureProfile {
    const val LIGHT_COVER_RATIO = 0.33f
    const val LIGHT_UNCOVER_RATIO = 0.82f
    const val LIGHT_MIN_COVER_MS = 260L
    const val LIGHT_MAX_COVER_MS = 1_650L
    const val LIGHT_COOLDOWN_MS = 1_250L
    const val LIGHT_MOTION_GUARD_DEGREES = 20f
    const val LIGHT_MOTION_QUIET_MS = 300L
    const val TILT_TRIGGER_DEGREES = 30f
    const val TILT_HOLD_MS = 180L
    const val TILT_COOLDOWN_MS = 950L
    const val TILT_NEUTRAL_DWELL_MS = 400L
    const val PROXIMITY_MIN_NEAR_MS = 160L
    const val PROXIMITY_MAX_NEAR_MS = 4_000L
    const val PROXIMITY_COOLDOWN_MS = 1_000L

    fun light() = LightCoverGestureDetector(
        coverRatio = LIGHT_COVER_RATIO,
        uncoverRatio = LIGHT_UNCOVER_RATIO,
        minimumCoverMillis = LIGHT_MIN_COVER_MS,
        maximumCoverMillis = LIGHT_MAX_COVER_MS,
        cooldownMillis = LIGHT_COOLDOWN_MS,
        downwardBaselineAdjustment = 0.12f,
        maximumBaselineRiseRatio = 1.12f
    )

    fun tilt() = TiltGestureDetector(
        triggerDegrees = TILT_TRIGGER_DEGREES,
        holdMillis = TILT_HOLD_MS,
        cooldownMillis = TILT_COOLDOWN_MS,
        neutralDwellMillis = TILT_NEUTRAL_DWELL_MS,
        defaultNeutral = 0f
    )

    fun proximity() = ProximityGestureDetector(
        debounceMillis = PROXIMITY_MIN_NEAR_MS,
        maxNearMillis = PROXIMITY_MAX_NEAR_MS,
        cooldownMillis = PROXIMITY_COOLDOWN_MS
    )
}
