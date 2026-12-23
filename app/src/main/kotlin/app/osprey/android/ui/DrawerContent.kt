package app.osprey.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.osprey.android.AndroidAppState
import app.osprey.android.filesystem.AndroidFileHandle
import app.osprey.controllers.ActionTab
import app.osprey.filesystem.FileHandle
import app.osprey.navigation.HISTORY_LABEL
import app.osprey.navigation.SETTINGS_LABEL
import app.osprey.navigation.TRASH_LABEL
import app.osprey.settings.YEAR_LOCKED_MESSAGE
import app.osprey.settings.settingsLocked
import app.osprey.theme.OspreyIcons
import app.osprey.theme.OspreyOutlinedButton

/**
 * The menu behind the top bar's menu button: library, year, the actions, then History, Settings and the Trash on one
 * row.
 */
@Composable
fun DrawerContent(
    state: AndroidAppState,
    onOpenSettings: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenHistory: () -> Unit,
    onTabSelected: (ActionTab) -> Unit,
) {
    val hasLibrary = state.libraryRoot != null
    Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Osprey", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        Text(libraryLabel(state.libraryRoot), style = MaterialTheme.typography.bodySmall)
        if (state.years.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            YearPicker(state)
        }
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))
        if (hasLibrary) {
            ActionTab.entries.forEach { tab ->
                NavigationDrawerItem(
                    label = { Text(tab.label) },
                    selected = state.selectedTab == tab && !state.showsSettings && !state.showsTrash &&
                        !state.showsHistory,
                    onClick = { onTabSelected(tab) },
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
            HorizontalDivider()
        }
        Row {
            if (hasLibrary) {
                val selected = state.showsHistory && !state.showsSettings
                ScreenItem(OspreyIcons.history, HISTORY_LABEL, selected, onOpenHistory)
            }
            ScreenItem(OspreyIcons.settings, SETTINGS_LABEL, state.showsSettings, onOpenSettings)
            if (hasLibrary) {
                ScreenItem(OspreyIcons.trash, TRASH_LABEL, state.showsTrash && !state.showsSettings, onOpenTrash)
            }
        }
    }
}

/**
 * History, Settings or the Trash: an icon only, one row with the others, named for a screen reader (#175), which
 * hears the name alone, not the icon.
 */
@Composable
private fun RowScope.ScreenItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null)
            }
        },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.weight(1f).padding(vertical = 2.dp).semantics { contentDescription = label },
    )
}

@Composable
private fun YearPicker(state: AndroidAppState) {
    var expanded by remember { mutableStateOf(false) }
    val entries by state.jobs.entries.collectAsState()
    val locked = settingsLocked(entries)
    Column {
        Text(
            if (locked) YEAR_LOCKED_MESSAGE else "Year",
            style = MaterialTheme.typography.bodySmall,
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

private fun libraryLabel(root: FileHandle?): String =
    (root as? AndroidFileHandle)?.documentFile?.name?.let { "Library: $it" } ?: "No library selected"
