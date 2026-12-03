package dev.hivens.profile.page

import dev.hivens.ui.theme.NxShapes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxNavRowContent
import dev.hivens.ui.press.clickable
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.Widget
import dev.hivens.ui.theme.NxColor

// Vertical category nav for the profile surface. Writes the page's
// selection on tap, and the surface composable reads it to pick which
// content slot to render. Removing this widget locks the user on
// whichever category was last selected, and resetting the surface
// brings the nav back.
@Widget(
    id = "profile.nav",
    displayName = "widget.profile.nav",
    minWidth = 150, minHeight = 160,
    maxWidth = 360, maxHeight = 1200,
    needs = ["profile.category", "accounts.providers", "accounts.list", "accounts.face", "accounts.face.set"],
)
@Composable
fun ProfileNavWidget() {
    val selection = rememberScopedSource(ProfileSelectionSource).valueOrNull() ?: return
    val providers = rememberScopedSource(AccountKeys.Providers).valueOrNull() ?: return
    val s = strings(ProfilePageModule.ID)
    val current = selection.category

    // Microsoft / multi-account is deferred: its category shows only when a client
    // id is configured (the device-code provider registers only then). Without one
    // the profile is a single SmartyCraft section -- no dangling Microsoft tab into
    // an empty pane.
    val msaConfigured = providers.hasDeviceCodeProvider()
    val categories = ProfileCategory.entries.filter {
        it != ProfileCategory.Microsoft || msaConfigured
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .padding(end = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        categories.forEach { category ->
            val isSelected = category == current
            val label = category.label(s)
            PuppetClick("profile.category.${category.name}") {
                selection.category = category
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(NxShapes.card)
                    .background(
                        if (isSelected) NxColor.lead().copy(alpha = 0.18f)
                        else NxColor.page.copy(alpha = 0.0f),
                    )
                    .clickable { selection.category = category }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NxNavRowContent(
                    icon = category.icon,
                    label = label,
                    isSelected = isSelected,
                )
            }
        }

        // The face choice belongs beside the list of providers rather than
        // inside one of their sections: it is a statement about which of them
        // wins, so it cannot live in a pane that shows only one at a time.
        Spacer(Modifier.weight(1f))
        FacePicker()
    }
}
