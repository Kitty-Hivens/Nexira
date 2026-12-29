package dev.hivens.browse.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.browse.page.api.BrowsePageApi
import dev.hivens.i18n.api.strings
import dev.hivens.pages.api.PageKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

// The browse as the pages draw it, a container whose slots hold the search box and the results, installing into the
// pack its page value names. Not removable, which keeps it out of the palette, and with no arrival of its own, since
// the page that holds it arrives.
@Widget(id = "screen.browse", enter = "none", removable = false, slots = ["header", "body"])
@Composable
fun BrowseScreenWidget(instance: WidgetInstance) {
    val into = rememberScopedSource(BrowsePage.Into.key).valueOrNull()
    // Opened from a pack it is another page than the catalogue on its own, and called otherwise.
    val name = strings(BrowsePageApi.ID).text("browseInto")
    val setName = rememberScopedCommand(PageKeys.SetName)
    LaunchedEffect(setName, into, name) { if (into != null) setName?.invoke(name) }
    BrowseScreen(instance, intoInstanceId = into)
}
