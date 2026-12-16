package dev.hivens.ui.host

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.jupiter.api.Tag

/**
 * Every host contract this application runs on is answered by a provider on its own class path.
 *
 * The contracts find their providers themselves, as a service of the contract interface, so nothing in the launcher
 * names a windowing library any more. What that costs is a failure nobody sees until the thing runs: a provider
 * renamed, a service file left out of a module, a jar that never reached the assembly, and the contract answers
 * nothing. A compiler cannot catch any of it, because naming the contract is all the code does.
 *
 * So the declarations are read off the class path here, where the assembly is, rather than the providers being made:
 * making one starts the windowing system, which a unit test has no business doing. The manifest half of the same
 * question, which module provides which contract, is `HostLayerGraphTest` in the module loader.
 */
@Tag("integration")
class HostProvidersTest {

    private val expected = mapOf(
        "dev.hivens.platform.api.Platform" to "dev.hivens.platform.sdl.SdlPlatform",
        "dev.hivens.window.api.Windows" to "dev.hivens.window.sdl.SdlWindows",
        "dev.hivens.textinput.api.TextInput" to "dev.hivens.textinput.sdl.SdlTextInput",
        "dev.hivens.cursor.api.Cursors" to "dev.hivens.cursor.sdl.SdlCursors",
        "dev.hivens.clipboard.api.Clipboard" to "dev.hivens.clipboard.sdl.SdlClipboard",
        "dev.hivens.filedialog.api.FileDialogs" to "dev.hivens.filedialog.sdl.SdlFileDialogs",
        // The pad and the stick are not here: this application takes none, so it brings no provider of the input
        // contract, and a list naming one would be a claim about an assembly other than this.
    )

    @Test
    fun `every contract names exactly the provider this assembly brought`() {
        expected.forEach { (contract, provider) ->
            val declared = javaClass.classLoader.getResource("META-INF/services/$contract")?.readText()
            assertNotNull(declared, "nothing on the class path declares a provider of $contract")
            val named = declared.lineSequence().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.toList()
            assertEquals(listOf(provider), named, "$contract is answered by the wrong provider")
        }
    }

    @Test
    fun `each provider named is on the class path and answers the contract`() {
        expected.forEach { (contract, provider) ->
            val answered = Class.forName(contract)
            val answering = Class.forName(provider)
            assertEquals(true, answered.isAssignableFrom(answering), "$provider does not answer $contract")
        }
    }
}
