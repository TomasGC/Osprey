package app.osprey.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.osprey.settings.ThemeChoice

private const val APPEARANCE = "Appearance"
private const val APPEARANCE_HELP = "System follows the light or dark setting of your device."

/** The Appearance block of Settings on both platforms: one radio per [ThemeChoice], [selected] marked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OspreyThemePicker(selected: ThemeChoice, onSelect: (ThemeChoice) -> Unit) {
    Column {
        Text(APPEARANCE, fontWeight = FontWeight.SemiBold)
        Text(APPEARANCE_HELP, style = MaterialTheme.typography.bodySmall)
        FlowRow(
            modifier = Modifier.selectableGroup().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThemeChoice.entries.forEach { choice ->
                Row(
                    modifier = Modifier
                        .focusRing(OspreyShapes.chip)
                        .selectable(selected = choice == selected, role = Role.RadioButton) { onSelect(choice) }
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = choice == selected, onClick = null, modifier = Modifier.padding(8.dp))
                    Text(choice.label)
                }
            }
        }
    }
}
