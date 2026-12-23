package app.osprey.desktop.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.osprey.controllers.ActionTab
import app.osprey.desktop.AppState
import app.osprey.navigation.HISTORY_LABEL
import app.osprey.navigation.MENU_LABEL
import app.osprey.navigation.SETTINGS_LABEL
import app.osprey.navigation.TRASH_LABEL
import app.osprey.settings.YEAR_LOCKED_MESSAGE
import app.osprey.settings.settingsLocked
import app.osprey.theme.OspreyButton
import app.osprey.theme.OspreyIconButton
import app.osprey.theme.OspreyIcons
import app.osprey.theme.OspreyOutlinedButton

/** The sidebar's scrollbar, shown beside the actions when they do not fit (#175). */
internal const val SIDEBAR_SCROLLBAR_TAG = "sidebar-scrollbar"

/**
 * Library path, year picker, the action list, then History, Settings and the Trash -- collapsible, like the POC's
 * burger sidebar. History, Settings and the Trash stay at the bottom whatever the height the job strip leaves; the
 * library, the year and the actions above them scroll, with a scrollbar, when they do not fit (#175).
 */
@Composable
fun Sidebar(state: AppState) {
    val width = if (state.sidebarCollapsed) 56.dp else 230.dp
    val hasLibrary = state.libraryPath != null
    Surface(modifier = Modifier.width(width).fillMaxHeight()) {
        Column(modifier = Modifier.fillMaxHeight().padding(vertical = 8.dp)) {
            SidebarHead(state)
            ScrollingWithBar(SIDEBAR_SCROLLBAR_TAG, modifier = Modifier.weight(1f)) {
                if (!state.sidebarCollapsed) {
                    LibraryBlock(state)
                    if (hasLibrary) YearBlock(state)
                }
                Spacer(Modifier.height(8.dp))
                if (hasLibrary) NavList(state)
            }
            ScreenButtons(state, hasLibrary)
        }
    }
}

@Composable
private fun SidebarHead(state: AppState) {
    Row(modifier = Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        OspreyIconButton(onClick = { state.sidebarCollapsed = !state.sidebarCollapsed }) {
            Icon(OspreyIcons.menu, contentDescription = MENU_LABEL)
        }
        if (!state.sidebarCollapsed) {
            Text("Osprey", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LibraryBlock(state: AppState) {
    Column(modifier = Modifier.padding(14.dp)) {
        Text(state.libraryPath?.toString().orEmpty(), style = MaterialTheme.typography.labelMedium)
    }
}

/**
 * History, Settings and the Trash: icons only, named for a screen reader and by a tooltip on hover (#175); the reader
 * hears the name alone, not the icon. One row under the actions, stacked when the sidebar is collapsed, since three
 * buttons do not fit its width. Each opens its screen, or returns to the actions when it is already open; History and
 * the Trash need a library (#159).
 */
@Composable
private fun ScreenButtons(state: AppState, hasLibrary: Boolean) {
    val toggleSettings = {
        state.showsTrash = false
        state.showsHistory = false
        state.settingsState.showing = !state.settingsState.showing
    }
    val buttons = @Composable {
        if (hasLibrary) ScreenButton(OspreyIcons.history, HISTORY_LABEL, state::toggleHistory)
        ScreenButton(OspreyIcons.settings, SETTINGS_LABEL, toggleSettings)
        if (hasLibrary) ScreenButton(OspreyIcons.trash, TRASH_LABEL, state::toggleTrash)
    }
    val modifier = Modifier.padding(horizontal = 10.dp)
    if (state.sidebarCollapsed) Column(modifier) { buttons() } else Row(modifier) { buttons() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScreenButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    TooltipArea(tooltip = { Tooltip(label) }) {
        OspreyIconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
            Icon(icon, contentDescription = null)
        }
    }
}

@Composable
private fun Tooltip(label: String) {
    Surface(tonalElevation = 4.dp, shape = MaterialTheme.shapes.small) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun YearBlock(state: AppState) {
    Column(modifier = Modifier.padding(14.dp)) {
        var expanded by remember { mutableStateOf(false) }
        val entries by state.jobs.entries.collectAsState()
        val locked = settingsLocked(entries)
        Text(
            if (locked) YEAR_LOCKED_MESSAGE else "Year",
            style = MaterialTheme.typography.labelMedium,
            color = if (locked) MaterialTheme.colorScheme.error else Color.Unspecified,
        )
        Spacer(Modifier.height(6.dp))
        Box {
            OspreyOutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), enabled = !locked) {
                Text(state.selectedYear ?: "--")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                state.years.forEach { year ->
                    DropdownMenuItem(
                        text = { Text(year) },
                        onClick = {
                            state.selectedYear = year
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun NavList(state: AppState) {
    ActionTab.entries.forEach { tab ->
        val selected = state.selectedTab == tab
        val colors = if (selected) {
            ButtonDefaults.buttonColors()
        } else {
            ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
        }
        OspreyButton(
            onClick = {
                state.showsTrash = false
                state.showsHistory = false
                state.selectedTab = tab
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            colors = colors,
        ) {
            Text(if (state.sidebarCollapsed) tab.label.take(1) else tab.label)
        }
    }
}
