package dev.hivens.module.loader

import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The launcher's own host layer, read out of its real artifacts.
 *
 * Every other test here builds its jars, which proves the loader and nothing about the modules. This one points it
 * at what the build actually produced and asks whether the thing resolves: whether every contract has a provider,
 * whether anything waits, and in what order they would start. It is the difference between "a loader works" and
 * "these are modules".
 *
 * Opt-in, because it needs those artifacts built first:
 *
 * ```
 * ./gradlew :platform-api:jvmJar :window-api:jvmJar <every other :x:jar>
 * ./gradlew :module-loader:test --tests '*HostLayerGraphTest' -Dnexira.modules=/path/to/the/jars -i
 * ```
 */
class HostLayerGraphTest {

    @Test
    fun `every contract of the host layer has a provider, and nothing waits`() {
        val at = System.getProperty("nexira.modules")?.let(Path::of)?.takeIf { it.isDirectory() } ?: return

        val loaded = Modules.read(Modules.artifactsIn(at))

        println("artifacts: ${loaded.found.size}, modules: ${loaded.modules.size}, unreadable: ${loaded.broken.size}")
        loaded.graph.order.forEachIndexed { at, id -> println("  ${at + 1}. $id") }
        loaded.broken.forEach { println("  unreadable: ${it.at.fileName}: ${it.why}") }
        loaded.graph.waiting.forEach { (id, why) -> println("  waiting: $id: $why") }

        assertTrue(loaded.broken.isEmpty(), "artifacts that mean to be modules and are not readable as ones")
        assertTrue(loaded.modules.isNotEmpty(), "nothing in $at says it is a module")
        assertEquals(emptyMap(), loaded.graph.waiting, "a module of the launcher's own host layer does not load")

        // Each contract answered by exactly the provider meant to answer it. Named one by one rather than counted,
        // because a count passes while two contracts quietly share one provider.
        val expected = mapOf(
            "nexira.platform" to "nexira.platform.sdl",
            "nexira.window" to "nexira.window.sdl",
            "nexira.draw" to "nexira.draw.gl",
            "nexira.toolkit" to "nexira.toolkit.compose",
            "nexira.textinput" to "nexira.textinput.sdl",
            "nexira.input" to "nexira.input.sdl",
            "nexira.clipboard" to "nexira.clipboard.sdl",
            "nexira.cursor" to "nexira.cursor.sdl",
            "nexira.filedialog" to "nexira.filedialog.sdl",
        )
        expected.forEach { (contract, provider) ->
            assertEquals(provider, loaded.graph.providerOf(contract), "$contract is answered by the wrong module")
        }

        // A provider starts after the contract it answers, which is the one ordering that has to hold.
        val order = loaded.graph.order
        expected.values.forEach { provider ->
            val manifest = loaded.modules.first { it.manifest.id == provider }.manifest
            manifest.requires.keys.forEach { needed ->
                val before = loaded.graph.providerOf(needed)
                if (before != null && before != provider) {
                    assertTrue(order.indexOf(before) < order.indexOf(provider), "$provider starts before $before, which it requires")
                }
            }
        }
    }
}
