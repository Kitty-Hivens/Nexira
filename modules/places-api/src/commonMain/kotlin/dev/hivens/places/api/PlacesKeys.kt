package dev.hivens.places.api

import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.Serializable

/**
 * A place as a navigation reads it.
 *
 * - [label]: a string key of the [owner] module.
 * - [group], [hint]: see [PlaceGroups] and [PlaceHints]. The navigation decides how to show them, or ignores them.
 * - [order]: the position within the group.
 * - [kind]: the widget that draws the open place.
 */
@Serializable
data class PlaceView(
    val id: String,
    val label: String,
    val owner: String,
    val group: String,
    val hint: String? = null,
    val order: Int = 0,
    val kind: WidgetKind,
)

/** Composition-level keys of places. One place is open at a time, drawn over the composition. There is no history. */
object PlacesKeys {
    /** All places, each id once, by group in arrival order, then by [PlaceView.order]. */
    val Places = SourceKey<List<PlaceView>>("places.all", ScopeLevel.Composition)

    /** The id of the open place, or null. */
    val Opened = SourceKey<String?>("places.opened", ScopeLevel.Composition)

    /** Opens the place with this id instead of the open one, or closes it with null. An unknown id does nothing. */
    val Open = CommandKey<String?>("places.open", ScopeLevel.Composition)
}
