package app.osprey.desktop.ui

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import java.awt.Dimension
import java.awt.Window

/**
 * The size the window opens at, title bar included: Compose Desktop's own default, named so the tests check the
 * sidebar and the job strip in the window a person really gets (#175).
 */
val DEFAULT_WINDOW_SIZE = DpSize(800.dp, 600.dp)

/**
 * The smallest the window can be made (#178): the size it opens at, which the sidebar and a full job strip are tested
 * in. Much smaller, History, Settings and the Trash are cut off.
 */
val MINIMUM_WINDOW_SIZE = DEFAULT_WINDOW_SIZE

/** Stops [this] window from being made smaller than [MINIMUM_WINDOW_SIZE]. AWT counts in dp. */
fun Window.limitToMinimumSize() {
    minimumSize = Dimension(MINIMUM_WINDOW_SIZE.width.value.toInt(), MINIMUM_WINDOW_SIZE.height.value.toInt())
}
