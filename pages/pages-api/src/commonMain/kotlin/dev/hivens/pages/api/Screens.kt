package dev.hivens.pages.api

import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.Serializable

/**
 * A screen as a list of them shows it. [title] is a key into the words of the module [owner] that brought it, [icon] a
 * Material Symbols name or null for none, [kind] the widget that draws it where the host holds nothing of its own for
 * it, and [presentation] whether it is shown in place of the page or over it.
 */
data class ScreenView(
    val id: ScreenId,
    val title: String,
    val owner: String,
    val icon: String? = null,
    val kind: WidgetKind? = null,
    val presentation: ScreenPresentation = ScreenPresentation.Page,
)

/**
 * How a screen is shown. Either way it is a page of the history like any other, opened by [PagesKeys.Show] and left by
 * going back: only where the host draws it differs.
 */
enum class ScreenPresentation {
    /** In place of the page shown before it. */
    Page,

    /**
     * Over the page shown before it, which stays as it was under it: a page a person opens, finishes with and closes,
     * such as settings. The host lays it out by the window's size, the whole window on a phone and a panel over a
     * scrim on a wider one.
     */
    Overlay,
}

/**
 * The pages host: the widget that draws the page shown, and keeps in its own record what a person changed of the
 * pages. Each screen's content stands in the host's slot named by the screen's id. A screen the host holds nothing for
 * draws the widget the module that brought it named.
 */
object PagesHost {
    val KIND: WidgetKind = WidgetKind("pages.host")
}

/** The host's own settings, kept in its record: the screen it starts on, its id or blank for the first there is. */
@Serializable
data class PagesHostProps(
    val start: String = "",
)
