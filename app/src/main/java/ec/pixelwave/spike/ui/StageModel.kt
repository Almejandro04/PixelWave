package ec.pixelwave.spike.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the music is doing; the shop lighting follows it. */
enum class StageMood { WAITING, PAUSED, PLAYING }

/** Order matches the cells of suco_strip.png. */
enum class SucoPose { STAND, WALK_1, WALK_2, SIT, DANCE_1, DANCE_2, HOP }

/** Pure rules of the scene, in art pixels, so they can be tested without Android. */
object StageModel {
    const val ART_WIDTH = 180
    const val ART_HEIGHT = 218
    const val FLOOR_Y = 212
    const val CENTER_X = 90f
    private const val ARROW_ROOM = 32f

    const val WALK_OUT_MS = 340L
    const val HOP_MS = 220L
    private const val HOP_HEIGHT = 9f
    private const val STEP_MS = 120L
    private const val DANCE_MS = 340L
    private const val MOVING_THRESHOLD = 2f

    /** Whole screen pixels per art pixel that cover the view, so every art pixel stays square. */
    fun pixelSize(width: Int, height: Int): Int =
        max(ceil(width / ART_WIDTH.toFloat()), ceil(height / ART_HEIGHT.toFloat())).toInt().coerceAtLeast(1)

    /** Art pixels visible from the center to each side; the sides can be cropped on tall screens. */
    fun visibleHalf(width: Int, pixelSize: Int): Float = (width / 2f / pixelSize).coerceAtMost(ART_WIDTH / 2f)

    /** Suco's goal: the tilt of the phone, or the side of the button that was just pressed. */
    fun targetX(lean: Float, reactionDirection: Int, reactionElapsed: Long?, visibleHalf: Float): Float {
        val reacting = reactionElapsed != null && reactionElapsed < hopStart(reactionDirection) + HOP_MS
        val amount = if (reacting && reactionDirection != 0) reactionDirection.toFloat() else lean.coerceIn(-1f, 1f)
        return CENTER_X + amount * (visibleHalf - ARROW_ROOM).coerceAtLeast(0f)
    }

    fun breathOffset(clock: Long): Int = ((clock / 1_600L) % 2).toInt()

    fun hopOffset(reactionDirection: Int, reactionElapsed: Long?): Int {
        val elapsed = (reactionElapsed ?: return 0) - hopStart(reactionDirection)
        if (elapsed !in 0 until HOP_MS) return 0
        return (sin(elapsed * PI / HOP_MS) * HOP_HEIGHT).roundToInt()
    }

    fun pose(mood: StageMood, distanceToTarget: Float, lean: Float, hopping: Boolean, clock: Long): SucoPose = when {
        hopping -> SucoPose.HOP
        abs(distanceToTarget) > MOVING_THRESHOLD ->
            if ((clock / STEP_MS) % 2L == 0L) SucoPose.WALK_1 else SucoPose.WALK_2
        abs(lean) > 0.2f -> SucoPose.STAND
        mood == StageMood.PLAYING -> if ((clock / DANCE_MS) % 2L == 0L) SucoPose.DANCE_1 else SucoPose.DANCE_2
        else -> SucoPose.SIT
    }

    /** 1 is the fully lit shop. A hand over the sensor darkens it, like covering the lamp. */
    fun light(mood: StageMood, covered: Boolean): Float = when {
        covered -> 0.25f
        mood == StageMood.PLAYING -> 1f
        mood == StageMood.PAUSED -> 0.72f
        else -> 0.55f
    }

    private fun hopStart(direction: Int): Long = if (direction == 0) 0L else WALK_OUT_MS
}
