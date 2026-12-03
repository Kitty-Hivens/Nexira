package hivens.pack.versions.page

import androidx.compose.runtime.Composable
import hivens.history.api.HistoryKeys
import hivens.pack.page.api.PackPage
import hivens.widget.api.rememberScopedAction
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.Widget

// The builds of a pack as the pages draw them, about the pack the pack page's own value names. Not removable, which
// keeps it out of the palette, and with no arrival of its own, since the page that holds it arrives.
@Widget(id = "screen.pack.versions", enter = "none", removable = false)
@Composable
fun PackVersionsScreenWidget() {
    val pack = rememberScopedSource(PackPage.Pack.key).valueOrNull() ?: return
    PackVersionsScreen(instanceId = pack, onBack = rememberScopedAction(HistoryKeys.Back) ?: {})
}
