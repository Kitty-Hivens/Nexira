package dev.hivens.look.cursor.api

import androidx.compose.ui.input.pointer.PointerIcon
import dev.hivens.cursor.api.CursorShape
import dev.hivens.cursor.compose.pointer

internal actual fun platformResize(edge: CursorEdge): PointerIcon = ICONS.getValue(edge)

/**
 * One pointer per edge, each naming the shape the host is to ask the desktop for.
 *
 * It used to build an AWT cursor of the matching kind, which worked only as long as something read that cursor's kind
 * back. Nothing does: the pointer goes to the host, the host asks the windowing system by meaning, and the desktop
 * draws the arrow from the theme the person chose. Naming the meaning outright is the same answer with no toolkit
 * between, which is what lets this axis compile without java.desktop.
 */
private val ICONS: Map<CursorEdge, PointerIcon> = CursorEdge.entries.associateWith { it.shape.pointer }

private val CursorEdge.shape: CursorShape
    get() = when (this) {
        CursorEdge.North, CursorEdge.South -> CursorShape.ResizeVertical
        CursorEdge.West, CursorEdge.East -> CursorShape.ResizeHorizontal
        CursorEdge.NorthWest, CursorEdge.SouthEast -> CursorShape.ResizeNorthWestSouthEast
        CursorEdge.NorthEast, CursorEdge.SouthWest -> CursorShape.ResizeNorthEastSouthWest
    }
