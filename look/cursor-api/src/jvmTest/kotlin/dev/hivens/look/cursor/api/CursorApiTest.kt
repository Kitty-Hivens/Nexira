package dev.hivens.look.cursor.api

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.input.pointer.PointerIcon
import dev.hivens.module.ApiVersion
import kotlinx.coroutines.Dispatchers
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CursorApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.lookCursorApi")) { "the build did not pass nexira.lookCursorApi" }
        assertEquals(CursorApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the cursor axis is answered in its own type with the base answers when none is chosen`() {
        assertEquals("cursor", Cursor.id)
        assertEquals(CursorApi.VERSION, Cursor.contract)
        assertEquals(CursorAnswers::class, Cursor.type)
        assertSame(CursorAnswers.BASE, Cursor.base)
    }

    @Test
    fun `every rule of the answers is filled by the builder and asked through Cursor`() {
        fun members(type: Class<*>) = type.declaredMethods
            .filter { Modifier.isPublic(it.modifiers) && !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
            .map { it.name.substringBefore('-').removePrefix("get").removePrefix("set").replaceFirstChar(Char::lowercaseChar) }
            .toSet()
        assertEquals(setOf("pointer", "resize"), members(CursorAnswers::class.java))
        assertEquals(setOf("pointer", "resize"), members(CursorAnswers.Builder::class.java))
        assertEquals(setOf("pointer", "resize", "label"), members(Cursor::class.java))
    }

    @Test
    fun `the base pointers are the arrow over a press, Compose's own over text and links, and nothing for dragging`() {
        val base = CursorAnswers.BASE
        assertSame(PointerIcon.Default, base.pointer(CursorRole.Pressable))
        assertSame(PointerIcon.Default, base.pointer(CursorRole.Disabled))
        assertSame(PointerIcon.Hand, base.pointer(CursorRole.Link))
        assertSame(PointerIcon.Text, base.pointer(CursorRole.Text))
        listOf(CursorRole.Draggable, CursorRole.Dragging, CursorRole.Refused).forEach { assertNull(base.pointer(it), "$it") }
    }

    /**
     * Every edge answers, the same pointer on every ask, and the two lines of a pair are not each other.
     *
     * Four answers over eight edges, because the contract the host draws through names a resize by the LINE it runs
     * along and not by which side was grabbed, so north and south ask for one thing. They always did: the platform's
     * eight arrows were matched back to those same four shapes before they ever reached the windowing system, so the
     * eight were eight objects meaning four things. What is checked here is what reaches a screen.
     */
    @Test
    fun `every edge has the platform's arrow, the same one on every ask, and the two lines are not each other`() {
        CursorEdge.entries.forEach { edge ->
            val arrow = assertNotNull(CursorAnswers.BASE.resize(edge), "$edge")
            assertSame(arrow, CursorAnswers.BASE.resize(edge), "$edge")
        }
        val lines = CursorEdge.entries.map { assertNotNull(CursorAnswers.BASE.resize(it)) }.toSet()
        assertEquals(4, lines.size, "the two axes and the two diagonals")
        listOf(
            CursorEdge.North to CursorEdge.South,
            CursorEdge.West to CursorEdge.East,
            CursorEdge.NorthWest to CursorEdge.SouthEast,
            CursorEdge.NorthEast to CursorEdge.SouthWest,
        ).forEach { (one, other) ->
            assertSame(CursorAnswers.BASE.resize(one), CursorAnswers.BASE.resize(other), "$one and $other run along one line")
        }
        assertTrue(CursorAnswers.BASE.resize(CursorEdge.North) != CursorAnswers.BASE.resize(CursorEdge.East))
        assertTrue(CursorAnswers.BASE.resize(CursorEdge.NorthWest) != CursorAnswers.BASE.resize(CursorEdge.NorthEast))
    }

    @Test
    fun `a rule left alone keeps that of the answers it is built over, and a role answered with null is left alone`() {
        val hand = CursorAnswers.build { pointer = { if (it == CursorRole.Pressable) PointerIcon.Hand else null } }
        assertSame(PointerIcon.Hand, hand.pointer(CursorRole.Pressable))
        assertNull(hand.pointer(CursorRole.Text), "answered with nothing, which is an answer")
        assertSame(CursorAnswers.BASE.resize(CursorEdge.East), hand.resize(CursorEdge.East))

        val over = CursorAnswers.build(over = hand) { resize = { PointerIcon.Crosshair } }
        assertSame(PointerIcon.Hand, over.pointer(CursorRole.Pressable))
        assertSame(PointerIcon.Crosshair, over.resize(CursorEdge.North))
    }

    @Test
    fun `outside any look a widget reads the base answers, and inside one what it provides`() {
        val own = CursorAnswers.build { pointer = { PointerIcon.Crosshair } }
        val seen = HashMap<String, PointerIcon?>()
        composeOnce {
            seen["outside"] = Cursor.pointer(CursorRole.Link)
            CompositionLocalProvider(Cursor.local provides own) { seen["inside"] = Cursor.pointer(CursorRole.Link) }
        }
        assertSame(PointerIcon.Hand, seen["outside"])
        assertSame(PointerIcon.Crosshair, seen["inside"])
    }
}

/** Composes [content] once, with nothing drawn, and disposes it. */
private fun composeOnce(content: @Composable () -> Unit) {
    val recomposer = Recomposer(Dispatchers.Unconfined)
    val composition = Composition(NothingApplier, recomposer)
    try {
        composition.setContent(content)
    } finally {
        composition.dispose()
        recomposer.cancel()
    }
}

private object NothingApplier : AbstractApplier<Unit>(Unit) {
    override fun insertTopDown(index: Int, instance: Unit) = Unit
    override fun insertBottomUp(index: Int, instance: Unit) = Unit
    override fun remove(index: Int, count: Int) = Unit
    override fun move(from: Int, to: Int, count: Int) = Unit
    override fun onClear() = Unit
}
