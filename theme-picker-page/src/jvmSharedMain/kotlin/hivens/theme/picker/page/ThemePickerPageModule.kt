package hivens.theme.picker.page

import hivens.theme.picker.page.api.ThemePickerPageApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleStrings
import hivens.widget.api.WidgetRegistry
import hivens.widget.model.ApiVersion

/**
 * The theme picker's page as the application carries it: compiled in, and brought in by a document that names [ID]. It
 * brings the widget `screen.theme.picker`, which the pages draw where they show the picker, and answers the picker's
 * page API. The launcher's screens module still contributes the screen itself.
 */
object ThemePickerPageModule : CompiledModule {
    const val ID: String = ThemePickerPageApi.ID

    override val id: String = ID
    override val name: String = "theme.picker.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(ThemePickerPageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(ThemePickerPageApi.ID to ThemePickerPageApi.VERSION)
    override val apiPackages: Map<String, Set<String>> =
        mapOf(ThemePickerPageApi.ID to setOf(ThemePickerPageApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = emptyMap()
    override val uses: Map<String, ApiVersion> = emptyMap()
    override val contributions: List<ModuleContribution> = emptyList()
    override val widgets: WidgetRegistry get() = themePickerPageWidgets
}
