package app.osprey.text

/**
 * Something the apps tell the user, kept apart from the language it is written in so it can be saved and shown in
 * whichever language is chosen when it is read. A [Text] is words already written (an entry saved before messages
 * existed, a system error); a [Key] names a text of the language files and gives its values.
 */
sealed interface Message {

    data class Text(val text: String) : Message

    /** A number of bytes, written as a size in the units of the language. */
    data class Size(val bytes: Long) : Message

    /**
     * The text under [key], with [args] in its placeholders: text, whole numbers and other messages only, so a
     * message is plain data that compares and saves. [count], when set, picks the one or many form of [key].
     */
    data class Key(val key: String, val args: List<Any> = emptyList(), val count: Long? = null) : Message {
        init {
            args.forEach { require(it is String || it is Long || it is Message) { refusal(it) } }
        }
    }

    companion object {
        /** The message under [key] with [values]; whole numbers of any width are kept as `Long`. */
        fun of(key: String, vararg values: Any): Message = Key(key, normalised(values))

        /** The count message under [key]: its one or many form for [n], which is also its first value. */
        fun counted(key: String, n: Long, vararg values: Any): Message = Key(key, normalised(values), n)

        private fun normalised(values: Array<out Any>): List<Any> = values.map { if (it is Int) it.toLong() else it }

        private fun refusal(value: Any) =
            "A message value is text, a whole number or a message, not ${value::class.simpleName}"
    }
}
