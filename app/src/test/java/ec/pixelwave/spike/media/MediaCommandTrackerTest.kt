package ec.pixelwave.spike.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaCommandTrackerTest {
    @Test
    fun commandIsNotConfirmedByItsInitialState() {
        val tracker = MediaCommandTracker()
        assertTrue(tracker.begin(MediaCommand.PLAY, 100, MediaCommandTracker.PAUSED, "track-a"))
        assertEquals(
            CommandStatus.SENT,
            tracker.observe(MediaCommandTracker.PAUSED, "track-a", 101)
        )
        assertEquals(
            CommandStatus.CONFIRMED,
            tracker.observe(MediaCommandTracker.PLAYING, "track-a", 102)
        )
    }

    @Test
    fun nextRequiresObservedMetadataChange() {
        val tracker = MediaCommandTracker()
        tracker.begin(MediaCommand.NEXT, 10, MediaCommandTracker.PAUSED, "track-a")
        assertEquals(CommandStatus.SENT, tracker.observe(MediaCommandTracker.PAUSED, "track-a", 11))
        assertEquals(CommandStatus.CONFIRMED, tracker.observe(MediaCommandTracker.PAUSED, "track-b", 12))
    }

    @Test
    fun timeoutBecomesUnknownNotConfirmed() {
        val tracker = MediaCommandTracker(timeoutMillis = 2_000)
        tracker.begin(MediaCommand.PAUSE, 100, MediaCommandTracker.PLAYING, null)
        assertEquals(CommandStatus.SENT, tracker.checkTimeout(2_099))
        assertEquals(CommandStatus.UNKNOWN, tracker.checkTimeout(2_100))
        assertEquals(
            CommandStatus.UNKNOWN,
            tracker.observe(MediaCommandTracker.PAUSED, null, 2_101)
        )
    }

    @Test
    fun cannotReplacePendingCommandWithoutObservationOrTimeout() {
        val tracker = MediaCommandTracker()
        assertTrue(tracker.begin(MediaCommand.NEXT, 100, null, "track-a"))
        assertFalse(tracker.begin(MediaCommand.PREVIOUS, 101, null, "track-a"))
        assertEquals(
            CommandStatus.CONFIRMED,
            tracker.observe(null, "track-b", 200)
        )
    }

    @Test
    fun playPauseOnlyConfirmsAnObservedStateChange() {
        val tracker = MediaCommandTracker()
        tracker.begin(MediaCommand.PLAY_PAUSE, 100, MediaCommandTracker.PLAYING, null)
        assertEquals(
            CommandStatus.SENT,
            tracker.observe(MediaCommandTracker.PLAYING, null, 200)
        )
        assertEquals(
            CommandStatus.CONFIRMED,
            tracker.observe(MediaCommandTracker.PAUSED, null, 300)
        )
    }

    @Test
    fun resetClearsPendingCommand() {
        val tracker = MediaCommandTracker()
        tracker.begin(MediaCommand.NEXT, 100, null, "track-a")
        tracker.reset()
        assertEquals(CommandStatus.IDLE, tracker.observe(null, "track-b", 200))
    }

    @Test
    fun previousIsConfirmedWhenThePlayerRestartsTheSameTrack() {
        val tracker = MediaCommandTracker()
        tracker.begin(MediaCommand.PREVIOUS, 0, MediaCommandTracker.PLAYING, "track-a", 72_000)
        assertEquals(CommandStatus.SENT, tracker.observe(MediaCommandTracker.PLAYING, "track-a", 100, 72_000))
        assertEquals(CommandStatus.CONFIRMED, tracker.observe(MediaCommandTracker.PLAYING, "track-a", 200, 0))
    }

    @Test
    fun previousDoesNotConfirmNormalProgressNearStart() {
        val tracker = MediaCommandTracker()
        tracker.begin(MediaCommand.PREVIOUS, 0, 3, "a", 500)
        assertEquals(CommandStatus.SENT, tracker.observe(3, "a", 10, 500))
        assertEquals(CommandStatus.SENT, tracker.observe(3, "a", 100, 600))
        assertEquals(CommandStatus.CONFIRMED, tracker.observe(3, "b", 200, 0))
    }

    @Test
    fun seekRequiresFreshPositionNearTarget() {
        val seek = PendingSeek(60_000, 100)
        assertFalse(seek.matches(60_000, 99, 1f))
        assertFalse(seek.matches(8_000, 200, 1f))
        assertTrue(seek.matches(60_000, 200, 0f))
        assertTrue(seek.matches(61_500, 1600, 1f))
    }
}
