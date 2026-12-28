package app.osprey.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.osprey.controllers.t
import app.osprey.text.Language

private val FLAG_PADDING = 4.dp
private val FLAG_GAP = 12.dp

/** The flag of [language]. */
fun flagOf(language: Language): ImageVector = when (language) {
    Language.ENGLISH -> OspreyFlags.english
    Language.FRENCH -> OspreyFlags.french
}

/**
 * The language switch of Settings on both platforms: the flag of the [selected] language, which opens a menu of every
 * language with its flag and its name in that language. Changing it changes every text at once.
 */
@Composable
fun OspreyLanguagePicker(selected: Language, onSelect: (Language) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val name = t("language.${selected.name.lowercase()}")
    Box(modifier = modifier) {
        Image(
            imageVector = flagOf(selected),
            contentDescription = null,
            modifier = Modifier
                .focusRing(OspreyShapes.chip)
                .selectable(selected = false, role = Role.DropdownList) { open = true }
                .semantics { contentDescription = name }
                .padding(FLAG_PADDING),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Language.entries.forEach { language ->
                val label = t("language.${language.name.lowercase()}")
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FLAG_GAP),
                        ) {
                            Image(flagOf(language), contentDescription = null)
                            Text(label)
                        }
                    },
                    onClick = {
                        open = false
                        onSelect(language)
                    },
                    modifier = Modifier.semantics { contentDescription = label },
                )
            }
        }
    }
}
