package dev.hivens.pages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import dev.hivens.pages.api.HistoryEntry
import dev.hivens.pages.api.PagesHostProps
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.ScreenView
import dev.hivens.pages.api.levelFor
import dev.hivens.ui.nx.NxOverlay
import dev.hivens.ui.nx.NxSwap
import dev.hivens.ui.theme.Motion
import dev.hivens.history.api.HistoryKeys
import dev.hivens.i18n.api.strings
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenId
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
    // A screen shown over the page leaves the page it was opened from drawn under it.
    val screen = screens.firstOrNull { it.id == entry.screen }
    val over = screen?.presentation == ScreenPresentation.Overlay
    val stood = if (over) rememberScopedSource(PagesKeys.Standing).valueOrNull() else entry
    val asked by rememberUpdatedState(stood)
    val base = followed(stood)
    if (base != null) {
        NxSwap(target = base, modifier = Modifier.fillMaxSize(), label = "page", contentKey = { it.page }) { page ->
            Box(Modifier.keepsItsSize { asked.let { it != null && it.page != page.page } }, propagateMinConstraints = true) {
                Page(retention, pages, page) { ScreenContent(instance, page, screens.firstOrNull { it.id == page.screen }) }
            }
        }
    }
    val top = followed(entry.takeIf { over }) ?: return
    val shown = screens.firstOrNull { it.id == top.screen } ?: return
    Over(instance, retention, pages, top, shown, base)
}

/**
 * The page to draw for the one [asked] for, which is there at once where it is drawn already.
 *
 * Making a page holds the thread that draws, the first time a screen is shown for a third of a second. So one nobody has
 * been to comes once the press was answered, and none comes while another is arriving: the last one asked for in that
 * time does, and those passed on the way are never made. Counted in frames, since a frame may take longer than the wait.
 */
@Composable
private fun followed(asked: HistoryEntry?): HistoryEntry? {
    var drawn by remember { mutableStateOf(asked) }
    val visits = remember { Visits(asked?.screen) }
    val arrives = Motion.pageSwap.durationMs * NANOS_PER_MILLI
    LaunchedEffect(asked) {
        if (asked == null || asked.page == drawn?.page) {
            drawn = asked
            return@LaunchedEffect
        }
        val pressed = withFrameNanos { it }
        val came = visits.lastCame ?: pressed.also { visits.lastCame = it }
        val due = maxOf(came + arrives, if (asked.screen in visits.been) pressed else pressed + ANSWERED_NANOS)
        var now = pressed
        while (now < due) now = withFrameNanos { it }
        visits.been += asked.screen
        visits.lastCame = null
        drawn = asked
        visits.lastCame = withFrameNanos { it }
    }
    return if (asked == null || asked.page == drawn?.page) asked else drawn
}

/**
 * Measures a page for the room it had once it is [left] for another one, and cuts it at the room there is.
 *
 * What stands beside the pages is arranged for the next page with the press, some frames before that page comes, and the
 * page on its way out was made to fit the room that was left: every line and column of it anew, for the moment it fades
 * in, which held the press for longer than the next page takes to make.
 */
@Composable
private fun Modifier.keepsItsSize(left: () -> Boolean): Modifier {
    val had = remember { arrayOfNulls<Constraints>(1) }
    return drawWithContent { if (left()) clipRect { this@drawWithContent.drawContent() } else drawContent() }
        .layout { page, room ->
            val drawn = page.measure(had[0]?.takeIf { left() } ?: room.also { had[0] = it })
            layout(room.constrainWidth(drawn.width), room.constrainHeight(drawn.height)) { drawn.placeRelative(0, 0) }
        }
}

/** The screens made so far, and the first frame after the last page came, null until that frame. */
private class Visits(first: ScreenId?) {
    val been: MutableSet<ScreenId> = listOfNotNull(first).toMutableSet()
    var lastCame: Long? = 0L
}

private const val NANOS_PER_MILLI = 1_000_000L

/** Long enough for the rail to be seen moving. */
private const val ANSWERED_NANOS = 80 * NANOS_PER_MILLI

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
