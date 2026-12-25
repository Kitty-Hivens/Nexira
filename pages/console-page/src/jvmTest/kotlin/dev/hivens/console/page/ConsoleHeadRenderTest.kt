package dev.hivens.console.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.hivens.console.api.ConsoleSettings
import dev.hivens.i18n.api.Strings
import dev.hivens.module.api.ModuleStrings
import java.text.MessageFormat
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * The head of the console on a phone held upright, 1080 by 2400 at density 2.5: what does not fit one line goes to the next,
 * and nothing in it is squeezed or runs off the edge.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class ConsoleHeadRenderTest {

    /** The module's own Russian words, read as the language module would serve them. */
    private val strings: Strings = object : Strings {
        private val table = ModuleStrings.resources(ConsolePageModule::class.java, ConsolePageModule.ID).tables.getValue("ru")
        override val namespace = ConsolePageModule.ID
        override val language = "ru"
        override val locale: Locale = Locale.forLanguageTag("ru")
        override fun text(key: String, vararg args: Any?): String = table[key]?.let { MessageFormat(it, locale).format(args) } ?: key
        override fun has(key: String): Boolean = key in table
    }

    private val levels = listOf(
        Level("INFO", Color.Gray, true, null) {},
        Level("WARN", Color.Yellow, true, 1_234) {},
        Level("ERROR", Color.Red, false, 567) {},
    )

    @Test
    fun `the levels stand whole on a phone, each with how many there are`() {
        val scene = TestScene(PHONE_WIDTH, 2400, density = Density(2.5f)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                ConsoleHead(
                    strings = strings, lead = null, levels = levels,
                    filtered = 48_211, total = 50_000, historyOffset = 120_000,
                    settings = ConsoleSettings(), onSettings = {},
                    searching = false, onSearch = {}, onSave = {}, onCopyAll = {}, onClear = null,
                )
            }
        }
        try {
            repeat(3) { scene.render() }
            for (text in listOf("INFO", "WARN  1234", "ERROR  567")) {
                val label = assertNotNull(scene.text(text), "no $text")
                val drawn = label.boundsInRoot
                assertTrue(drawn.height >= label.size.height - 1f && drawn.width >= label.size.width - 1f, "$text is drawn ${drawn.width} by ${drawn.height} of ${label.size}")
                assertTrue(drawn.right <= PHONE_WIDTH, "$text runs off the screen at ${drawn.right}")
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun `how much there is is said once, with what is left out of it`() {
        assertEquals("Строк: 12", linesOf(strings, 12, 12, 0))
        assertEquals("Строк: 3 из 12  и ещё 40 в истории", linesOf(strings, 3, 12, 40))
    }

    /** A text's laid out size and where it is drawn, read on the scene's thread. */
    private class Laid(val size: IntSize, val boundsInRoot: Rect)

    /** The text node itself, not the control it is merged into, so its own bounds are what is measured. */
    private fun TestScene.text(label: String): Laid? = semantics { owners ->
        owners.asSequence()
            .flatMap { it.unmergedRootSemanticsNode.withDescendants() }
            .firstOrNull { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } }
            ?.let { Laid(it.size, it.boundsInRoot) }
    }

    private fun SemanticsNode.withDescendants(): Sequence<SemanticsNode> =
        sequenceOf(this) + children.asSequence().flatMap { it.withDescendants() }

    private companion object {
        const val PHONE_WIDTH = 1080
    }
}
