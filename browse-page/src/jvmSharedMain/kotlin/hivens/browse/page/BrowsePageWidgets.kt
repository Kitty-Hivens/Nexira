package hivens.browse.page

import androidx.compose.runtime.Composable
import hivens.browse.page.api.BrowsePage
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.Widget
import hivens.widget.model.WidgetInstance

// The browse as the pages draw it, a container whose slots hold the search box and the results, installing into the
// pack its page value names. Not removable, which keeps it out of the palette, and with no arrival of its own, since
// the page that holds it arrives.
@Widget(id = "screen.browse", enter = "none", removable = false, slots = ["header", "body"])
@Composable
fun BrowseScreenWidget(instance: WidgetInstance) =
    BrowseScreen(instance, intoInstanceId = rememberScopedSource(BrowsePage.Into.key).valueOrNull())
