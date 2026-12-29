package app.osprey.controllers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import app.osprey.text.Language
import app.osprey.text.Message
import app.osprey.text.Texts

/** The texts of the language chosen, for every screen below [ProvideTexts]; English where none provides them. */
val LocalTexts = staticCompositionLocalOf { Texts.load(Language.ENGLISH) }

/** The text under [key] in the language chosen, with [values] in its placeholders. */
@Composable
@ReadOnlyComposable
@Suppress("SpreadOperator") // At most a few values, and only while a screen is composed.
fun t(key: String, vararg values: Any): String = LocalTexts.current.render(Message.of(key, *values))

/** [message] written in the language chosen. */
@Composable
@ReadOnlyComposable
fun t(message: Message): String = LocalTexts.current.render(message)

/** [messages] written in the language chosen, one per line. */
@Composable
@ReadOnlyComposable
fun tLines(messages: List<Message>): String {
    val texts = LocalTexts.current
    return messages.joinToString("\n", transform = texts::render)
}

/** The count text under [key] for [n]: `key.one` or `key.many`, `{0}` being [n]. */
@Composable
@ReadOnlyComposable
@Suppress("SpreadOperator")
fun tCount(key: String, n: Long, vararg values: Any): String =
    LocalTexts.current.render(Message.counted(key, n, *values))

/** Provides the texts of [language] to [content], read once per language. */
@Composable
fun ProvideTexts(language: Language, content: @Composable () -> Unit) {
    val texts = remember(language) { Texts.load(language) }
    CompositionLocalProvider(LocalTexts provides texts, content = content)
}
