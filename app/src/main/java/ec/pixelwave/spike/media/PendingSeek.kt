package ec.pixelwave.spike.media

import kotlin.math.abs

data class PendingSeek(val target: Long, val sentAt: Long) {
    // Only a fresh player report counts, never the UI's extrapolated clock.
    fun matches(position: Long, updatedAt: Long, speed: Float): Boolean {
        if (position < 0 || updatedAt < sentAt) return false
        val expected = target + ((updatedAt - sentAt) * speed).toLong()
        return abs(position - target) <= 1_000 || abs(position - expected) <= 1_000
    }
}
