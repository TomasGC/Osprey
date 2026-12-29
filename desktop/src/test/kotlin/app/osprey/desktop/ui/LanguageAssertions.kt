package app.osprey.desktop.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntSize
import app.osprey.text.Language
import app.osprey.text.Texts
import org.junit.Assert.assertEquals

/** A text on screen: what it says, how it was laid out, and the pixels its node was really given. */
private class Shown(val text: String, val layout: TextLayoutResult?, val given: IntSize)

/** Every text on screen, merged or not. */
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.texts(): List<Shown> =
    onAllNodes(SemanticsMatcher("has text") { it.config.contains(SemanticsProperties.Text) }, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .map { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            Shown(node.config[SemanticsProperties.Text].joinToString("") { it.text }, layouts.firstOrNull(), node.size)
        }

/**
 * A text is cut when it ends in an ellipsis, drops lines past its limit, or was given at least half a line less
 * height than its lines need. Its width is not tested: a one-line text always measures a fraction wider than the
 * pixels it is given.
 */
private fun Shown.isCut(): Boolean = layout != null && (
    layout.multiParagraph.didExceedMaxLines ||
        (0 until layout.lineCount).any { layout.isLineEllipsized(it) } ||
        layout.multiParagraph.height - given.height > layout.multiParagraph.height / layout.lineCount / 2
    )

/** Fails when a text on screen is cut off (a longer language wraps, then clips). */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertNoTextIsCut(screen: String) {
    val cut = texts().filter { it.isCut() }.map { it.text }
    assertEquals("$screen: texts cut off", emptyList<String>(), cut)
}

/**
 * Fails when a text on screen is an English text that [language] writes differently: a literal, or a fallback that
 * was never translated. Does nothing for English.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertNothingLeftInEnglish(screen: String, language: Language) {
    if (language == Language.ENGLISH) return
    val english = Texts.load(Language.ENGLISH).entries
    val other = Texts.load(language).entries
    val onlyEnglish = english.filter { (key, value) -> other[key] != value && value.length > MIN_LENGTH }.values.toSet()
    val shown = texts().map { it.text }
    assertEquals("$screen: English left in ${language.tag}", emptyList<String>(), shown.filter { it in onlyEnglish })
}

private const val MIN_LENGTH = 3

/** Fails when a text on screen is a message printed as code (`Key(key=...)`) instead of written in a language. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertNoRawMessage(screen: String) {
    val raw = texts().map { it.text }.filter { RAW_MESSAGE.any(it::contains) }
    assertEquals("$screen: messages shown raw", emptyList<String>(), raw)
}

private val RAW_MESSAGE = listOf("Key(key=", "Text(text=", "Size(bytes=")

