package dev.hivens.ui.screens

import androidx.compose.runtime.Composable
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SessionState
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.history.api.HistoryKeys
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.pages.api.PageValue
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.pack.page.PackDetailScreen
import dev.hivens.pack.page.PackPageHost
import dev.hivens.activity.api.Selection
import androidx.compose.runtime.remember
import dev.hivens.pack.page.settings.PackSettingsCategory
import dev.hivens.ui.widgets.Commands
import dev.hivens.widget.api.rememberScopedAction
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetKind

// Each of the launcher's own screens as the widget the pages host holds for it, a container whose slots hold the widgets the
// screen is made of, until the screens are made of widgets themselves. None is an argument's: what an opening sets is
// a value of the page, and the rest is a source or a command like any widget's. Not removable, which keeps them out of
// the palette, and with no arrival of their own, since the page that holds one arrives.

/** The kind of the widget that draws the launcher's screen [id] whole. */
internal fun screenKind(id: String): WidgetKind = WidgetKind("screen.$id")

@Composable
private fun rememberShow(): (Show) -> Unit = rememberScopedCommand(PagesKeys.Show) ?: {}

@Composable
private fun rememberBack(): () -> Unit = rememberScopedAction(HistoryKeys.Back) ?: {}

@Composable
private fun <T : Any> pageValue(value: PageValue<T>): T? = rememberScopedSource(value.key).valueOrNull()

@Composable
private fun sessionState(): SessionState? = rememberScopedSource(AccountKeys.Session).valueOrNull()

@Widget(id = "screen.pack", enter = "none", removable = false)
@Composable
fun PackScreenWidget() {
    val pack = pageValue(PackPage.Pack) ?: return
    val settings = pageValue(PackPage.Settings)
    val show = rememberShow()
    val rewrite = rememberScopedCommand(PagesKeys.Rewrite)
    // Aims the window's browse at the pack, where a catalogue module answers it.
    val aim = rememberScopedCommand(CatalogueKeys.Aim)
    PackDetailScreen(
        instanceId             = pack,
        appState               = sessionState(),
        onBack                 = rememberBack(),
        initialShowSettings    = settings != null,
        initialSettingsSection = PackSettingsCategory.entries.firstOrNull { it.name == settings },
        onOpenVersions         = { fromSettings ->
            // The builds are reached from the section named, so that is the one back lands on.
            if (fromSettings) rewrite?.invoke(mapOf(PackPage.Settings.of(PackSettingsCategory.Version.name)))
            show(PackVersionsPage.show(pack))
        },
        onOpenProject          = { show(ProjectPage.show(it)) },
        onFindProjects         = {
            aim?.invoke(pack)
            show(BrowsePage.into(pack))
        },
        host                   = rememberPackPageHost(),
    )
}

/** The window's activity surface's selection, as the pack page reads it. */
@Composable
private fun rememberPackPageHost(): PackPageHost {
    val selections = packScreens().selections
    return remember(selections) {
        object : PackPageHost {
            override fun select(selection: Selection?) = selections.set(selection)

            override fun clearSelection(owner: Selection?) = selections.clearIf(owner)
        }
    }
}
