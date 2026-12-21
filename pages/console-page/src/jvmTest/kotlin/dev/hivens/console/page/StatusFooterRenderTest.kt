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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.hivens.i18n.api.Strings
import dev.hivens.module.api.ModuleStrings
import java.text.MessageFormat
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * The console's status row on a phone held upright, 1080 by 2400 at density 2.5.
 * Its follow chip was a Material text button held to the row's height, which kept
 * its own padding inside and left the label ten pixels of height, out of sight.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class StatusFooterRenderTest {

    /** The module's own Russian words, read as the language module would serve them. */
    private val strings: Strings = object : Strings {
        private val table = ModuleStrings.resources(ConsolePageModule::class.java, ConsolePageModule.ID).tables.getValue("ru")
        override val namespace = ConsolePageModule.ID
        override val language = "ru"
        override val locale: Locale = Locale.forLanguageTag("ru")
        override fun text(key: String, vararg args: Any?): String = table[key]?.let { MessageFormat(it, locale).format(args) } ?: key
        override fun has(key: String): Boolean = key in table
    }

    @Test
    fun `the follow chip shows its whole label on a phone`() = assertChipWhole(historyOffset = 0, searchActive = false)

    @Test
    fun `the follow chip stays whole when the counts are long and a search is on`() =
        assertChipWhole(historyOffset = 120_000, searchActive = true)

    private fun assertChipWhole(historyOffset: Int, searchActive: Boolean) {
        val scene = TestScene(PHONE_WIDTH, 2400, density = Density(2.5f)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                StatusFooter(
                    strings        = strings,
                    filtered       = 48_211,
                    total          = 50_000,
                    historyOffset  = historyOffset,
                    warnCount      = 1_234,
                    errorCount     = 567,
                    following      = true,
                    searchActive   = searchActive,
                    matchCurrent   = 12,
                    matchTotal     = 5_000,
                    searchCapped   = true,
                    onResumeFollow = {},
                )
            }
        }
        try {
            repeat(3) { scene.render() }
            val label = assertNotNull(scene.text(strings.text("consoleStatusFollow")), "no follow chip")
            // A ten sp label at density 2.5 is twenty-five pixels of type before any
            // line spacing. The phone showed it ten pixels high.
            assertTrue(label.size.height >= LABEL_MIN_PX, "the chip's label is laid out ${label.size.height} px high")
            val drawn = label.boundsInRoot
            assertTrue(
                drawn.height >= label.size.height - 1f,
                "the chip's label is drawn ${drawn.height} of its ${label.size.height} px high",
            )
            assertTrue(drawn.width >= label.size.width - 1f, "the chip's label is drawn ${drawn.width} of its ${label.size.width} px wide")
            assertTrue(drawn.right <= PHONE_WIDTH, "the chip runs off the screen at ${drawn.right}")
        } finally {
            scene.close()
        }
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

        /** Ten sp at density 2.5, the label's size before any line spacing. */
        const val LABEL_MIN_PX = 25f
    }
}
