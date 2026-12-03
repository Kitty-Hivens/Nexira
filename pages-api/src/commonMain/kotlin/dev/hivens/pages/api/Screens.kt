package dev.hivens.pages.api

import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.Serializable

/**
 * A screen as a list of them shows it. [title] is a key into the words of the module [owner] that brought it, [icon] a
 * Material Symbols name or null for none, and [kind] the widget that draws it where the host holds nothing of its own
 * for it.
 */
data class ScreenView(
    val id: ScreenId,
    val title: String,
    val owner: String,
    val icon: String? = null,
    val kind: WidgetKind? = null,
)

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
