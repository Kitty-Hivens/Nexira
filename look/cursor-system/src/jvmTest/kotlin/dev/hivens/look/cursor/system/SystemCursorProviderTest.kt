package dev.hivens.look.cursor.system

import androidx.compose.ui.input.pointer.PointerIcon
import dev.hivens.cursor.api.CursorShape
import dev.hivens.cursor.compose.shapeOf
import dev.hivens.look.cursor.api.Cursor
import dev.hivens.look.cursor.api.CursorAnswers
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.cursor.api.CursorEdge
import dev.hivens.look.cursor.api.CursorRole
import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The system provider answers the cursor axis with a meaning per role, and leaves the picture to the desktop. */
class SystemCursorProviderTest {

    @Test
    fun `it answers the cursor axis as the system family, offers itself by its id, and is named in every language the module ships`() {
        assertEquals(Cursor.id, SystemCursorProvider.axis)
        assertEquals("system", SystemCursorProvider.family)
        assertEquals(CursorApi.VERSION, SystemCursorProvider.contract)
        assertNull(SystemCursorProvider.basedOn)
        assertEquals(ApiVersion(1, 0), CursorSystemModule.version)
        assertEquals(listOf<Any>(SystemCursorProvider), CursorSystemModule.contributions)
        assertTrue(CursorSystemModule.strings.tables.values.all { SystemCursorProvider.label in it && CursorSystemModule.name in it })
    }

    @Test
    fun `what is pressed is under the arrow, usable or not`() {
        assertSame(PointerIcon.Default, DesktopPointers.pointer(CursorRole.Pressable))
        assertSame(PointerIcon.Default, DesktopPointers.pointer(CursorRole.Disabled))
        assertSame(PointerIcon.Hand, DesktopPointers.pointer(CursorRole.Link))
        assertSame(PointerIcon.Text, DesktopPointers.pointer(CursorRole.Text))
    }

    /**
     * The three roles the toolkit has no pointer of its own for are asked of the system BY MEANING.
     *
     * Which glyph each is, and what stands in where the windowing system has none, is the host provider's to answer.
     * This used to read the two hands out of the X11 cursor theme here, by name, which made a look provider the place
     * that knew about themes, display connections and one windowing system in particular.
     */
    @Test
    fun `holding something, dragging it and being refused are asked of the system by meaning`() {
        assertEquals(CursorShape.Grab, shapeOf(DesktopPointers.pointer(CursorRole.Draggable)))
        assertEquals(CursorShape.Grabbing, shapeOf(DesktopPointers.pointer(CursorRole.Dragging)))
        assertEquals(CursorShape.NotAllowed, shapeOf(DesktopPointers.pointer(CursorRole.Refused)))
    }

    /** Asked while drawing, so each role answers one pointer and the same one. */
    @Test
    fun `a role answers the same pointer on every ask`() {
        CursorRole.entries.forEach { role ->
            assertSame(DesktopPointers.pointer(role), DesktopPointers.pointer(role), "$role")
        }
    }

    @Test
    fun `an edge has the platform's arrow`() {
        CursorEdge.entries.forEach { assertSame(CursorAnswers.BASE.resize(it), SystemCursorProvider.ANSWERS.resize(it)) }
    }
}
