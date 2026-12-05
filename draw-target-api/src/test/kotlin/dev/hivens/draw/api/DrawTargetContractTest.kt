package dev.hivens.draw.api

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * What the contract may name. Skia is allowed here and nowhere below it, which is the whole point of the rule: a
 * provider's own library stays inside the provider, while the medium everything is drawn in is shared on purpose.
 */
class DrawTargetContractTest {

    private val contract = listOf(DrawTarget::class.java, DrawTargets::class.java)

    /**
     * Read from the GENERIC signature, not from the erased one. A method taking `(Canvas) -> Unit` erases to a
     * `Function1` and the type inside it disappears, so a check over erased parameters would pass a contract that
     * hands SDL's own struct through a lambda.
     */
    private fun typesNamed(): List<String> = contract.flatMap { type ->
        type.declaredMethods.map { it.toGenericString() }
    }

    /** SDL, LWJGL and AWT are one windowing system's way of doing what another does differently. Not in a contract. */
    @Test
    fun `no provider's own library reaches the contract`() {
        val foreign = listOf("org.lwjgl", "java.awt", "sdl")
        val wrong = typesNamed().filter { signature -> foreign.any { signature.contains(it, ignoreCase = true) } }
        assertTrue(wrong.isEmpty(), "the drawing contract names $wrong")
    }

    /**
     * And Skia IS named, deliberately. If this ever stops being true the contract has started handing back a number
     * and hoping, which is the shape that would make a second provider impossible to write against it.
     */
    @Test
    fun `the medium drawn in is named rather than hidden behind a number`() {
        assertTrue(
            typesNamed().any { it.contains("org.jetbrains.skia") },
            "a drawing contract that names nothing to draw into cannot be answered",
        )
    }

    /** A target says the size it draws at, so whatever draws does not have to ask the window separately. */
    @Test
    fun `a target carries its own size`() {
        val names = DrawTarget::class.java.declaredMethods.map { it.name }
        assertTrue("getWidth" in names && "getHeight" in names, "a target that does not know its size has $names")
    }
}
