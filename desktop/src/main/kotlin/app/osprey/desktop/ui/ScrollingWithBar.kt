package app.osprey.desktop.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

private const val SCROLLBAR_ALPHA = 0.35f
private const val SCROLLBAR_HOVER_ALPHA = 0.6f

/**
 * [content] in a column that scrolls when it is taller than the room [modifier] leaves it, with a scrollbar on its
 * right edge, tagged [scrollbarTag], only while there is something to scroll (#175). [contentModifier] and
 * [arrangement] apply to the column, inside the scrolling part.
 */
@Composable
fun ScrollingWithBar(
    scrollbarTag: String,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    arrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    Box(modifier = modifier) {
        Column(modifier = Modifier.verticalScroll(scroll).then(contentModifier), verticalArrangement = arrangement) {
            content()
        }
        if (overflows(scroll)) {
            Box(modifier = Modifier.matchParentSize()) {
                VerticalScrollbar(
                    adapter = rememberScrollbarAdapter(scroll),
                    style = themedScrollbarStyle(),
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().testTag(scrollbarTag),
                )
            }
        }
    }
}

/**
 * The default style draws in black at low opacity, which all but vanishes on the app's dark theme: the thumb is drawn
 * in the theme's text colour instead, fainter until the pointer is over it.
 */
@Composable
private fun themedScrollbarStyle(): ScrollbarStyle {
    val onSurface = MaterialTheme.colorScheme.onSurface
    return defaultScrollbarStyle().copy(
        unhoverColor = onSurface.copy(alpha = SCROLLBAR_ALPHA),
        hoverColor = onSurface.copy(alpha = SCROLLBAR_HOVER_ALPHA),
    )
}

/** Whether the column is taller than its room; the limit is [Int.MAX_VALUE] until the column has been measured. */
private fun overflows(scroll: ScrollState): Boolean = scroll.maxValue in 1 until Int.MAX_VALUE
