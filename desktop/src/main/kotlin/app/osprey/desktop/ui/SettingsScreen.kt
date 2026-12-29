package app.osprey.desktop.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.controllers.t
import app.osprey.desktop.AppState
import app.osprey.desktop.SettingsState
import app.osprey.desktop.inputStart
import app.osprey.desktop.outputStart
import app.osprey.settings.InputFolderSetting
import app.osprey.settings.InputMode
import app.osprey.settings.SETTINGS_LOCKED_MESSAGE
import app.osprey.settings.settingsLocked
import app.osprey.theme.OspreyButton
import app.osprey.theme.OspreyIconButton
import app.osprey.theme.OspreyIcons
import app.osprey.theme.OspreyOutlinedButton
import app.osprey.theme.OspreySwitch
import app.osprey.theme.OspreyLanguagePicker
import app.osprey.theme.OspreyThemePicker
import java.nio.file.Path


/** Output media folder and the list of input media folders, each with its Move / Copy switch. */
@Composable
fun SettingsScreen(appState: AppState) {
    val state = appState.settingsState
    val entries by appState.jobs.entries.collectAsState()
    val locked = settingsLocked(entries)
    Column(modifier = Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("ui.settings"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            OspreyLanguagePicker(state.language, state::setLanguage)
        }
        Spacer(Modifier.height(16.dp))
        if (locked) {
            Text(t(SETTINGS_LOCKED_MESSAGE), color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(16.dp))
        }
        OutputBlock(state, locked, appState.folderPicker)
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        InputsBlock(state, locked, appState.folderPicker)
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

@Composable
private fun OutputBlock(state: SettingsState, locked: Boolean, pickFolder: (String, Path?) -> Path?) {
    Text(t("settings.output"), fontWeight = FontWeight.SemiBold)
    Text(
        t("settings.outputHelp"),
        style = MaterialTheme.typography.bodySmall,
    )
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(state.settings.output?.reference ?: t("settings.notSet"), modifier = Modifier.weight(1f))
        val outputTitle = t("settings.pickOutput")
        val change = { pickFolder(outputTitle, state.outputStart())?.let { state.chooseOutput(it) } }
        OspreyButton(onClick = { change() }, enabled = !locked) {
            Text(if (state.settings.isConfigured) t("ui.change") else t("ui.chooseFolder"))
        }
    }
}

@Composable
private fun InputsBlock(state: SettingsState, locked: Boolean, pickFolder: (String, Path?) -> Path?) {
    Text(t("settings.inputs"), fontWeight = FontWeight.SemiBold)
    Text(t("settings.inputsHelp"), style = MaterialTheme.typography.bodySmall)
    Spacer(Modifier.height(8.dp))
    if (state.settings.inputs.isEmpty()) {
        Text(t("settings.noneYet"), style = MaterialTheme.typography.bodySmall)
    }
    state.settings.inputs.forEach { InputRow(state, it, locked) }
    Spacer(Modifier.height(8.dp))
    val inputTitle = t("settings.pickInput")
    val add = { pickFolder(inputTitle, state.inputStart())?.let { state.addInput(it) } }
    OspreyOutlinedButton(onClick = { add() }, enabled = !locked) {
        Text(t("ui.addFolder"))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InputRow(state: SettingsState, input: InputFolderSetting, locked: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(input.folder.reference, modifier = Modifier.weight(1f))
        TooltipArea(
            tooltip = {
                Surface(shape = MaterialTheme.shapes.small, tonalElevation = 4.dp) {
                    Text(t("settings.modeHelp.desktop") + t("settings.modeHelp.skip"),
                        modifier = Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall)
                }
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (input.mode == InputMode.MOVE) t("ui.move") else t("ui.copy"))
                OspreySwitch(
                    checked = input.mode == InputMode.MOVE,
                    enabled = !locked,
                    onCheckedChange = { move ->
                        val mode = if (move) InputMode.MOVE else InputMode.COPY
                        state.setInputMode(input.folder.reference, mode)
                    },
                )
            }
        }
        OspreyIconButton(onClick = { state.removeInput(input.folder.reference) }, enabled = !locked) {
            Icon(OspreyIcons.close, contentDescription = t("ui.removeFolder"))
        }
    }
}
