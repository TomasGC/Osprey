package app.osprey.desktop.media

import org.json.JSONException
import org.json.JSONObject

/**
 * How many pixels the picture of [probe] (ffprobe's JSON) has: its tile grid's, else its largest stream's; null when
 * it cannot be told.
 */
@Suppress("SwallowedException") // text that is not ffprobe's JSON says nothing about the size
fun heicPixels(probe: String?): Long? = try {
    probe?.let { json -> parseHeicGrid(json)?.let { it.width.toLong() * it.height } ?: largestStream(JSONObject(json)) }
} catch (ignored: JSONException) {
    null
}

private fun largestStream(root: JSONObject): Long? {
    val streams = root.optJSONArray("streams") ?: return null
    return (0 until streams.length())
        .map { streams.getJSONObject(it) }
        .maxOfOrNull { it.optLong("width") * it.optLong("height") }
        ?.takeIf { it > 0 }
}
