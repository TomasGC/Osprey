package app.osprey.desktop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.desktop.ActionTab
import app.osprey.desktop.AppState
import app.osprey.settings.YEAR_LOCKED_MESSAGE
import app.osprey.settings.settingsLocked

/** Library path, year picker, the action list and the Settings cog -- collapsible, like the POC's burger sidebar. */
@Composable
fun Sidebar(state: AppState) {
    val width = if (state.sidebarCollapsed) 56.dp else 230.dp
    val hasLibrary = state.libraryPath != null
    Surface(modifier = Modifier.width(width).fillMaxHeight()) {
        Column(modifier = Modifier.fillMaxHeight().padding(vertical = 8.dp)) {
            SidebarHead(state)
            if (!state.sidebarCollapsed) {
                LibraryBlock(state)
                if (hasLibrary) YearBlock(state)
            }
            Spacer(Modifier.height(8.dp))
            if (hasLibrary) NavList(state)
            Spacer(Modifier.weight(1f))
            if (hasLibrary) HistoryButton(state)
            SettingsButton(state, showTrash = hasLibrary)
        }
    }
}

@Composable
private fun SidebarHead(state: AppState) {
    Row(modifier = Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { state.sidebarCollapsed = !state.sidebarCollapsed }) {
            Text("☰")
        }
        if (!state.sidebarCollapsed) {
            Text("Osprey", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LibraryBlock(state: AppState) {
    Column(modifier = Modifier.padding(14.dp)) {
        Text(state.libraryPath?.toString().orEmpty(), fontSize = 11.sp)
    }
}

/** The clock: opens the History screen (#79), or returns to the actions when it is already open. */
@Composable
private fun HistoryButton(state: AppState) {
    Row(modifier = Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = state::toggleHistory) {
            Text("🕘")
        }
        if (!state.sidebarCollapsed) {
            Text("History", modifier = Modifier.clickable(onClick = state::toggleHistory))
        }
    }
}

/** The cog: opens the Settings screen, or returns to the actions when it is already open. */
@Composable
private fun SettingsButton(state: AppState, showTrash: Boolean) {
    val toggleSettings = {
        state.showsTrash = false
        state.showsHistory = false
        state.settingsState.showing = !state.settingsState.showing
    }
    Row(modifier = Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = toggleSettings) {
            Text("⚙")
        }
        if (!state.sidebarCollapsed) {
            Text("Settings", modifier = Modifier.clickable(onClick = toggleSettings))
            Spacer(Modifier.weight(1f))
        }
        if (showTrash) {
            IconButton(onClick = state::toggleTrash) {
                Text("🗑")
            }
        }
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
            fontSize = 11.sp,
            color = if (locked) MaterialTheme.colorScheme.error else Color.Unspecified,
        )
        Spacer(Modifier.height(6.dp))
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), enabled = !locked) {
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
        Button(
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
