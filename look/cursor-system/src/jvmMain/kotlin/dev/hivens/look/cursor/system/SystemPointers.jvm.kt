package dev.hivens.look.cursor.system

import androidx.compose.ui.input.pointer.PointerIcon
import dev.hivens.cursor.api.CursorShape
import dev.hivens.cursor.compose.pointer
import dev.hivens.look.cursor.api.CursorRole

internal actual fun systemPointers(): SystemPointers = DesktopPointers

/**
 * The desktop's pointers, each named by what it means and drawn by the desktop from the theme the person chose.
 *
 * Nothing here knows a picture, a theme or a windowing system, and that is the whole of it: the role becomes a meaning
 * and the meaning goes to the host, which asks the system. A role the system has no answer for is still asked for,
 * because what stands in for it is the host provider's to decide and this is not the place that knows.
 *
 * It used to load a pointer out of the X11 cursor theme itself, over a connection of its own, and hand the server's id
 * to a package private class of the toolkit, because a pointer was an AWT cursor back then and there was no other way
 * to put a theme's pointer in one. That cost the toolkit being started in a launcher that draws through SDL, a flag
 * opening `sun.awt.X11` in every launch profile, and libX11 and libXcursor bound by hand. It also stopped working the
 * day the window stopped being AWT's, since nothing asks AWT to set a cursor any more, and nobody noticed for a week.
 */
internal object DesktopPointers : SystemPointers {

    override fun pointer(role: CursorRole): PointerIcon = when (role) {
        CursorRole.Pressable, CursorRole.Disabled -> PointerIcon.Default
        CursorRole.Link -> PointerIcon.Hand
        CursorRole.Text -> PointerIcon.Text
        CursorRole.Draggable -> CursorShape.Grab.pointer
        CursorRole.Dragging -> CursorShape.Grabbing.pointer
        CursorRole.Refused -> CursorShape.NotAllowed.pointer
    }
}
