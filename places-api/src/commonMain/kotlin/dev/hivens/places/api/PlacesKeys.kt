package dev.hivens.places.api

import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey
import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.Serializable

/**
 * A place as a navigation reads it: its [id], the key of its [label] among the words of the module that brought it,
 * which is [owner], the [group] a navigation gathers it with others by, a [hint] at how it may be pictured, its [order]
 * in its group, and the widget [kind] that draws it once it is open.
 *
 * What a group or a hint means is the navigation's to decide: a star chart may draw a group as one constellation and a
 * hint as an island's landmark, a plain menu may ignore both. Words for [label] are read through the [kind]'s module.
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

/**
 * What a composition has of places, at the composition's level, so any widget of it reads them: the places the modules
 * brought, which one is open, and the command that opens one or closes it. One place is open at a time, over whatever
 * the composition draws, and closing it goes back to nothing open: there is no history.
 */
object PlacesKeys {
    /** Every place the modules brought, each id once, ordered by group as they came and by order within it. */
    val Places = SourceKey<List<PlaceView>>("places.all", ScopeLevel.Composition)

    /** The id of the place open now, or null where none is. */
    val Opened = SourceKey<String?>("places.opened", ScopeLevel.Composition)

    /** Opens the place of this id, in place of the one open, or closes the one open with null. An id no module brought opens nothing. */
    val Open = CommandKey<String?>("places.open", ScopeLevel.Composition)
}
