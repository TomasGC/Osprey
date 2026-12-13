package app.osprey.android.media

import java.io.IOException

/**
 * What [read] returns, or null when the file cannot be read: a photo removed or moved while it is being read has no
 * picture and no date (#178). The storage provider refuses a document that is gone with an IllegalArgumentException,
 * and opening it fails with an IOException.
 */
@Suppress("SwallowedException")
internal fun <T> nullIfUnreadable(read: () -> T?): T? = try {
    read()
} catch (e: IOException) {
    null
} catch (e: IllegalArgumentException) {
    null
}
