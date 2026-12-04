package dev.hivens.clipboard.api

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * What the clipboard contract may name, which is almost nothing.
 *
 * It is the smallest contract in the host layer and that is the point: every system carries more than text and each
 * spells the rest differently, so a contract that tried to carry all of it would be shaped by whichever system was
 * looked at first. The day the launcher copies a picture is the day to say what a picture is here.
 */
class ClipboardContractTest {

    private fun typesNamed(): List<String> = Clipboard::class.java.declaredMethods.map { it.toGenericString() }

    @Test
    fun `no provider's own library and nothing that draws reaches the contract`() {
        val foreign = listOf(
            "org.lwjgl", "java.awt", "sdl", "androidx.compose", "org.jetbrains.skia",
            "dev.hivens.toolkit", "dev.hivens.draw", "dev.hivens.widget",
        )
        val wrong = typesNamed().filter { signature -> foreign.any { signature.contains(it, ignoreCase = true) } }
        assertTrue(wrong.isEmpty(), "the clipboard contract names $wrong")
    }

    /**
     * Asking IS separate from fetching, and has to be. The clipboard belongs to whichever application filled it, so
     * reading it is a round trip to that application: a paste button deciding whether to look enabled must not make
     * one on every frame.
     */
    @Test
    fun `whether there is text can be asked without fetching it`() {
        val names = Clipboard::class.java.declaredMethods.map { it.name }.toSet()
        assertTrue(names.containsAll(setOf("text", "put", "hasText")), "the contract offers $names")
        val asking = Clipboard::class.java.declaredMethods.single { it.name == "hasText" }
        assertTrue(asking.returnType == Boolean::class.javaPrimitiveType, "asking answers ${asking.returnType}")
    }
}
