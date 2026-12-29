package app.osprey.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.osprey.desktop.testing.TimedTest
import app.osprey.text.ENGLISH
import app.osprey.text.Language
import org.junit.Assert.assertThrows
import org.junit.Test

/** The checks of [TranslatedScreensTest] must fail on what they look for, or a green run proves nothing. */
@OptIn(ExperimentalTestApi::class)
class LanguageAssertionsTest : TimedTest() {

    @Test
    fun `a text cut with an ellipsis is found`() = runComposeUiTest {
        setContent {
            Box(Modifier.width(40.dp)) {
                Text("A sentence far too long for this box", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        assertThrows(AssertionError::class.java) { assertNoTextIsCut("narrow") }
    }

    @Test
    fun `a text that fits is not cut`() = runComposeUiTest {
        setContent { Box(Modifier.width(400.dp)) { Text("A sentence that fits this box") } }

        assertNoTextIsCut("fits")
    }

    @Test
    fun `an English text shown in French is found`() = runComposeUiTest {
        setContent { Text(ENGLISH.get("settings.output")) }

        assertThrows(AssertionError::class.java) { assertNothingLeftInEnglish("untranslated", Language.FRENCH) }
        assertNothingLeftInEnglish("english", Language.ENGLISH)
    }
}
