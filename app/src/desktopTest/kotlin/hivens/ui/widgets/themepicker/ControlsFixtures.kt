package hivens.ui.widgets.themepicker

import hivens.look.colour.api.Colour
import hivens.look.colour.api.ColourApi
import hivens.look.colour.nx.controls.ColourNxControls
import hivens.look.manager.api.LookAxisState
import hivens.look.manager.api.LookChoice
import hivens.look.manager.api.LookKeys
import hivens.look.manager.api.LookSource
import hivens.look.manager.api.LookState
import hivens.themes.api.ThemesApi
import hivens.widget.api.CompositeWidgetRegistry
import hivens.services.ContributedServices
import hivens.widget.api.KeyContribution
import hivens.widget.api.WidgetCommandRegistry
import hivens.widget.api.WidgetDataRegistry
import hivens.widget.api.WidgetRegistry
import hivens.widget.api.flowSource
import hivens.widget.api.registerModuleKeys
import hivens.widget.generated.GeneratedWidgetRegistry
import hivens.theme.picker.page.ThemePickerPageModule
import hivens.about.page.AboutPageModule
import hivens.settings.page.SettingsPageModule
import hivens.profile.page.ProfilePageModule
import hivens.wardrobe.page.WardrobePageModule
import hivens.background.page.BackgroundPageModule
import hivens.library.page.LibraryPageModule
import hivens.home.page.HomePageModule
import hivens.pack.versions.page.PackVersionsPageModule
import kotlinx.coroutines.flow.MutableStateFlow
import hivens.catalogue.kit.CatalogueKitModule
import hivens.browse.page.BrowsePageModule
import hivens.catalogue.pack.page.CataloguePackPageModule
import hivens.project.page.ProjectPageModule
import hivens.projectbuild.page.ProjectBuildPageModule

/** The look's state with [family] drawing the colour axis, nx's by default. */
internal fun lookDrawingColour(family: String? = ThemesApi.COLOUR_FAMILY): LookState = LookState(
    LookChoice.DEFAULT,
    listOf(LookAxisState(Colour.id, ColourApi.VERSION, family, if (family == null) LookSource.Base else LookSource.Pack)),
    emptyList(),
    emptyList(),
)

/** The launcher's own widgets, the pages that are modules of their own and the colour provider's controls, in the order the launcher draws them. */
internal val launcherAndControls: WidgetRegistry =
    CompositeWidgetRegistry(listOf(GeneratedWidgetRegistry, ThemePickerPageModule.widgets, HomePageModule.widgets, LibraryPageModule.widgets, PackVersionsPageModule.widgets, CatalogueKitModule.widgets, BrowsePageModule.widgets, CataloguePackPageModule.widgets, ProjectPageModule.widgets, ProjectBuildPageModule.widgets, AboutPageModule.widgets, BackgroundPageModule.widgets, SettingsPageModule.widgets, WardrobePageModule.widgets, ProfilePageModule.widgets, ColourNxControls.widgets))

/**
 * The controls' keys and the look's state with [family] drawing the colour, put into [data] and
 * [commands] the way the launcher brings them in.
 */
internal fun bringInControls(data: WidgetDataRegistry, commands: WidgetCommandRegistry, family: String? = ThemesApi.COLOUR_FAMILY) {
    data.register(LookKeys.State, flowSource(MutableStateFlow(lookDrawingColour(family))))
    ColourNxControls.contributions.filterIsInstance<KeyContribution>().forEach { keys ->
        registerModuleKeys(ColourNxControls.ID, keys, data, commands, ContributedServices())
    }
}
