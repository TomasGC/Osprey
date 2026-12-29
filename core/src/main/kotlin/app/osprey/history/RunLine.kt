package app.osprey.history

import app.osprey.text.Message
import java.time.Instant

/** One line of a run file (#79): what happened to a run, in the order it happened. */
sealed interface RunLine {
    data class Header(val id: Long, val action: Message, val at: Instant, val origin: RunOrigin? = null) : RunLine

    data class Started(val at: Instant) : RunLine

    data class Logged(val line: Message) : RunLine

    data class Filed(val record: FileRecord) : RunLine

    data class Ended(val state: RunState, val summary: Message, val at: Instant) : RunLine
}
