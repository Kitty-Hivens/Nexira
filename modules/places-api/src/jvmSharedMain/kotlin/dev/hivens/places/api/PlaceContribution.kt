package dev.hivens.places.api

import dev.hivens.module.api.ModuleContribution
import dev.hivens.widget.model.WidgetKind

/**
 * A place a module adds. Fields as in [PlaceView]. While open, the widget [kind] is drawn over the composition and
 * closes the place itself with [PlacesKeys.Open] and null.
 */
class PlaceContribution(
    override val id: String,
    override val label: String,
    val kind: WidgetKind,
    val group: String,
    val hint: String? = null,
    val order: Int = 0,
) : ModuleContribution
