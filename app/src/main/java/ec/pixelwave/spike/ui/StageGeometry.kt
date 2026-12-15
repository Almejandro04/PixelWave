package ec.pixelwave.spike.ui

import kotlin.math.min

/** Uniform 1:1 coordinate space for the artwork, sprites, effects and touch targets. */
data class StageGeometry(val width: Float, val height: Float) {
    val scale = min(width / STAGE_WIDTH, height / STAGE_HEIGHT).coerceAtLeast(0.001f)
    val left = (width - STAGE_WIDTH * scale) / 2f
    val top = (height - STAGE_HEIGHT * scale) / 2f

    fun x(value: Float) = left + value * scale
    fun y(value: Float) = top + value * scale

    companion object {
        const val STAGE_WIDTH = 340f
        const val STAGE_HEIGHT = 510f
        const val PREVIOUS_X = 58f
        const val PLAY_X = 170f
        const val NEXT_X = 282f
        const val PRESS_Y = 431f
    }
}
