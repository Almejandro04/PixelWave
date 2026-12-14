package ec.pixelwave.spike.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSessionAutoSelectorTest {
    @Test
    fun prefersSinglePlayingCompatibleSession() {
        val paused = candidate("paused", SessionPlaybackKind.PAUSED, hasMetadata = true)
        val playing = candidate("playing", SessionPlaybackKind.PLAYING)

        assertEquals(
            AutoSessionChoice.Selected(playing),
            MediaSessionAutoSelector.choose(listOf(paused, playing))
        )
    }

    @Test
    fun prefersPausedSessionWithMetadataOverPausedWithoutIt() {
        val metadata = candidate("metadata", SessionPlaybackKind.PAUSED, hasMetadata = true)
        val noMetadata = candidate("no-metadata", SessionPlaybackKind.PAUSED)

        assertEquals(
            AutoSessionChoice.Selected(metadata),
            MediaSessionAutoSelector.choose(listOf(noMetadata, metadata))
        )
    }

    @Test
    fun reportsAmbiguityInsteadOfChoosingArbitrarily() {
        val first = candidate("first", SessionPlaybackKind.PLAYING)
        val second = candidate("second", SessionPlaybackKind.PLAYING)

        val result = MediaSessionAutoSelector.choose(listOf(first, second))

        assertTrue(result is AutoSessionChoice.Ambiguous)
        assertEquals(listOf(first, second), (result as AutoSessionChoice.Ambiguous).candidates)
    }

    @Test
    fun ignoresSessionsWithoutMusicControls() {
        assertEquals(
            AutoSessionChoice.None,
            MediaSessionAutoSelector.choose(
                listOf(candidate("uncontrollable", SessionPlaybackKind.PLAYING, controls = false))
            )
        )
    }

    @Test
    fun prefersStartingOverPausedButPlayingOverStarting() {
        val paused = candidate("paused", SessionPlaybackKind.PAUSED, hasMetadata = true)
        val starting = candidate("starting", SessionPlaybackKind.STARTING)
        val playing = candidate("playing", SessionPlaybackKind.PLAYING)
        assertEquals(AutoSessionChoice.Selected(starting), MediaSessionAutoSelector.choose(listOf(paused, starting)))
        assertEquals(AutoSessionChoice.Selected(playing), MediaSessionAutoSelector.choose(listOf(starting, playing)))
    }

    private fun candidate(
        name: String,
        state: SessionPlaybackKind,
        hasMetadata: Boolean = false,
        controls: Boolean = true
    ) = AutoSessionCandidate(name, state, hasMetadata, controls)
}
