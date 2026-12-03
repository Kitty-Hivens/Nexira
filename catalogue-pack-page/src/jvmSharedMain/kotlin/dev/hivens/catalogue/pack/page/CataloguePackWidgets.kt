package dev.hivens.catalogue.pack.page

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.hivens.catalogue.pack.page.api.CataloguePackPage
import dev.hivens.history.api.HistoryKeys
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pages.api.PagesKeys
import dev.hivens.widget.api.rememberScopedAction
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

/**
 * The catalogue pack's screen, which the pages module holds for it: the page of the pack it is opened on, a container
 * whose slots hold the widgets below, which reach the page through [CataloguePackPageSource]. Not removable, which keeps
 * it out of the palette, and with no arrival of its own, since the page that holds it arrives. An install that succeeds
 * opens the installed pack's page.
 */
@Widget(id = "screen.catalogue.pack", enter = "none", removable = false, slots = ["header", "body"], hands = ["catalogue.pack.page"])
@Composable
fun CataloguePackScreenWidget(instance: WidgetInstance) {
    val pack = rememberScopedSource(CataloguePackPage.Pack.key).valueOrNull() ?: return
    val show = rememberScopedCommand(PagesKeys.Show) ?: {}
    CataloguePackDetailScreen(
        instance    = instance,
        origin      = pack.origin,
        packId      = pack.packId,
        onBack      = rememberScopedAction(HistoryKeys.Back) ?: {},
        onInstalled = { show(PackPage.show(it)) },
    )
}

/**
 * A catalogue pack's page as widgets: the header, the tabs and the pane under
 * them. Each reads the page it is drawn on through [CataloguePackPageSource], and a
 * slot anywhere else draws the placeholder for a widget whose page is not there.
 */

@Widget(id = "catalogue.pack.header", displayName = "widget.catalogue.pack.header", needs = ["catalogue.pack.page"])
@Composable
fun CataloguePackHeaderWidget(instance: WidgetInstance) {
    val page = rememberScopedSource(CataloguePackPageSource).valueOrNull() ?: return
    CataloguePackPageHeader(page)
}

@Widget(id = "catalogue.pack.tabs", displayName = "widget.catalogue.pack.tabs", needs = ["catalogue.pack.page"])
@Composable
fun CataloguePackTabsWidget(instance: WidgetInstance) {
    val page = rememberScopedSource(CataloguePackPageSource).valueOrNull() ?: return
    CataloguePackPageTabs(page)
}

// The ceiling is load-bearing: the versions table lists lazily, and a lazy list
// cannot be measured against an unbounded axis.
@Widget(
    id = "catalogue.pack.body",
    displayName = "widget.catalogue.pack.body",
    minWidth = 320, minHeight = 200,
    maxWidth = 2400, maxHeight = 1600,
    needs = ["catalogue.pack.page"],
)
@Composable
fun CataloguePackBodyWidget(instance: WidgetInstance) {
    val page = rememberScopedSource(CataloguePackPageSource).valueOrNull() ?: return
    CataloguePackPageBody(page, Modifier.fillMaxSize())
}
