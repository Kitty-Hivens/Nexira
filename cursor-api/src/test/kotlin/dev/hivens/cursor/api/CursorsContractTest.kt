package dev.hivens.cursor.api

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * What the cursor contract may name, and the line it must not cross.
 *
 * The launcher asks for a cursor by MEANING, never by picture. A contract that carried an image would be a launcher
 * drawing its own arrow over the one the person chose in their desktop's settings, which is the opposite of what a
 * system cursor is for.
 */
class CursorsContractTest {

    private fun typesNamed(): List<String> = Cursors::class.java.declaredMethods.map { it.toGenericString() }

    @Test
    fun `no provider's own library and nothing that draws reaches the contract`() {
        val foreign = listOf(
            "org.lwjgl", "java.awt", "sdl", "androidx.compose", "org.jetbrains.skia",
            "dev.hivens.toolkit", "dev.hivens.draw", "dev.hivens.widget",
        )
        val wrong = typesNamed().filter { signature -> foreign.any { signature.contains(it, ignoreCase = true) } }
        assertTrue(wrong.isEmpty(), "the cursor contract names $wrong")
    }

    /** By meaning, from a closed set, not by picture. */
    @Test
    fun `a cursor is asked for by what it means`() {
        val asking = Cursors::class.java.declaredMethods.single { it.name == "show" }
        assertTrue(
            asking.parameterTypes.single() == CursorShape::class.java,
            "show takes ${asking.parameterTypes.toList()}, which lets a launcher draw over the person's own theme",
        )
    }

    /** Hiding it is the other half: a game-like interface owns the pointer and draws its own. */
    @Test
    fun `the pointer can be hidden`() {
        assertTrue("visible" in Cursors::class.java.declaredMethods.map { it.name })
    }
}
