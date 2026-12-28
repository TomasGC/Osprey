package app.osprey.viewer

import app.osprey.text.Message

/** What saving a turn into a photo's file came to (#61). */
sealed interface TurnSaveResult {
    /** The file holds the turn now, or already did. */
    data object Saved : TurnSaveResult

    /** The file holds the turn, and there is something the user should know about it. */
    data class SavedWithNote(val note: Message) : TurnSaveResult

    /** The file was not touched, for a reason the user can be told. */
    data class Refused(val reason: Message) : TurnSaveResult

    /** The file system failed; whatever was written has been put back. */
    data class Failed(val reason: Message) : TurnSaveResult
}

/** What to tell the user after a save, or null when it worked. */
val TurnSaveResult.userMessage: Message?
    get() = when (this) {
        TurnSaveResult.Saved -> null
        is TurnSaveResult.SavedWithNote -> note
        is TurnSaveResult.Refused -> reason
        is TurnSaveResult.Failed -> Message.of("turn.couldNotSave", reason)
    }

/** Whether the turn is in the file, with a note or without one. */
val TurnSaveResult.isSaved: Boolean
    get() = this == TurnSaveResult.Saved || this is TurnSaveResult.SavedWithNote

/** Why a pending turn cannot be saved, or null when it can: a turned HEIC says so before the user presses. */
fun saveTurnHint(name: String, pendingTurns: Int): Message? =
    if (pendingTurns != 0 && !TurnSaver.canSave(name)) TurnSaver.UNSUPPORTED_FORMAT else null
