package dev.hivens.textinput.api

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * What the text input contract may name.
 *
 * Stricter than it looks: what DRIVES this is whatever draws, so the easy shape would have been to take a toolkit's
 * root, or a scene, or a text field. Then a text input provider could only be written against one way of drawing, and
 * the launcher's own pixel interface could not use it. It takes a window and a rectangle instead, both of them the
 * platform's own words.
 */
class TextInputContractTest {

    private val contract = listOf(TextInput::class.java)

    /** Read from the GENERIC signature: a type inside a lambda erases away, and an erased check would pass it. */
    private fun typesNamed(): List<String> = contract.flatMap { type ->
        type.declaredMethods.map { it.toGenericString() }
    }

    @Test
    fun `no provider's own library reaches the contract`() {
        val foreign = listOf("org.lwjgl", "java.awt", "sdl", "androidx.compose", "org.jetbrains.skia")
        val wrong = typesNamed().filter { signature -> foreign.any { signature.contains(it, ignoreCase = true) } }
        assertTrue(wrong.isEmpty(), "the text input contract names $wrong")
    }

    /** Nothing about drawing, although what drives this is what draws. See the class note. */
    @Test
    fun `nothing that draws reaches the contract`() {
        val drawing = listOf("dev.hivens.toolkit", "dev.hivens.draw", "scene", "widget")
        val wrong = typesNamed().filter { signature -> drawing.any { signature.contains(it, ignoreCase = true) } }
        assertTrue(wrong.isEmpty(), "the text input contract names $wrong, so only one way of drawing could use it")
    }

    /**
     * Both halves exist: a switch with only an on is one a window can never get out of.
     *
     * The name is cut at its first dash. A method taking an inline value class, which `WindowHandle` is, is mangled
     * on the JVM with a hash of its signature, so `start` is really `start-c0YQ_JM` and an exact match finds neither.
     */
    @Test
    fun `typing can be turned both on and off`() {
        val names = TextInput::class.java.declaredMethods.map { it.name.substringBefore('-') }.toSet()
        assertTrue("start" in names && "stop" in names, "the contract offers $names")
    }
}
