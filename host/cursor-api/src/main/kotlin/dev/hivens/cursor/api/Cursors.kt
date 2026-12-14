package dev.hivens.cursor.api

import java.util.ServiceLoader
/**
 * The shape the pointer wears, as the desktop draws it.
 *
 * NOT the look's cursor axis, which is a different thing wearing a similar word. That axis answers what a widget
 * SHOWS, in the toolkit's own terms, so an interface can bring a cursor of its own and draw it. This is the one the
 * windowing system draws, from the set the person's desktop theme supplies, and the launcher asks for it by meaning
 * rather than by picture: "this is text" rather than "an I-beam".
 *
 * Asking by meaning is what makes the person's own cursor theme work. A launcher that drew its own arrow would be a
 * launcher that ignored the theme they chose.
 */
interface Cursors {

    /**
     * The pointer wears [shape] from now on, over every window of this application.
     *
     * A provider that cannot draw a shape draws the nearest it has and says which in its own words. It never refuses
     * and never reports back, because there is nothing a caller could do with the answer: it asked for a meaning, and
     * choosing what stands in for a meaning this system has no picture for is the provider's whole job.
     */
    fun show(shape: CursorShape)

    /** Whether the pointer is drawn at all. Hidden is what a game-like interface does while it owns the pointer. */
    fun visible(visible: Boolean)

    companion object {

        /**
         * What gives the pointer its shape in this build, found on the class path, or null where the assembly brought nothing that does.
         *
         * The contract finds its own provider, the way the platform's and the window's do, so an application names
         * this contract and no provider of it. Null rather than a throw, because this is not something an
         * application cannot run without: an assembly that leaves it out simply does without, which is what every
         * caller of this already has to handle.
         */
        val found: Cursors? by lazy {
            ServiceLoader.load(Cursors::class.java, Cursors::class.java.classLoader).firstOrNull()
        }
    }
}

/**
 * What the pointer means where it is.
 *
 * The whole point of naming a meaning is that whoever asks for one says `Grab` and stops there. Which glyph that is,
 * whether the windowing system has it at all, and what stands in where it has not are the provider's business and
 * nobody else's. A caller that had to know any of it would be a caller carrying one system's quirk through every
 * screen that asks for a pointer.
 *
 * What goes in here, therefore, is a meaning that most systems answer outright and the rest have a NAMED stand-in for,
 * written down on the provider that stands it in. A meaning only one system has any answer for does not go in: the
 * others would then answer something arbitrary, the caller would think it asked for a meaning and got a guess, and
 * that is worse than the meaning not existing. Measured against the four: the eight per-side resize arrows are that
 * case, since only a Linux cursor theme carries all eight, so an edge is named by the LINE it runs along instead.
 *
 * [Default] is what anything unnamed falls back to.
 */
enum class CursorShape {
    Default,
    /** Over something that can be clicked through, a link or a button. */
    Pointer,
    /** Over text that can be selected or typed into. */
    Text,
    /** Something is happening and nothing can be done meanwhile. */
    Wait,
    /** Something is happening and the interface still answers. */
    Progress,
    Crosshair,
    /** Over something that can be dragged whole. */
    Move,
    /**
     * Over something that can be picked up: the open hand of a cursor theme.
     *
     * A hand and not the four arrows of [Move], which is a different thing said with a different picture: that one
     * says this moves, this one says you may take hold of it. A Linux theme, macOS and Android all have the pair, and
     * Windows has neither, so the stand-in is whatever the provider names.
     */
    Grab,
    /** While something is held and dragged: the closed hand. See [Grab]. */
    Grabbing,
    /** Over something a drop would not be taken by. */
    NotAllowed,
    ResizeHorizontal,
    ResizeVertical,
    /** The two diagonals, named by the corners they run between rather than by which way the arrow points. */
    ResizeNorthWestSouthEast,
    ResizeNorthEastSouthWest,
}
