package dev.hivens.cursor.compose

import androidx.compose.ui.input.pointer.PointerIcon
import dev.hivens.cursor.api.CursorShape

/**
 * A pointer that names what it MEANS, for an interface written in Compose to ask the cursor contract through.
 *
 * Compose carries the pointer over a widget as a [PointerIcon], which is an interface, and the implementation it ships
 * on the desktop wraps a `java.awt.Cursor`. That wrapper is what the launcher used to speak through, and it cannot
 * carry the question: an AWT cursor has fourteen kinds, the contract has twelve shapes, and two of the shapes a drag
 * needs are among the ones AWT has no kind for. So a pointer of our own says the shape outright, and nothing between
 * the widget and the windowing system has to guess it from a picture.
 *
 * Compared by the shape it names, like every other pointer here, because Compose asks whether the pointer changed
 * before it sets one and a new instance per frame would be a cursor set per frame.
 */
data class ShapePointer(val shape: CursorShape) : PointerIcon

/**
 * A pointer that asks for no pointer at all: while this is asked for, the system draws none.
 *
 * Its own thing rather than a shape, because it is a different question. A shape asks what the pointer looks like and
 * the contract answers [dev.hivens.cursor.api.Cursors.show]. This asks whether there is one, which is
 * [dev.hivens.cursor.api.Cursors.visible], and a drag that stands a picture of its own where the pointer was needs
 * exactly that. Before this, the one place that wanted it built an empty 16 by 16 image into a custom AWT cursor
 * through the toolkit, which is a toolkit started to draw nothing.
 */
data object NoPointer : PointerIcon

/** The pointer that asks the desktop for [this], the same instance on every ask. */
val CursorShape.pointer: PointerIcon get() = POINTERS.getValue(this)

/**
 * What [icon] asks the desktop for, or null where it asks for something this cannot name.
 *
 * Null is the honest answer and not a failure: a pointer somebody built out of their own picture carries no meaning to
 * ask the system for, and whoever reads this decides what to do with that.
 */
fun shapeOf(icon: PointerIcon): CursorShape? = (icon as? ShapePointer)?.shape

/** One pointer per shape, made once: see [ShapePointer] on why a fresh instance per ask would cost a cursor per frame. */
private val POINTERS: Map<CursorShape, PointerIcon> = CursorShape.entries.associateWith { ShapePointer(it) }
