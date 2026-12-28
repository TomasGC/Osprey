package app.osprey.media

import app.osprey.text.Message

/** A HEIC that cannot be turned, with the reason to tell the user. Thrown deep, answered once in [HeicTurn]. */
internal class HeicRefusal(val reason: Message) : RuntimeException(reason.toString())

internal fun refuseHeic(reason: Message): Nothing = throw HeicRefusal(reason)
