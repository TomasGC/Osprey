package app.osprey.media

import app.osprey.text.Message

/** A PNG that cannot be turned, with the reason to tell the user. Thrown deep, answered once in [PngTurn]. */
internal class PngRefusal(val reason: Message) : RuntimeException(reason.toString())

internal fun refuse(reason: Message): Nothing = throw PngRefusal(reason)
