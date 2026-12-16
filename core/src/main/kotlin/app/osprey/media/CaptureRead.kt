package app.osprey.media

/** What reading the capture date stored inside a file gave (#194). */
sealed interface CaptureRead {
    /** The file was read; [date] is null when it holds none. */
    data class Read(val date: MediaDate?) : CaptureRead

    /** The reading failed, so whether the file holds a date is unknown. */
    data object Failed : CaptureRead

    /** [tool], which the reading needs, cannot be found. */
    data class ToolMissing(val tool: String) : CaptureRead
}
