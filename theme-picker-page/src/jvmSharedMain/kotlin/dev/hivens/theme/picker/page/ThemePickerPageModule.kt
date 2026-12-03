package dev.hivens.theme.picker.page

import dev.hivens.widget.model.WidgetKind
import dev.hivens.theme.picker.page.api.ThemePickerPage
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.PagesApi
import dev.hivens.theme.picker.page.api.ThemePickerPageApi
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.ApiVersion

/**
 * The theme picker's page as the application carries it: compiled in, and brought in by a document that names [ID]. It
 * brings the picker's screen to the pages module and the widget `screen.theme.picker` that draws it, and answers the
 * picker's page API.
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
    // The screen is the pages module's to show, and the picker is there only where a document brings pages in.
    override val uses: Map<String, ApiVersion> = mapOf(PagesApi.ID to PagesApi.VERSION)
    override val contributions: List<ModuleContribution> =
        listOf(ScreenContribution(ThemePickerPage.Screen.value, SCREEN_LABEL, WidgetKind("screen.${ThemePickerPage.Screen.value}")))

    /** The key into this module's words that names the screen. */
    private const val SCREEN_LABEL = "screen.theme.picker"
    override val widgets: WidgetRegistry get() = themePickerPageWidgets
}
