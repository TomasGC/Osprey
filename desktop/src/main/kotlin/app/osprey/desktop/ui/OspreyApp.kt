package app.osprey.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.osprey.controllers.ActionTab
import app.osprey.controllers.ActionUiState
import app.osprey.controllers.SimpleActionController
import app.osprey.controllers.canRetry
import app.osprey.controllers.retry
import app.osprey.controllers.retryQuestion
import app.osprey.controllers.ProvideTexts
import app.osprey.controllers.t
import app.osprey.desktop.AppState
import app.osprey.filesystem.FileHandle
import app.osprey.jobs.JOB_STRIP_MAX_SHARE
import app.osprey.theme.OspreyTheme

/** App shell: collapsible sidebar + a content area switching between the five simple-action tabs. */
@Composable
fun OspreyApp(state: AppState) {
    ProvideTexts(state.settingsState.language) {
        OspreyTheme(state.settingsState.settings.theme) {
            Surface(modifier = Modifier.fillMaxSize()) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val stripMaxHeight = maxHeight * JOB_STRIP_MAX_SHARE
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            Sidebar(state)
                            Box(modifier = Modifier.fillMaxHeight()) {
                                OspreyContent(state)
                            }
                        }
                        JobStrip(state.jobs, stripMaxHeight)
                    }
                }
                ReorgReviewHost(state)
            }
        }
    }
}

/** The duplicates review dialog of Reorg (#91), over the whole window while it is open. */
@Composable
private fun ReorgReviewHost(state: AppState) {
    val root = state.libraryHandle() ?: return
    DuplicateReviewDialog(
        review = state.reorg.review,
        mediaMetadataReader = state.mediaMetadataReader,
        viewTurns = state.viewTurns,
        onContinue = { state.reorg.onContinue(root) },
        onCancel = { state.reorg.onCancel() },
    )
}

@Composable
private fun OspreyContent(state: AppState) {
    if (state.settingsState.showing || state.libraryPath == null) {
        SettingsScreen(state)
        return
    }
    val libraryDir = state.libraryHandle()
    if (state.showsTrash && libraryDir != null) {
        TrashScreen(state, libraryDir)
        return
    }
    if (state.showsHistory && libraryDir != null) {
        HistoryScreen(
                state.historyScreen,
                retry = RunRetry({ state.canRetry(it) }, { state.retryQuestion(it) }, { state.retry(it) }),
            )
        return
    }
    val rootAction = libraryDir?.let { rootActionFor(state, state.selectedTab, it) }
    if (rootAction != null) {
        ActionPane(rootAction.ui, rootAction.scan, rootAction.apply)
        return
    }
    YearContent(state)
}

/** The selected action on the selected year folder. */
@Composable
private fun YearContent(state: AppState) {
    val yearDir = state.yearHandle()
    if (yearDir == null) {
        Text(t("home.pickYear"))
        return
    }
    if (state.selectedTab == ActionTab.VISUAL) {
        VisualDupesScreen(state, yearDir)
        return
    }
    val controller = controllerFor(state, state.selectedTab)
    val year = state.selectedYear
    ActionPane(controller.state, { controller.onScan(yearDir, year) }, { controller.onApply(yearDir, year) })
}

/** A pane that runs on the library root: what it shows, how it scans and applies, and whether it can stop. */
private class RootAction(
    val ui: ActionUiState,
    val scan: () -> Unit,
    val apply: () -> Unit,
)

/** The tabs that run on the library root instead of the selected year folder. */
private fun rootActionFor(state: AppState, tab: ActionTab, root: FileHandle): RootAction? = when (tab) {
    ActionTab.REORG -> RootAction(
        state.reorg.state,
        { state.reorg.onScan(root) },
        { state.reorg.onApply(root) },
    )
    else -> null
}

private fun controllerFor(state: AppState, tab: ActionTab): SimpleActionController<*> = when (tab) {
    ActionTab.FLATTEN -> state.flatten
    ActionTab.REORG -> error("Reorg is handled separately above")
    ActionTab.RENAME -> state.rename
    ActionTab.DEDUPE -> state.dedupe
    ActionTab.DATES -> state.dates
    ActionTab.STANDARDIZE -> state.standardize
    ActionTab.VISUAL -> error("Visual Dupes is handled separately above")
}
