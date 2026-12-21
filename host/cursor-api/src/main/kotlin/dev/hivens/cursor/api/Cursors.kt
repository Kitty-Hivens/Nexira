package dev.hivens.cursor.api

import java.util.ServiceLoader

/**
 * The system pointer shape, drawn by the windowing system from the user's cursor theme and requested by meaning
 * ([CursorShape]), not by picture. Not the look's cursor axis, which maps a widget's role to a shape.
 */
interface Cursors {

    /**
     * Sets the pointer shape over every window of the application. Where the system has no such shape, the provider
     * uses the closest one it names. No result is reported.
     */
    fun show(shape: CursorShape)

    /** Shows or hides the pointer. */
    fun visible(visible: Boolean)

    companion object {

        /** The provider on the class path, or null where the assembly brings none. Callers handle null. */
        val found: Cursors? by lazy {
            ServiceLoader.load(Cursors::class.java, Cursors::class.java.classLoader).firstOrNull()
        }
    }
}

/**
 * What the pointer means at its position. The provider picks the glyph and any substitute.
 *
 * A meaning is added only when most systems have it and the provider names a substitute for the rest. Resizing is
 * named by the line it runs along, since only Linux cursor themes have all eight per-side arrows. Anything unnamed uses
 * [Default].
 */
enum class CursorShape {
    Default,
    /** Over a link or a button. */
    Pointer,
    /** Over selectable or editable text. */
    Text,
    /** Busy, and the interface does not respond. */
    Wait,
    /** Busy, and the interface still responds. */
    Progress,
    Crosshair,
    /** Over something that moves when dragged (four arrows). */
    Move,
    /** Over something that can be picked up (open hand). Windows has no such cursor, the provider names a substitute. */
    Grab,
    /** While something is held and dragged (closed hand). See [Grab]. */
    Grabbing,
    /** Over a place that does not accept a drop. */
    NotAllowed,
    ResizeHorizontal,
    ResizeVertical,
    /** Diagonal resizing, named by the corners the line runs between. */
    ResizeNorthWestSouthEast,
    ResizeNorthEastSouthWest,
}
