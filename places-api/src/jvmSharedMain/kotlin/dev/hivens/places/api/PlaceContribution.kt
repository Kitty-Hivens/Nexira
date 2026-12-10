package dev.hivens.places.api

import dev.hivens.module.api.ModuleContribution
import dev.hivens.widget.model.WidgetKind

/**
 * A place a module brings: the section a navigation leads to, drawn by the module's own widget [kind] once it is open.
 * [label] is a key into the module's words. [group] gathers it with places of other modules, [hint] says how it may be
 * pictured, and [order] places it within its group, see [PlaceView].
 *
 * The widget [kind] is drawn over the composition while the place is open and closes it with [PlacesKeys.Open] and
 * null, on Escape, a press beside it or a button of its own, as it sees fit.
 */
class PlaceContribution(
    override val id: String,
    override val label: String,
    val kind: WidgetKind,
    val group: String,
    val hint: String? = null,
    val order: Int = 0,
) : ModuleContribution
