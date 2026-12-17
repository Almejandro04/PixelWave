package ec.pixelwave.spike.media

enum class MediaCommand {
    PLAY,
    PAUSE,
    PLAY_PAUSE,
    NEXT,
    PREVIOUS
}

enum class CommandStatus {
    IDLE,
    SENT,
    CONFIRMED,
    UNKNOWN
}

class MediaCommandTracker(private val timeoutMillis: Long = 2_000L) {
    var status: CommandStatus = CommandStatus.IDLE
        private set
    var command: MediaCommand? = null
        private set
    private var startingPosition: Long? = null
    private var sentAt = 0L
    private var startingPlayback: Int? = null
    private var startingMetadata: String? = null

    fun begin(
        command: MediaCommand,
        timestampMillis: Long,
        playbackState: Int?,
        metadataKey: String?,
        positionMillis: Long? = null
    ): Boolean {
        if (status == CommandStatus.SENT) return false
        this.command = command
        sentAt = timestampMillis
        startingPlayback = playbackState
        startingMetadata = metadataKey
        startingPosition = positionMillis
        status = CommandStatus.SENT
        return true
    }

    fun observe(
        playbackState: Int?,
        metadataKey: String?,
        timestampMillis: Long,
        positionMillis: Long? = null
    ): CommandStatus {
        checkTimeout(timestampMillis)
        if (status != CommandStatus.SENT) return status
        val currentCommand = command ?: return status
        val changedAndExpected = when (currentCommand) {
            MediaCommand.PLAY -> playbackState == PLAYING && startingPlayback != PLAYING
            MediaCommand.PAUSE -> playbackState == PAUSED && startingPlayback != PAUSED
            MediaCommand.PLAY_PAUSE ->
                (playbackState == PLAYING || playbackState == PAUSED) &&
                    playbackState != startingPlayback
            MediaCommand.NEXT -> metadataKey != null && metadataKey != startingMetadata
            // Most players restart the current track before going to the one before it.
            MediaCommand.PREVIOUS -> metadataKey != null &&
                (metadataKey != startingMetadata || (positionMillis != null &&
                    positionMillis in 0L..RESTART_WINDOW_MILLIS &&
                    positionMillis < (startingPosition ?: -1L)))
        }
        if (changedAndExpected) {
            status = CommandStatus.CONFIRMED
        }
        return status
    }

    fun checkTimeout(timestampMillis: Long): CommandStatus {
        if (status == CommandStatus.SENT && timestampMillis - sentAt >= timeoutMillis) {
            status = CommandStatus.UNKNOWN
        }
        return status
    }

    fun reset() {
        status = CommandStatus.IDLE
        command = null
        startingPlayback = null
        startingMetadata = null
        startingPosition = null
        sentAt = 0L
    }

    companion object {
        const val PLAYING = 3
        const val PAUSED = 2
        private const val RESTART_WINDOW_MILLIS = 1_500L
    }
}
