package dev.hivens.pages

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import dev.hivens.pages.api.HistoryEntry
import dev.hivens.pages.api.PagesHostProps
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.ScreenView
import dev.hivens.pages.api.levelFor
import dev.hivens.ui.nx.NxOverlay
import dev.hivens.ui.nx.NxSwap
import dev.hivens.history.api.HistoryKeys
import dev.hivens.i18n.api.strings
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenPresentation
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.LocalLevelHost
import dev.hivens.scope.LocalScope
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.scope.PageLevels
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.services.ScopeLevel
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

/**
 * The page shown, drawn with the swap between pages, and a screen shown over the page drawn over the one before it. Each screen's content stands in this widget's slot named by the
 * screen's id, and a screen a module brought that the slot holds nothing for is drawn with the module's widget. Each
 * page is drawn on a level of its own and with its own saved state, kept while the page can still be brought back
 * ([PagesKeys.Kept]), so a scroll or an open tab is where it was left. Where nothing says which pages can, only the
 * page shown is kept.
 */
@Widget(
    id          = "pages.host",
    displayName = "widget.pages.host",
    removable   = false,
    openSlots   = true,
    propsClass  = PagesHostProps::class,
)
@Composable
fun PagesHostWidget(instance: WidgetInstance) {
    val entry = rememberScopedSource(PagesKeys.Shown).valueOrNull() ?: return
    val screens = rememberScopedSource(PagesKeys.Screens).valueOrNull().orEmpty()
    val kept = rememberScopedSource(PagesKeys.Kept).valueOrNull()
    val retention = rememberSaveableStateHolder()
    val pages = LocalScope.current?.nearest(ScopeLevel.Composition)?.pages
    val keep = (kept ?: emptySet()) + entry.page
    var keptBefore by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(pages, keep) {
        pages?.keep(keep)
        // The holder keeps what a page saved for as long as it lives, so a page nothing can bring back would find its
        // old state on its next visit while its level starts over.
        (keptBefore - keep).forEach(retention::removeState)
        keptBefore = keep
    }
    // A screen shown over the page leaves the page before it drawn under it, so the page under is the last one shown in
    // place of another. Where the first page shown is one over, nothing is under it.
    val screen = screens.firstOrNull { it.id == entry.screen }
    val over = screen?.presentation == ScreenPresentation.Overlay
    var under by remember { mutableStateOf<HistoryEntry?>(null) }
    if (!over && under != entry) under = entry
    val base = if (over) under else entry
    if (base != null) {
        NxSwap(target = base, modifier = Modifier.fillMaxSize(), label = "page", contentKey = { it.page }) { page ->
            Page(retention, pages, page) { ScreenContent(instance, page, screens.firstOrNull { it.id == page.screen }) }
        }
    }
    if (over) Over(instance, retention, pages, entry, screen, base)
}

/**
 * [entry]'s screen over the page [under] it, in the kit's overlay: its title in the words of the module that brought
 * it, and its content on a level and with saved state of its own, as any page has. Closing it goes back where something
 * keeps a history, so the history stays as the person moved through it, and shows the page under it otherwise.
 */
@Composable
private fun Over(host: WidgetInstance, retention: SaveableStateHolder, pages: PageLevels?, entry: HistoryEntry, screen: ScreenView, under: HistoryEntry?) {
    val back = rememberScopedAction(HistoryKeys.Back)
    val present = rememberScopedCommand(PagesKeys.Present)
    val close: () -> Unit = back ?: { under?.let { present?.invoke(it) } }
    NxOverlay(
        title            = strings(screen.owner).text(screen.title),
        onDismissRequest = close,
        closeDescription = strings(PagesApi.ID).text("pagesClose"),
    ) {
        Page(retention, pages, entry) { ScreenContent(host, entry, screen) }
    }
}

/**
 * What [entry]'s screen shows: the host's own slot for it where that holds something, or the widget of the module
 * that brought it otherwise. A screen no module brings draws the slot, empty or not.
 */
@Composable
private fun ScreenContent(host: WidgetInstance, entry: HistoryEntry, screen: ScreenView?) {
    val slot = SlotId(entry.screen.value)
    val own = host.children[slot]?.widgets?.isNotEmpty() == true
    val kind = screen?.kind
    if (own || kind == null) {
        SlotRenderer(host, slot, Modifier.fillMaxSize())
        return
    }
    val descriptor = LocalWidgetRegistry.current[kind] ?: return
    val drawn = remember(kind, entry.screen) { WidgetInstance(kind, "${host.instanceId}.${entry.screen.value}") }
    descriptor.Render(drawn)
}

/** One page: its saved state and its level, held under [entry]'s page while it is drawn. */
@Composable
private fun Page(retention: SaveableStateHolder, pages: PageLevels?, entry: HistoryEntry, content: @Composable () -> Unit) {
    retention.SaveableStateProvider(entry.page) {
        val level = pages?.let {
            val _ = remember(it, entry.page) { it.hold(entry.page) }
            it.levelFor(entry)
        }
        LocalLevelHost.current(level, content)
    }
}
