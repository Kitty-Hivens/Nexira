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

    /** The pointer wears [shape] from now on, over every window of this application. */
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
 * Deliberately the set every desktop has. A shape only one system draws would be a shape the others answer with
 * something arbitrary, and the launcher has no way to know which. [Default] is what anything unnamed falls back to.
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
    /** Over something a drop would not be taken by. */
    NotAllowed,
    ResizeHorizontal,
    ResizeVertical,
    /** The two diagonals, named by the corners they run between rather than by which way the arrow points. */
    ResizeNorthWestSouthEast,
    ResizeNorthEastSouthWest,
}
