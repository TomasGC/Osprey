package app.osprey.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.android.AndroidAppState
import app.osprey.controllers.ActionTab
import app.osprey.controllers.ActionUiState
import app.osprey.controllers.SimpleActionController
import app.osprey.controllers.canRetry
import app.osprey.controllers.retry
import app.osprey.controllers.retryQuestion
import app.osprey.filesystem.FileHandle
import app.osprey.jobs.JOB_STRIP_MAX_SHARE
import app.osprey.navigation.HISTORY_LABEL
import app.osprey.navigation.MENU_LABEL
import app.osprey.navigation.SETTINGS_LABEL
import app.osprey.navigation.TRASH_LABEL
import app.osprey.theme.OspreyIconButton
import app.osprey.theme.OspreyIcons
import app.osprey.theme.OspreyTheme
import kotlinx.coroutines.launch

private const val DATES_LIMITATION =
    "Android can't write file timestamps (storage scoping, confirmed in #13). " +
        "Scan still shows what would be fixed -- Apply can't change anything here."

/** App shell: a drawer (library/year picker + the six action screens) behind a top app bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OspreyApp(state: AndroidAppState) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    OspreyTheme(state.settingsState.settings.theme) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet {
                    DrawerContent(
                        state = state,
                        onOpenSettings = {
                            state.showsTrash = false
                            state.showsHistory = false
                            state.settingsState.showing = true
                            scope.launch { drawerState.close() }
                        },
                        onOpenTrash = {
                            state.toggleTrash()
                            scope.launch { drawerState.close() }
                        },
                        onOpenHistory = {
                            state.toggleHistory()
                            scope.launch { drawerState.close() }
                        },
                        onTabSelected = { tab ->
                            state.selectedTab = tab
                            state.showsTrash = false
                            state.showsHistory = false
                            state.settingsState.showing = false
                            scope.launch { drawerState.close() }
                        },
                    )
                }
            },
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        modifier = Modifier.semantics {
                            isTraversalGroup = true
                            traversalIndex = TOP_BAR_TRAVERSAL_INDEX
                        },
                        title = { Text(screenTitle(state)) },
                        navigationIcon = {
                            OspreyIconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(OspreyIcons.menu, contentDescription = MENU_LABEL)
                            }
                        },
                    )
                },
            ) { padding ->
                ContentWithStrip(state, padding)
            }
            PreviewHost(state)
            ReorgReviewHost(state)
        }
        CloseDrawerOnBack(drawerState, scope)
    }
}

/** Read before the screen: the bar is composed after its content, so it would come last without this. */
private const val TOP_BAR_TRAVERSAL_INDEX = -1f

/** The screen, with the job strip under it, never taller than its share of the room (#175). */
@Composable
private fun ContentWithStrip(state: AndroidAppState, padding: PaddingValues) {
    BoxWithConstraints(modifier = Modifier.padding(padding)) {
        val stripMaxHeight = maxHeight * JOB_STRIP_MAX_SHARE
        Column {
            Box(modifier = Modifier.weight(1f)) {
                OspreyContent(state)
            }
            JobStrip(state.jobs, stripMaxHeight)
        }
    }
}

@Composable
private fun OspreyContent(state: AndroidAppState) {
    if (state.showsSettings) {
        SettingsScreen(state)
        return
    }
    val libraryRoot = state.libraryRoot ?: return
    when {
        state.showsTrash -> TrashScreen(state, libraryRoot)
        state.showsHistory -> HistoryScreen(
            state.historyScreen,
            retry = RunRetry({ state.canRetry(it) }, { state.retryQuestion(it) }, { state.retry(it) }),
        )
        else -> ActionContent(state, libraryRoot)
    }
}

/** The selected action: on the library root when it runs there, else on the selected year. */
@Composable
private fun ActionContent(state: AndroidAppState, libraryRoot: FileHandle) {
    val rootAction = rootActionFor(state, state.selectedTab, libraryRoot)
    if (rootAction != null) {
        ActionPane(rootAction.ui, rootAction.scan, rootAction.apply)
    } else {
        YearContent(state)
    }
}

/** The selected action on the selected year folder. */
@Composable
private fun YearContent(state: AndroidAppState) {
    val yearDir = state.yearHandle()
    if (yearDir == null) {
        Text("Pick a year from the menu to get started.", modifier = Modifier.padding(24.dp))
        return
    }
    when (state.selectedTab) {
        ActionTab.VISUAL -> VisualDupesScreen(state, yearDir)
        ActionTab.DATES -> ActionPane(
            state.dates.state,
            { state.dates.onScan(yearDir, state.selectedYear) },
            { state.dates.onApply(yearDir, state.selectedYear) },
            applyBlockedReason = DATES_LIMITATION,
        )
        else -> {
            val controller = controllerFor(state, state.selectedTab)
            val year = state.selectedYear
            ActionPane(controller.state, { controller.onScan(yearDir, year) }, { controller.onApply(yearDir, year) })
        }
    }
}

/** A pane that runs on the library root: what it shows, how it scans and applies, and whether it can stop. */
private class RootAction(
    val ui: ActionUiState,
    val scan: () -> Unit,
    val apply: () -> Unit,
)

/** The tabs that run on the library root instead of the selected year folder. */
private fun rootActionFor(state: AndroidAppState, tab: ActionTab, root: FileHandle): RootAction? = when (tab) {
    ActionTab.REORG -> RootAction(
        state.reorg.state,
        { state.reorg.onScan(root) },
        { state.reorg.onApply(root) },
    )
    else -> null
}

private fun controllerFor(state: AndroidAppState, tab: ActionTab): SimpleActionController<*> = when (tab) {
    ActionTab.FLATTEN -> state.flatten
    ActionTab.REORG -> error("Reorg is handled separately above")
    ActionTab.RENAME -> state.rename
    ActionTab.DEDUPE -> state.dedupe
    ActionTab.STANDARDIZE -> state.standardize
    ActionTab.DATES -> error("Dates is handled separately above")
    ActionTab.VISUAL -> error("Visual Dupes is handled separately above")
}

private fun screenTitle(state: AndroidAppState): String = when {
    state.showsSettings -> SETTINGS_LABEL
    state.showsTrash -> TRASH_LABEL
    state.showsHistory -> HISTORY_LABEL
    else -> state.selectedTab.label
}

