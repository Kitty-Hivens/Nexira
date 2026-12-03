package dev.hivens.pack.page.settings

import dev.hivens.pack.page.PackPageModule
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.core.data.PackInstance
import dev.hivens.pack.ui.kit.sourceName
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.nx.NxSettingBlock
import dev.hivens.ui.nx.NxSettingGroup
import dev.hivens.ui.nx.NxSettingRow
import dev.hivens.ui.theme.NxInk

/**
 * General identity: the editable name and free-text notes, plus read-only
 * provenance (where the pack came from, what it runs on, its id). Name and notes
 * commit on change straight onto the instance -- the repository replaces by id.
 */
@Composable
internal fun PackGeneralSection(pack: PackInstance, save: (PackEdit) -> Unit) {
    val s = strings(PackPageModule.ID)

    NxSettingGroup(s.text("packSettingsIdentity")) {
        NxSettingBlock {
            FieldLabel(s.text("packSettingsName"))
            NxField(
                value = pack.displayName,
                onValueChange = { if (it != pack.displayName) save { p -> p.copy(displayName = it) } },
                placeholder = s.text("packSettingsNamePlaceholder"),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        NxSettingBlock {
            FieldLabel(s.text("packSettingsNotes"))
            NxField(
                value = pack.notes,
                onValueChange = { if (it != pack.notes) save { p -> p.copy(notes = it) } },
                placeholder = s.text("packSettingsNotesPlaceholder"),
                singleLine = false,
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
            )
        }
    }

    NxSettingGroup(s.text("packSettingsSource")) {
        NxSettingRow(s.text("packSettingsSource")) { Value(sourceName(pack.packRef.origin)) }
        pack.cachedManifest?.let { manifest ->
            NxSettingRow(s.text("packSettingsLoader")) { Value(runtimeLine(manifest, s)) }
        }
        pack.forkedFrom?.let { origin ->
            NxSettingRow(s.text("packSettingsForkedFrom", origin.id))
        }
        NxSettingRow(s.text("packSettingsPackId")) { Value(pack.packRef.id) }
    }
}

/** The label over a field, in the row's own title voice. */
@Composable
internal fun FieldLabel(text: String) {
    NxText(text, style = NxType.bodyMedium, color = NxInk.main, fontWeight = FontWeight.Medium)
}

/** A read-only value at a row's far edge. */
@Composable
internal fun Value(text: String) {
    NxText(text, style = NxType.bodyMedium, color = NxInk.quiet, maxLines = 1)
}
