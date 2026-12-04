package dev.hivens.toolkit.api

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * What the toolkit contract may name.
 *
 * Stricter than the other host contracts by one entry, and that entry is the point: Compose is a graphics stack, and
 * this is the contract that exists so the stack can be another one. A `@Composable` reaching this file would make the
 * contract answerable by Compose alone, which is the shape it was written to avoid.
 */
class ToolkitContractTest {

    private val contract = listOf(Toolkit::class.java, ToolkitRoot::class.java, CaretArea::class.java)

    /**
     * Read from the GENERIC signature. A member typed as a lambda over a provider's struct erases to `Function1` and
     * the type inside it disappears, so an erased check passes exactly what it exists to stop.
     */
    private fun typesNamed(): List<String> = contract.flatMap { type ->
        type.declaredMethods.map { it.toGenericString() } + type.declaredFields.map { it.toGenericString() }
    }

    @Test
    fun `no graphics stack and no windowing system reaches the contract`() {
        val foreign = listOf("androidx.compose", "org.jetbrains.skia", "org.lwjgl", "java.awt", "sdl")
        val wrong = typesNamed().filter { signature -> foreign.any { signature.contains(it, ignoreCase = true) } }
        assertTrue(wrong.isEmpty(), "the toolkit contract names $wrong")
    }

    /**
     * What a stack is given to draw crosses as a type parameter, so a provider says what it takes and the pairing is
     * checked where it is made. A contract that named the content would have one answer forever.
     */
    @Test
    fun `what is drawn crosses as a type parameter rather than a named type`() {
        val parameters = Toolkit::class.java.typeParameters.map { it.name }
        assertTrue(parameters.size == 1, "a toolkit says what it is given to draw, and this one says $parameters")
    }

    /**
     * The root takes the platform's own events. A toolkit that declared an event vocabulary of its own would be a
     * second translation between the pump and the tree, and a second place for a press to go missing.
     */
    @Test
    fun `the root takes the platform's events rather than a vocabulary of its own`() {
        val deliver = ToolkitRoot::class.java.declaredMethods.single { it.name == "deliver" }
        assertTrue(
            deliver.parameterTypes.single().name == "dev.hivens.platform.api.PlatformEvent",
            "the root takes ${deliver.parameterTypes.toList()}",
        )
    }
}
