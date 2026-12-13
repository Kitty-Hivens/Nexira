package dev.hivens.toolkit.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerIcon
import dev.hivens.cursor.api.CursorShape
import dev.hivens.platform.api.PlatformKey
import dev.hivens.cursor.compose.pointer
import dev.hivens.platform.api.PointerButton
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The tables, read without a window.
 *
 * Worth a test of its own because a key table is where a silent mistake lives: a wrong entry draws nothing, throws
 * nothing and is only found by somebody pressing that key and nothing happening.
 */
class ComposeKeysTest {

    /** A key the platform names and the table forgot would arrive as a letter nobody pressed. */
    @Test
    fun `every key the platform names has a Compose key, and only Unknown is unknown`() {
        val wrong = PlatformKey.entries.filter { it != PlatformKey.Unknown && composeKey(it) == Key.Unknown }
        assertTrue(wrong.isEmpty(), "these keys fall through to Unknown: $wrong")
        assertEquals(Key.Unknown, composeKey(PlatformKey.Unknown))
    }

    /** Two platform keys mapping to one Compose key would make one of them act as the other. */
    @Test
    fun `no two keys land on the same Compose key, apart from the modifier sides`() {
        val mapped = PlatformKey.entries.filter { it != PlatformKey.Unknown }.map { composeKey(it) }
        assertEquals(mapped.size, mapped.toSet().size, "two platform keys share a Compose key")
    }

    @Test
    fun `the letters and the digits are themselves and not each other`() {
        assertEquals(Key.A, composeKey(PlatformKey.A))
        assertEquals(Key.Z, composeKey(PlatformKey.Z))
        assertEquals(Key.Zero, composeKey(PlatformKey.Digit0))
        assertEquals(Key.Nine, composeKey(PlatformKey.Digit9))
    }

    /** Middle is Compose's Tertiary, which is the one name in the table that is not the same word. */
    @Test
    fun `every pointer button has a Compose button`() {
        val mapped = PointerButton.entries.map { composeButton(it) }
        assertEquals(mapped.size, mapped.toSet().size, "two buttons share a Compose button")
    }

    /**
     * The pointers Compose itself hands out, which is what a widget asking for a hand or a text bar ends up with.
     *
     * Worth naming one by one: this whole table used to be an empty method body, so every pointer in the launcher
     * came out as the plain arrow and nothing said so.
     */
    @Test
    fun `the pointers Compose hands out are asked for by the meaning they have`() {
        assertEquals(CursorShape.Default, cursorShape(PointerIcon.Default))
        assertEquals(CursorShape.Pointer, cursorShape(PointerIcon.Hand))
        assertEquals(CursorShape.Text, cursorShape(PointerIcon.Text))
        assertEquals(CursorShape.Crosshair, cursorShape(PointerIcon.Crosshair))
    }

    /**
     * Every shape the contract has, asked for and read back.
     *
     * The whole table rather than a few: this is the vocabulary the launcher asks the windowing system in, and an
     * entry that fell through would draw the plain arrow and say nothing. The two that matter most are the ones no
     * AWT cursor kind exists for, a refusal and progress, which is why the pointer carries the shape itself now.
     */
    @Test
    fun `every shape asked for by meaning comes back as itself`() {
        CursorShape.entries.forEach { shape -> assertEquals(shape, cursorShape(shape.pointer), "$shape") }
    }

    /**
     * A pointer this cannot name falls back to the ordinary one rather than to a guess.
     *
     * An interface may carry a pointer of its own, drawn from a picture, and the windowing system is asked for a
     * shape by MEANING: there is no meaning to pass on, so there is nothing to ask for.
     */
    @Test
    fun `a pointer with no meaning to ask for comes out as the ordinary one`() {
        val ours = object : PointerIcon {}
        assertEquals(CursorShape.Default, cursorShape(ours))
    }

    /**
     * No AWT type is named by the table, which is the point of it carrying the shape rather than reading a cursor.
     *
     * Checked by reading the signatures rather than by trusting the imports: this file is where a `java.awt.Cursor`
     * would come back first, and it would come back compiling and passing every other test here.
     */
    @Test
    fun `the tables name nothing of AWT`() {
        val signatures = Class.forName("dev.hivens.toolkit.compose.ComposeKeysKt").declaredMethods
            .map { it.toGenericString() }
        assertTrue(signatures.none { it.contains("java.awt", ignoreCase = true) }, "the tables name an AWT type")
    }
}
