package app.osprey.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.android.AndroidAppState
import app.osprey.android.SettingsState
import app.osprey.android.folderSetting
import app.osprey.android.rememberFolderPicker
import app.osprey.controllers.t
import app.osprey.settings.FolderSetting
import app.osprey.settings.InputFolderSetting
import app.osprey.settings.InputMode
import app.osprey.settings.SETTINGS_LOCKED_MESSAGE
import app.osprey.settings.settingsLocked
import app.osprey.theme.OspreyButton
import app.osprey.theme.OspreyIconButton
import app.osprey.theme.OspreyIcons
import app.osprey.theme.OspreyOutlinedButton
import app.osprey.theme.OspreySwitch
import app.osprey.theme.OspreyTextButton
import app.osprey.theme.OspreyLanguagePicker
import app.osprey.theme.OspreyThemePicker

/**
 * Output media folder and the list of input media folders, each with its Move / Copy switch. Touch
 * has no hover, so the Copy explanation sits behind an info button instead of a tooltip. Fills the
 * theme background itself: it is the first screen of a fresh install, before any Scaffold exists.
 */
@Composable
fun SettingsScreen(appState: AndroidAppState) {
    val state = appState.settingsState
    val context = LocalContext.current
    val pickOutput = rememberFolderPicker { state.chooseOutput(folderSetting(context, it)) }
    val pickInput = rememberFolderPicker { state.addInput(folderSetting(context, it)) }
    var showHelp by remember { mutableStateOf(false) }
    val entries by appState.jobs.entries.collectAsState()
    val locked = settingsLocked(entries)

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                OspreyLanguagePicker(state.language, state::setLanguage)
            }
            Spacer(Modifier.height(8.dp))
            if (locked) {
                Text(t(SETTINGS_LOCKED_MESSAGE), color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(16.dp))
            }
            OutputBlock(state, locked, pickOutput)
            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))
            InputsBlock(state, locked, pickInput) { showHelp = true }
            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))
            OspreyThemePicker(state.settings.theme, state::setTheme)
            state.message?.let {
                Spacer(Modifier.height(12.dp))
                Text(t(it), color = MaterialTheme.colorScheme.error)
            }
            if (state.settings.isConfigured) {
                Spacer(Modifier.height(24.dp))
                OspreyButton(onClick = { state.close() }) { Text(t("ui.done")) }
            }
        }
    }
    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(t("settings.modeTitle")) },
            text = { Text(t("settings.modeHelp.android") + t("settings.modeHelp.skip")) },
            confirmButton = { OspreyTextButton(onClick = { showHelp = false }) { Text(t("ui.ok")) } },
        )
    }
}

@Composable
private fun OutputBlock(state: SettingsState, locked: Boolean, pickOutput: () -> Unit) {
    Text(t("settings.output"), fontWeight = FontWeight.SemiBold)
    Text(
        t("settings.outputHelp"),
        style = MaterialTheme.typography.bodySmall,
    )
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FolderLabel(state.settings.output, Modifier.weight(1f))
        OspreyButton(onClick = pickOutput, enabled = !locked) {
            Text(if (state.settings.isConfigured) t("ui.change") else t("ui.chooseFolder"))
        }
    }
}

@Composable
private fun InputsBlock(state: SettingsState, locked: Boolean, pickInput: () -> Unit, onHelp: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(t("settings.inputs"), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        OspreyIconButton(onClick = onHelp) { Icon(OspreyIcons.info, contentDescription = t("ui.help")) }
    }
    Text(t("settings.inputsHelp"), style = MaterialTheme.typography.bodySmall)
    Spacer(Modifier.height(8.dp))
    if (state.settings.inputs.isEmpty()) {
        Text(t("settings.noneYet"), style = MaterialTheme.typography.bodySmall)
    }
    state.settings.inputs.forEach { InputRow(state, it, locked) }
    Spacer(Modifier.height(8.dp))
    OspreyOutlinedButton(onClick = pickInput, enabled = !locked) { Text(t("ui.addFolder")) }
}

@Composable
private fun InputRow(state: SettingsState, input: InputFolderSetting, locked: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FolderLabel(input.folder, Modifier.weight(1f))
        Text(if (input.mode == InputMode.MOVE) t("ui.move") else t("ui.copy"))
        OspreySwitch(
            checked = input.mode == InputMode.MOVE,
            enabled = !locked,
            onCheckedChange = { move ->
                val mode = if (move) InputMode.MOVE else InputMode.COPY
                state.setInputMode(input.folder.reference, mode)
            },
        )
        OspreyIconButton(onClick = { state.removeInput(input.folder.reference) }, enabled = !locked) {
            Icon(OspreyIcons.close, contentDescription = t("ui.removeFolder"))
        }
    }
}

/** A folder's name with where it sits underneath: a tree Uri is not readable on its own. */
@Composable
private fun FolderLabel(folder: FolderSetting?, modifier: Modifier) {
    Column(modifier) {
        if (folder == null) {
            Text(t("settings.notSet"))
            return@Column
        }
        Text(folder.displayName)
        val path = folder.location.segments.joinToString("/")
        Text(
            "${folder.location.volume}:/$path",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
