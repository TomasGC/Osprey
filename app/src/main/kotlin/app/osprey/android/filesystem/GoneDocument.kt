package app.osprey.android.filesystem

import java.io.IOException

/**
 * What [action] returns. The storage provider refuses a document that is gone with an IllegalArgumentException: for a
 * caller it is a file that could not be read or changed, like any other (#192), so it is told as an [IOException].
 */
internal inline fun <T> goneAsIOException(action: () -> T): T = try {
    action()
} catch (e: IllegalArgumentException) {
    throw IOException(e.message, e)
}
