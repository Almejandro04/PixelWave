package ec.pixelwave.spike.media

enum class SessionPlaybackKind {
    PLAYING,
    STARTING,
    PAUSED,
    OTHER
}

data class AutoSessionCandidate<T>(
    val value: T,
    val playbackKind: SessionPlaybackKind,
    val hasMetadata: Boolean,
    val supportsMusicControls: Boolean
)

sealed class AutoSessionChoice<out T> {
    object None : AutoSessionChoice<Nothing>()
    data class Selected<T>(val candidate: AutoSessionCandidate<T>) : AutoSessionChoice<T>()
    data class Ambiguous<T>(val candidates: List<AutoSessionCandidate<T>>) : AutoSessionChoice<T>()
}

object MediaSessionAutoSelector {
    fun <T> choose(candidates: List<AutoSessionCandidate<T>>): AutoSessionChoice<T> {
        val compatible = candidates.filter { it.supportsMusicControls }
        if (compatible.isEmpty()) return AutoSessionChoice.None
        val bestRank = compatible.minOf { rank(it) }
        val best = compatible.filter { rank(it) == bestRank }
        return if (best.size == 1) {
            AutoSessionChoice.Selected(best.single())
        } else {
            AutoSessionChoice.Ambiguous(best)
        }
    }

    private fun rank(candidate: AutoSessionCandidate<*>): Int = when {
        candidate.playbackKind == SessionPlaybackKind.PLAYING -> 0
        candidate.playbackKind == SessionPlaybackKind.STARTING -> 1
        candidate.playbackKind == SessionPlaybackKind.PAUSED && candidate.hasMetadata -> 2
        candidate.playbackKind == SessionPlaybackKind.PAUSED -> 3
        candidate.hasMetadata -> 4
        else -> 5
    }
}
