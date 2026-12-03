package dev.hivens.widget.model

import kotlinx.serialization.Serializable

/**
 * How a slot arranges its children, when it arranges them at all.
 *
 * A slot is in one of two modes and the mode is which field is set, not a name
 * from a list. [SlotContent.flow] non-null means the slot derives each child's
 * position from the sequence. Null means each child carries its own position in
 * [WidgetInstance.placement].
 *
 * The five orientations this replaces were two ideas wearing five names. Column
 * and Row differed by one axis, and could not share a body only because
 * `Modifier.weight` is scope-typed in Compose, which is a fact about the toolkit
 * and not about the layout. Grid was the same flow with wrapping and equal
 * cells. Canvas and the cube grid were the same placement with and without
 * quantisation.
 *
 * [direction] is a string rather than an enum for the reason the whole format
 * gives: an enum on the wire read by a build that does not know the value has to
 * either throw or guess, and both are worse than falling back. Anything
 * unrecognised reads as vertical.
 */
@Serializable
data class FlowSpec(
    /** "vertical" or "horizontal". Anything else reads as vertical. */
    val direction: String = VERTICAL,
    /** Wrap after this many children. 0 never wraps, which is a plain row or column. */
    val wrap: Int = 0,
    /**
     * Equal cells across the wrap, rather than each child at its own size.
     * Meaningless without [wrap], and ignored there.
     */
    val uniform: Boolean = false,
) {
    val horizontal: Boolean get() = direction.trim().lowercase() == HORIZONTAL

    /**
     * A single horizontal line, which is the only flow that lays out like a row.
     *
     * A wrapped flow is horizontal too, and treating the two the same is what
     * made the editor give every cell of a grid the height of the whole slot,
     * leaving the second line and everything after it with none. Named here
     * rather than spelled inline at the call site, because getting it wrong was
     * invisible until something was drawn.
     */
    val rowLike: Boolean get() = horizontal && wrap == 0

    /**
     * Equal cells the flow sizes itself, so a size stored on a child reaches
     * nothing. What the editor asks before offering a resize handle.
     */
    val uniformGrid: Boolean get() = wrap > 0 && uniform

    companion object {
        const val VERTICAL = "vertical"
        const val HORIZONTAL = "horizontal"

        /** A plain vertical stack, which is what a slot is when nothing says otherwise. */
        val Column = FlowSpec(VERTICAL)
        val Row = FlowSpec(HORIZONTAL)

        /** [columns] equal cells across, filled in order. */
        fun grid(columns: Int) = FlowSpec(HORIZONTAL, wrap = columns.coerceAtLeast(1), uniform = true)
    }
}

/**
 * Where one widget sits and how big it is.
 *
 * One record for both slot modes, because the fields a flow ignores are the ones
 * a placement needs and the other way round, and keeping them in separate
 * records is what produced three fields on the instance where at most one ever
 * meant anything.
 *
 * In a flow slot [weight] and the two sizes are read, as a share of the main
 * axis and as an upper bound. In a placement slot [anchor], the offset, the size
 * and [z] are read. Nothing is cleared when the slot changes mode: a slot
 * flipped and flipped back would otherwise cost the arrangement it had, from one
 * stray click.
 *
 * ## Units
 *
 * The offset and the size are in the unit the slot declares. [SlotContent.grid]
 * of 0 makes the unit one dp, which is free placement. A grid of N makes the
 * unit one cell of an N-column lattice, so the position survives a window
 * resize, which an absolute dp offset does not: an arrangement made wide is
 * clipped narrow, and one made narrow leaves dead margin wide.
 *
 * ## Anchor
 *
 * The offset is measured from [anchor], not from the top left. A widget parked
 * at the bottom right stays there when the window grows, which is the whole
 * reason a floating strip could never be expressed before. Unrecognised reads as
 * [TOP_START], so a corner a newer build knows degrades to the old meaning
 * rather than to nothing.
 */
@Serializable
data class Placement(
    val anchor: String = TOP_START,
    val x: Float = 0f,
    val y: Float = 0f,
    /** 0 means the widget's own size. */
    val width: Float = 0f,
    val height: Float = 0f,
    /** Paint order inside the slot. Higher draws in front. */
    val z: Int = 0,
    /** A share of a flow slot's main axis. 0 means natural size. Read only by a flow. */
    val weight: Float = 0f,
    /**
     * Space reserved AROUND the widget, in dp, applied by the slot wrapper rather
     * than by the widget's own plane. It lives here, on the record every widget
     * carries in both slot modes, so a widget that paints its own plane
     * (drawsOwnSurface) gets spacing too, which a plane-only setting could not
     * give it. Outer, so it never shrinks the plane: it offsets and reserves,
     * the way a margin does, not the way inner padding does.
     */
    val padding: SurfaceInsets = SurfaceInsets(),
    /**
     * Held where it is while the slot it sits in scrolls or is moved: a header that
     * stays at the top of a page, a button that stays in a map's corner. In a flow
     * it is taken out of the moving content and set at the start of the axis; in a
     * placement slot it is placed against the view, by its anchor, rather than
     * against the content. In a slot that does not move it changes nothing.
     */
    val pinned: Boolean = false,
) {
    companion object {
        const val TOP_START = "topStart"
        const val TOP_CENTER = "topCenter"
        const val TOP_END = "topEnd"
        const val CENTER_START = "centerStart"
        const val CENTER = "center"
        const val CENTER_END = "centerEnd"
        const val BOTTOM_START = "bottomStart"
        const val BOTTOM_CENTER = "bottomCenter"
        const val BOTTOM_END = "bottomEnd"

        /** Every anchor this build answers, in reading order. */
        val ANCHORS: List<String> = listOf(
            TOP_START, TOP_CENTER, TOP_END,
            CENTER_START, CENTER, CENTER_END,
            BOTTOM_START, BOTTOM_CENTER, BOTTOM_END,
        )
    }
}

/**
 * The anchor [value] names, or [Placement.TOP_START] when it names none.
 *
 * Case and surrounding space are forgiven because this parses a field a person
 * may have typed into by hand, the same way the fill of a surface does.
 */
fun parseAnchor(value: String): String {
    val v = value.trim()
    if (v.isEmpty()) return Placement.TOP_START
    return Placement.ANCHORS.firstOrNull { it.equals(v, ignoreCase = true) } ?: Placement.TOP_START
}

/** Horizontal share of [parseAnchor]: 0 at the start edge, 0.5 centred, 1 at the end. */
fun anchorHorizontalBias(anchor: String): Float = when (parseAnchor(anchor)) {
    Placement.TOP_START, Placement.CENTER_START, Placement.BOTTOM_START -> 0f
    Placement.TOP_CENTER, Placement.CENTER, Placement.BOTTOM_CENTER -> 0.5f
    else -> 1f
}

/**
 * Which way a drag has to move the stored offset for this anchor, per axis.
 *
 * An offset measured from an end edge is an inset, so pulling away from that edge
 * makes it larger. The renderer applies the same rule when it draws, from the same
 * bias, and the two have to agree or a widget walks backwards under the pointer.
 */
fun anchorDragSignX(anchor: String): Float = if (anchorHorizontalBias(anchor) > 0.5f) -1f else 1f

fun anchorDragSignY(anchor: String): Float = if (anchorVerticalBias(anchor) > 0.5f) -1f else 1f

/**
 * One axis of a placed widget's offset, held where at least [marginDp] of it
 * stays inside the slot.
 *
 * The renderer applies this as it draws and the editor applies it as it drags,
 * from the same function, because the two disagreeing is how a widget ends up
 * somewhere the pointer cannot reach: the drag stops writing past the edge, and
 * anything already past it is still drawn where it can be grabbed. The record
 * itself is left alone, so a slot that grows gives the arrangement back. A widget
 * that leaves the margin inside may still bleed the rest of itself past the edge,
 * which is what a full-bleed placement wants.
 *
 * The value is the offset in the record's own space, counted inward from the
 * anchor, for every anchor: the caller supplies the offset, not the already-signed
 * nudge, and the bias here turns one into the other. An offset counts from its
 * anchor, so the same number is a different place depending on the corner, and a
 * clamp written for the top left lets a centred one travel a whole slot width
 * before it notices. A degenerate slot, or one too small to hold the margins,
 * returns the value untouched rather than pinning it to zero.
 *
 * An infinite [slotDp] is the axis a slot scrolls along. It has a start and no
 * end, so a widget attached to the start is held off the start and nowhere else:
 * a page is as long as its furthest widget, and a widget far down it is reached by
 * scrolling, not pulled back up. Attached anywhere else it is left alone, because
 * the far edge it would count from is the page's own length.
 */
fun clampPlacementAxis(
    valueDp: Float,
    slotDp: Float,
    widgetDp: Float,
    bias: Float,
    marginDp: Float = GRAB_MARGIN_DP,
): Float {
    if (slotDp == Float.POSITIVE_INFINITY) {
        return if (bias == 0f) valueDp.coerceAtLeast(marginDp - widgetDp) else valueDp
    }
    if (slotDp <= 0f) return valueDp
    val base = bias * (slotDp - widgetDp)
    val lo = marginDp - widgetDp - base
    val hi = slotDp - marginDp - base
    if (lo > hi) return valueDp
    return if (bias > 0.5f) valueDp.coerceIn(-hi, -lo) else valueDp.coerceIn(lo, hi)
}

/** How much of a placed widget always stays inside its slot. */
const val GRAB_MARGIN_DP = 24f

/** Vertical share of [parseAnchor]: 0 at the top, 0.5 centred, 1 at the bottom. */
fun anchorVerticalBias(anchor: String): Float = when (parseAnchor(anchor)) {
    Placement.TOP_START, Placement.TOP_CENTER, Placement.TOP_END -> 0f
    Placement.CENTER_START, Placement.CENTER, Placement.CENTER_END -> 0.5f
    else -> 1f
}
