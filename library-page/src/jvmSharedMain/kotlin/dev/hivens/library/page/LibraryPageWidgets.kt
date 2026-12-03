package dev.hivens.library.page

import androidx.compose.runtime.Composable
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pages.api.PagesKeys
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

// The library's screen as the pages draw it, a container whose slots hold the header and the list. Not removable,
// which keeps it out of the palette, and with no arrival of its own, since the page that holds it arrives.
@Widget(id = "screen.library", enter = "none", removable = false, slots = ["header", "body"])
@Composable
fun LibraryScreenWidget(instance: WidgetInstance) {
    val show = rememberScopedCommand(PagesKeys.Show) ?: {}
    LibraryScreen(instance, onOpenPack = { show(PackPage.show(it)) })
}
