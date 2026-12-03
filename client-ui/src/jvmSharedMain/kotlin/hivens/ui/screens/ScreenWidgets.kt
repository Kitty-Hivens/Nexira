package hivens.ui.screens

import androidx.compose.runtime.Composable
import hivens.accounts.api.AccountKeys
import hivens.accounts.api.SessionState
import hivens.browse.page.api.BrowsePage
import hivens.catalogue.api.CatalogueKeys
import hivens.catalogue.pack.page.api.CataloguePackPage
import hivens.history.api.HistoryKeys
import hivens.pack.page.api.PackPage
import hivens.pack.versions.page.api.PackVersionsPage
import hivens.pages.api.PageValue
import hivens.pages.api.PagesKeys
import hivens.pages.api.Show
import hivens.project.page.api.ProjectPage
import hivens.projectbuild.page.api.ProjectBuildPage
import hivens.catalogue.pack.page.CataloguePackDetailScreen
import hivens.catalogue.pack.page.CataloguePackPageHost
import hivens.ui.feature.catalogue.project.ModDetailScreen
import hivens.ui.feature.catalogue.project.ModVersionScreen
import hivens.pack.page.PackDetailScreen
import hivens.pack.page.PackPageHost
import hivens.ui.components.BannerVideo as WindowBannerVideo
import hivens.ui.components.FullscreenVideo as WindowFullscreenVideo
import hivens.activity.api.Selection
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import hivens.pack.page.settings.PackSettingsCategory
import hivens.ui.widgets.Commands
import hivens.widget.api.rememberScopedAction
import hivens.widget.api.rememberScopedCommand
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.Widget
import hivens.widget.model.WidgetInstance
import hivens.widget.model.WidgetKind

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

@Composable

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

/** The window's video player and its activity surface's selection, as the pack page reads them. */
@Composable
private fun rememberPackPageHost(): PackPageHost {
    val selections = packScreens().selections
    return remember(selections) {
        object : PackPageHost {
            @Composable
            override fun BannerVideo(url: String, modifier: Modifier) = WindowBannerVideo(url, modifier)

            @Composable
            override fun FullscreenVideo(url: String, onDismiss: () -> Unit) = WindowFullscreenVideo(url, onDismiss = onDismiss)

            override fun select(selection: Selection?) = selections.set(selection)

            override fun clearSelection(owner: Selection?) = selections.clearIf(owner)
        }
    }
}

@Widget(id = "screen.catalogue.pack", enter = "none", removable = false, slots = ["header", "body"], hands = ["catalogue.pack.page"])
@Composable
fun CataloguePackScreenWidget(instance: WidgetInstance) {
    val pack = pageValue(CataloguePackPage.Pack) ?: return
    val show = rememberShow()
    CataloguePackDetailScreen(
        instance    = instance,
        origin      = pack.origin,
        packId      = pack.packId,
        onBack      = rememberBack(),
        onInstalled = { show(PackPage.show(it)) },
        host        = rememberCataloguePackPageHost(),
    )
}

/** The window's video player, as a catalogue pack's page plays a video in it. */
@Composable
private fun rememberCataloguePackPageHost(): CataloguePackPageHost = remember {
    object : CataloguePackPageHost {
        @Composable
        override fun FullscreenVideo(url: String, posterUrl: String?, onDismiss: () -> Unit) =
            WindowFullscreenVideo(url, posterUrl = posterUrl, onDismiss = onDismiss)
    }
}

@Widget(id = "screen.project", enter = "none", removable = false, slots = ["header", "body"], hands = ["project.page"])
@Composable
fun ProjectScreenWidget(instance: WidgetInstance) {
    val target = pageValue(ProjectPage.Project) ?: return
    val show = rememberShow()
    ModDetailScreen(instance, target = target, onOpenVersion = { id, number -> show(ProjectBuildPage.show(target, id, number)) })
}

@Widget(id = "screen.project.build", enter = "none", removable = false)
@Composable
fun BuildScreenWidget() {
    val target = pageValue(ProjectPage.Project) ?: return
    val build = pageValue(ProjectBuildPage.Build) ?: return
    ModVersionScreen(target = target, versionId = build.versionId)
}

