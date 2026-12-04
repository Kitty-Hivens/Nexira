package dev.hivens.platform.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What the contract promises, held to by reading it rather than by running a windowing system: that an event says
 * which window it is about, that the two events with no window say so, and that nothing in the vocabulary comes from
 * a provider's own library.
 */
class PlatformContractTest {

    private val window = WindowHandle(7)

    @Test
    fun `what the whole process is told names no window, and the rest name one`() {
        assertNull(PlatformEvent.QuitRequested.window)
        assertNull(PlatformEvent.DisplaysChanged.window)
        assertEquals(window, PlatformEvent.CloseRequested(window).window)
        assertEquals(window, PlatformEvent.Resized(window, 800, 600).window)
        assertEquals(window, PlatformEvent.TextCommitted(window, "привет").window)
    }

    /**
     * The one rule that keeps the providers apart. An event type that named SDL, LWJGL or AWT would make every other
     * provider compile against that library to read it, and the split would be a split in name only.
     */
    @Test
    fun `no event carries a type from a provider's own library`() {
        val foreign = listOf("org.lwjgl", "org.jetbrains.skia", "java.awt", "androidx.compose", "sdl")
        val members = PlatformEvent::class.java.permittedSubclasses.orEmpty()
            .flatMap { subclass -> subclass.declaredFields.map { it.type.name } + subclass.declaredMethods.map { it.returnType.name } }
        val wrong = members.filter { name -> foreign.any { name.startsWith(it, ignoreCase = true) } }
        assertTrue(wrong.isEmpty(), "the event vocabulary names $wrong")
    }

    @Test
    fun `a key nobody named is Unknown rather than a number`() {
        assertTrue(PlatformKey.entries.contains(PlatformKey.Unknown))
        assertEquals("Unknown", PlatformKey.Unknown.name)
    }

    @Test
    fun `modifiers default to nothing held`() {
        assertEquals(Modifiers(shift = false, control = false, alt = false, meta = false), Modifiers.none)
    }
}
