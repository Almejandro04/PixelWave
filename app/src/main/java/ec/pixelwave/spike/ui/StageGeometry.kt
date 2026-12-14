package ec.pixelwave.spike.ui

import kotlin.math.min

/** One coordinate space for the artwork, sprites, effects and touch targets. */
data class StageGeometry(val width: Float, val height: Float) {
    val scale = min(width / 340f, height / 510f).coerceAtLeast(0.001f)
    val left = (width - 340f * scale) / 2f
    // Preserve the tabletop and button proportions. Only the scenery above expands.
    val split = 380f
    val topHeight = height - (510f - split) * scale
    fun x(value: Float) = left + value * scale
    fun y(value: Float) = if (value <= split) value / split * topHeight
        else topHeight + (value - split) * scale
    companion object {
        const val PREVIOUS_X = 58f
        const val PLAY_X = 170f
        const val NEXT_X = 282f
        const val PRESS_Y = 431f
    }
}
