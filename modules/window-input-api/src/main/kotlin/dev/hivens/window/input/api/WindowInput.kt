package dev.hivens.window.input.api

import androidx.compose.ui.geometry.Offset
import dev.hivens.services.HostApi
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Something a person did with a key, a button or the system's back that nothing focused in the window took, nothing under
 * the pointer took for a press, and the window's dismiss stack did not close anything with. Whoever takes it from
 * [WindowInput] decides what it means.
 */
sealed interface InputEvent {
    /** Whether a modal layer holds the window, so what acts on what it blocks is to leave this alone. */
    val modal: Boolean

    /**
     * A key going [down] or up, by its [name] and the modifiers held with it. Names are lower case: a letter or digit as
     * itself, `f1` to `f24`, `escape`, `enter`, `tab`, `space`, `backspace`, `delete`, `insert`, `home`, `end`,
     * `pageup`, `pagedown`, `up`, `down`, `left`, `right`. A key outside them is not told.
     */
    data class Key(
        val name: String,
        val down: Boolean,
        val ctrl: Boolean = false,
        val shift: Boolean = false,
        val alt: Boolean = false,
        val meta: Boolean = false,
        override val modal: Boolean = false,
    ) : InputEvent

    /**
     * A pointer button pressed, by its [name]: `back` and `forward`, the thumb buttons, wherever the pointer is, and
     * `primary`, `secondary` and `middle` where nothing drawn under the pointer took the press. A finger is `primary` as it
     * lands, and `secondary` once it has been held there and nobody took the first.
     * [at] is where the pointer was, in dp from the window's top left, null where the host does not know.
     */
    data class Button(val name: String, override val modal: Boolean = false, val at: Offset? = null) : InputEvent

    /** The system's back, a phone's gesture or button. */
    data class Back(override val modal: Boolean = false) : InputEvent
}

/**
 * The input a window has left, see [InputEvent]. Every taker is asked, the one that started taking last
 * first, until one takes what came.
 */
interface WindowInput {
    /** Asks [taker] of every input from now until the handle is closed. It answers whether it took what it was given. */
    fun take(taker: (InputEvent) -> Boolean): AutoCloseable
}

/** A window's input as its host feeds it. Taken and fed from any thread. */
class WindowInputs : WindowInput {
    private val takers = CopyOnWriteArrayList<(InputEvent) -> Boolean>()

    override fun take(taker: (InputEvent) -> Boolean): AutoCloseable {
        takers.add(0, taker)
        return AutoCloseable { takers.remove(taker) }
    }

    /** Hands [event] to the takers in turn and answers whether one took it. */
    @HostApi
    fun deliver(event: InputEvent): Boolean = takers.any { it(event) }
}
