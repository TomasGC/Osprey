package app.osprey.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.osprey.controllers.t
import app.osprey.text.Language

private val FLAG_PADDING = 4.dp
private val SELECTED_BORDER = 2.dp

/**
 * The language switch of Settings on both platforms: one flag per [Language], no text, the [selected] one ringed.
 * Each flag is named for a screen reader in its own language, and changing it changes every text at once.
 */
@Composable
fun OspreyLanguagePicker(selected: Language, onSelect: (Language) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Language.entries.forEach { language ->
            val name = t("language.${language.name.lowercase()}")
            val ring = if (language == selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline
            Image(
                imageVector = if (language == Language.ENGLISH) OspreyFlags.english else OspreyFlags.french,
                contentDescription = null,
                modifier = Modifier
                    .focusRing(OspreyShapes.chip)
                    .border(SELECTED_BORDER, ring, OspreyShapes.chip)
                    .selectable(selected = language == selected, role = Role.RadioButton) { onSelect(language) }
                    .semantics { contentDescription = name }
                    .padding(FLAG_PADDING),
            )
        }
    }
}
