package ec.pixelwave.spike.ui

enum class MascotPose {
    IDLE_STAND,
    WALK_1,
    WALK_2,
    PRESS,
    SIT,
    DANCE_1,
    DANCE_2,
    HOP
}

object MascotAnimationTimeline {
    const val WALK_DURATION_MS = 360L
    const val PRESS_DURATION_MS = 300L
    const val RETURN_DURATION_MS = 360L


    fun commandPose(elapsedMillis: Long, playing: Boolean): MascotPose {
        if (elapsedMillis < WALK_DURATION_MS) {
            return if ((elapsedMillis / 90L) % 2L == 0L) MascotPose.WALK_1 else MascotPose.WALK_2
        }
        if (elapsedMillis < WALK_DURATION_MS + PRESS_DURATION_MS) return MascotPose.PRESS
        if (elapsedMillis < WALK_DURATION_MS + PRESS_DURATION_MS + RETURN_DURATION_MS) {
            return if ((elapsedMillis / 90L) % 2L == 0L) MascotPose.WALK_2 else MascotPose.WALK_1
        }
        return restingPose(
            elapsedMillis - WALK_DURATION_MS - PRESS_DURATION_MS - RETURN_DURATION_MS,
            playing
        )
    }

    fun restingPose(elapsedMillis: Long, playing: Boolean): MascotPose {
        if (!playing) return MascotPose.SIT
        return when ((elapsedMillis / 180L) % 3L) {
            0L -> MascotPose.DANCE_1
            1L -> MascotPose.DANCE_2
            else -> MascotPose.HOP
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun waitingPose(elapsedMillis: Long, connecting: Boolean): MascotPose = MascotPose.SIT

    fun seatedBreathingScale(elapsedMillis: Long): Float =
        1f + 0.022f * kotlin.math.sin(elapsedMillis.coerceAtLeast(0L) * 2.0 * Math.PI / 2400.0).toFloat()
}