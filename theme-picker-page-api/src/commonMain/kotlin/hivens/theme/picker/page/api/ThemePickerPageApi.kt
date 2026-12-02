package hivens.theme.picker.page.api

import hivens.pages.api.ScreenId
import hivens.widget.model.ApiVersion

/**
 * The API of the theme picker: what another module compiles against to open it ([ThemePickerPage]). Answered by the
 * module that brings the page, which a document brings in by [ID].
 */
object ThemePickerPageApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.theme.picker.page"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a screen, a value or its type.
     * Module builds stamp their manifests from the `nexira.themePickerPageApi` Gradle property, which a test holds
     * equal to this.
     */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}

/** The theme picker: the screen it is shown as and how to open it. */
object ThemePickerPage {
    /** The screen the page is shown as. */
    val Screen: ScreenId = ScreenId("theme.picker")
}
