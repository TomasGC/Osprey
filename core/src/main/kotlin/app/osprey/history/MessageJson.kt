package app.osprey.history

import app.osprey.text.Message

private const val KEY = "key"
private const val COUNT = "count"
private const val ARGS = "args"
private const val BYTES = "bytes"

/**
 * A [Message] as the run files hold it. Plain text is a JSON string, exactly as a sentence was saved before messages
 * existed, so every old line still reads; a message with a key is an object.
 */
internal object MessageJson {

    /** The JSON value of [message]: a string for plain text, an object for a key with its values. */
    fun encode(message: Message): Any = when (message) {
        is Message.Text -> message.text
        is Message.Size -> linkedMapOf<String, Any>(BYTES to message.bytes)
        is Message.Key -> linkedMapOf<String, Any>(KEY to message.key).also { fields ->
            message.count?.let { fields[COUNT] = it }
            if (message.args.isNotEmpty()) fields[ARGS] = message.args.map(::encodeValue)
        }
    }

    private fun encodeValue(value: Any): Any = if (value is Message) encode(value) else value

    /** The message [value] stands for, or null when it is not one. */
    fun decode(value: Any?): Message? = when (value) {
        is String -> Message.Text(value)
        is Map<*, *> -> (value[BYTES] as? Long)?.let { Message.Size(it) } ?: key(value)
        else -> null
    }

    private fun key(fields: Map<*, *>): Message? {
        val key = fields[KEY] as? String
        val count = fields[COUNT]
        val args = fields[ARGS] ?: emptyList<Any>()
        if (key == null || args !is List<*> || !isCount(count)) return null
        val values = args.map(::decodeValue)
        return if (values.any { it == null }) null else Message.Key(key, values.filterNotNull(), count as Long?)
    }

    private fun isCount(count: Any?): Boolean = count == null || count is Long

    private fun decodeValue(value: Any?): Any? = when (value) {
        is String, is Long -> value
        is Map<*, *> -> decode(value)
        else -> null
    }
}
