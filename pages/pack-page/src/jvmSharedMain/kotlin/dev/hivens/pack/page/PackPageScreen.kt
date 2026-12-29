package dev.hivens.pack.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.catalogue.api.BrowseAim
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.history.api.HistoryKeys
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.page.settings.PackSettingsCategory
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.packs.api.PackKeys
import dev.hivens.pages.api.PageKeys
import dev.hivens.pages.api.PagesKeys
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Widget

/** The page as the pages draw it: what it is opened with is read off the page's values, and what it leads to is shown by the pages. */
@Widget(id = "screen.pack", enter = "none", removable = false)
@Composable
fun PackScreenWidget() {
    val pack = rememberScopedSource(PackPage.Pack.key).valueOrNull() ?: return
    val settings = rememberScopedSource(PackPage.Settings.key).valueOrNull()
    val show = rememberScopedCommand(PagesKeys.Show)
    val rewrite = rememberScopedCommand(PagesKeys.Rewrite)
    val back = rememberScopedAction(HistoryKeys.Back)
    // Followed, so a rename on the page is in the trail at once.
    val name = rememberScopedSource(PackKeys.Library).valueOrNull()?.firstOrNull { it.id == pack }?.name
    val setName = rememberScopedCommand(PageKeys.SetName)
    LaunchedEffect(setName, name) { if (name != null) setName?.invoke(name) }
    // Aims the window's browse at the pack, where a catalogue module answers it.
    val aim = rememberScopedCommand(CatalogueKeys.Aim)
    PackDetailScreen(
        instanceId             = pack,
        onBack                 = { back?.invoke() },
        initialShowSettings    = settings != null,
        initialSettingsSection = PackSettingsCategory.entries.firstOrNull { it.name == settings },
        onOpenVersions         = {
            // The builds are reached from the section named, so that is the one back lands on.
            rewrite?.invoke(mapOf(PackPage.Settings.of(PackSettingsCategory.Version.name)))
            show?.invoke(PackVersionsPage.show(pack))
        },
        onOpenProject          = { show?.invoke(ProjectPage.show(it)) },
        onFindProjects         = { kind ->
            aim?.invoke(BrowseAim(pack, kind))
            show?.invoke(BrowsePage.into(pack))
        },
    )
}
