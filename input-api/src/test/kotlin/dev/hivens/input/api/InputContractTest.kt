package dev.hivens.input.api

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * What the input contract may name, and what it has to offer.
 *
 * The thing worth guarding here is the split from the platform's events. This answers what IS and commands the
 * pointer; the pump says what happened. A contract that drifted into carrying events would make two things report the
 * same keyboard, and the two would disagree on the frame they disagreed.
 */
class InputContractTest {

    private val contract = listOf(Input::class.java, Pointer::class.java)

    /** Read from the GENERIC signature: a type inside a lambda erases away, and an erased check would pass it. */
    private fun typesNamed(): List<String> = contract.flatMap { type ->
        type.declaredMethods.map { it.toGenericString() }
    }

    @Test
    fun `no provider's own library and nothing that draws reaches the contract`() {
        val foreign = listOf(
            "org.lwjgl", "java.awt", "sdl", "androidx.compose", "org.jetbrains.skia",
            "dev.hivens.toolkit", "dev.hivens.draw",
        )
        val wrong = typesNamed().filter { signature -> foreign.any { signature.contains(it, ignoreCase = true) } }
        assertTrue(wrong.isEmpty(), "the input contract names $wrong")
    }

    /**
     * No event type reaches it. The pump is where something happened is reported, once and in order, and a second
     * place reporting the same thing is a second place to disagree with the first.
     */
    @Test
    fun `the contract answers what is, and reports no event`() {
        val wrong = typesNamed().filter { it.contains("PlatformEvent") }
        assertTrue(wrong.isEmpty(), "the input contract carries events: $wrong")
    }

    /**
     * Taking the pointer has to be undoable, or an interface that took it owns the person's mouse until it quits.
     *
     * Names are cut at their first dash throughout. A method taking an inline value class, which `WindowHandle` is,
     * is mangled on the JVM with a hash of its signature, so `capture` is really `capture-c0YQ_JM`. Matching on a
     * prefix instead would pair `capture` with `captured` and find two where one was asked for.
     */
    @Test
    fun `the pointer can be taken and given back, and asked about`() {
        val names = Input::class.java.declaredMethods.map { it.name.substringBefore('-') }.toSet()
        assertTrue("capture" in names && "captured" in names, "the contract offers $names")
        val capture = Input::class.java.declaredMethods.single { it.name.substringBefore('-') == "capture" }
        assertTrue(
            Boolean::class.javaPrimitiveType in capture.parameterTypes,
            "capture does not say whether it is taking or giving back, so it has no way back",
        )
    }
}
