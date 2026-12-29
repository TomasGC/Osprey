package app.osprey.history

import app.osprey.text.Message
import java.time.Instant

/** One run as the History screen shows it: a snapshot, never changed in place. */
data class RunRecord(
    val id: Long,
    val action: Message,
    val state: RunState,
    val queuedAt: Instant,
    val startedAt: Instant? = null,
    val endedAt: Instant? = null,
    val summary: Message = Message.Text(""),
    val log: List<Message> = emptyList(),
    val files: List<FileRecord> = emptyList(),
    val origin: RunOrigin? = null,
)
