package dev.hivens.widget.model

import kotlinx.serialization.Serializable

/**
 * Room on each side of something, as a baseline plus per-side overrides.
 *
 * [all] is every side, and a named side wins over it. Each reader asks with the fallback
 * it would have used, so a record that says nothing changes nothing.
 *
 * Named start and end rather than left and right, so a mirrored layout needs no second
 * set of fields later. Nullable rather than sentinel-valued, because zero is a decision
 * and absence is not.
 *
 * What asks for it: [Placement.padding], the room a placed widget reserves around itself.
 */
@Serializable
data class Insets(
    val all: Float? = null,
    val top: Float? = null,
    val end: Float? = null,
    val bottom: Float? = null,
    val start: Float? = null,
) {
    fun top(fallback: Float): Float = top ?: all ?: fallback
    fun end(fallback: Float): Float = end ?: all ?: fallback
    fun bottom(fallback: Float): Float = bottom ?: all ?: fallback
    fun start(fallback: Float): Float = start ?: all ?: fallback
}
