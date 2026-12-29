package dev.hivens.ui.widgets.themepicker

import dev.hivens.widget.api.widgets
import dev.hivens.look.colour.api.Colour
import dev.hivens.look.colour.api.ColourApi
import dev.hivens.look.colour.nx.controls.ColourNxControls
import dev.hivens.look.manager.api.LookAxisState
import dev.hivens.look.manager.api.LookChoice
import dev.hivens.look.manager.api.LookKeys
import dev.hivens.look.manager.api.LookSource
import dev.hivens.look.manager.api.LookState
import dev.hivens.themes.api.ThemesApi
import dev.hivens.widget.api.CompositeWidgetRegistry
import dev.hivens.services.ContributedServices
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.scope.flowSource
import dev.hivens.scope.registerModuleKeys
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import dev.hivens.theme.picker.page.ThemePickerPageModule
import dev.hivens.about.page.AboutPageModule
import dev.hivens.settings.page.SettingsPageModule
import dev.hivens.profile.page.ProfilePageModule
import dev.hivens.wardrobe.page.WardrobePageModule
import dev.hivens.background.page.BackgroundPageModule
import dev.hivens.library.page.LibraryPageModule
import dev.hivens.home.page.HomePageModule
import dev.hivens.pack.page.PackPageModule
import dev.hivens.pack.versions.page.PackVersionsPageModule
import kotlinx.coroutines.flow.MutableStateFlow
import dev.hivens.catalogue.kit.CatalogueKitModule
import dev.hivens.browse.page.BrowsePageModule
import dev.hivens.catalogue.pack.page.CataloguePackPageModule
import dev.hivens.project.page.ProjectPageModule
import dev.hivens.projectbuild.page.ProjectBuildPageModule

/** The look's state with [family] drawing the colour axis, nx's by default. */
internal fun lookDrawingColour(family: String? = ThemesApi.COLOUR_FAMILY): LookState = LookState(
    LookChoice.DEFAULT,
    listOf(LookAxisState(Colour.id, ColourApi.VERSION, family, if (family == null) LookSource.Base else LookSource.Pack)),
    emptyList(),
    emptyList(),
)

/** The launcher's own widgets, the pages that are modules of their own and the colour provider's controls, in the order the launcher draws them. */
internal val launcherAndControls: WidgetRegistry =
    CompositeWidgetRegistry(listOf(GeneratedWidgetRegistry, ThemePickerPageModule.widgets, HomePageModule.widgets, LibraryPageModule.widgets, PackVersionsPageModule.widgets, PackPageModule.widgets, CatalogueKitModule.widgets, BrowsePageModule.widgets, CataloguePackPageModule.widgets, ProjectPageModule.widgets, ProjectBuildPageModule.widgets, AboutPageModule.widgets, BackgroundPageModule.widgets, SettingsPageModule.widgets, WardrobePageModule.widgets, ProfilePageModule.widgets, ColourNxControls.widgets))

/**
 * The controls' keys and the look's state with [family] drawing the colour, put into [data] and
 * [commands] the way the launcher brings them in.
 */
internal fun bringInControls(data: SourceRegistry, commands: CommandRegistry, family: String? = ThemesApi.COLOUR_FAMILY) {
    data.register(LookKeys.State, flowSource(MutableStateFlow(lookDrawingColour(family))))
    ColourNxControls.contributions.filterIsInstance<KeyContribution>().forEach { keys ->
        registerModuleKeys(ColourNxControls.ID, keys, data, commands, ContributedServices())
    }
}
