package dev.hivens.home.page

import androidx.compose.runtime.Composable
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.packs.api.PackKeys
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

/**
 * What the home shows somebody whose library is empty: the one thing there is to do.
 *
 * Its own widget standing beside the one it takes turns with, the way the right rail holds the
 * blocks of browse beside the blocks of a project: each says when it applies, each carries the
 * room around it on its own placement, and they are never drawn together, so neither doubles
 * the other's margin.
 *
 * Carried as a state of the pack list, this had no margin to carry. A widget that draws nothing
 * takes its padding with it, the list is never the first thing on the home and the document
 * gives it no top, and on an empty library the list's empty state was the only thing drawn and
 * stood against the window's edge.
 */
@Widget(
    id = "home.new.empty",
    enter = "rise",
    displayName = "widget.home.new.empty",
    minWidth = 280, minHeight = 160,
    maxWidth = 2400, maxHeight = 640,
    needs = ["nav.show", "packs.library"],
)
@Composable
fun HomeNewEmpty(instance: WidgetInstance) = NxSurface(SurfaceKind.Panel, borderWidthDp = 0f) {
    HomeNewEmptyBody(instance)
}

@Composable
private fun HomeNewEmptyBody(instance: WidgetInstance) {
    val all = rememberScopedSource(PackKeys.Library).valueOrNull() ?: return
    if (all.isNotEmpty()) return
    val show = rememberScopedCommand(PagesKeys.Show) ?: return
    EmptyPacksCta(onBrowse = { show(Show(BrowsePage.Screen)) })
}
