package dev.hivens.console.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.hivens.console.api.ConsoleSettings
import dev.hivens.i18n.api.Strings
import dev.hivens.module.api.ModuleStrings
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import java.text.MessageFormat
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * The head of the console and its search on a phone held upright, 1080 and 900 wide at density 2.5: what does not fit one
 * line goes to the next, and nothing in it is squeezed or runs off the edge.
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

    private val shown = LineModels(emptyList(), emptyList(), filteredCount = 48_211, totalCount = 50_000, warnCount = 1_234, errorCount = 567)

    /** A choice of logs the size of the one a pack's page puts here, with the longest name it has to show. */
    private val picker: @Composable () -> Unit = {
        Row(Modifier.padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            NxText(CRASH, Modifier.weight(1f, fill = false).widthIn(max = 320.dp), style = NxType.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.size(22.dp))
        }
    }

    /** A phone's width in pixels, with the margins the page of a pack has there. */
    private fun onPhone(width: Int, body: (TestScene) -> Unit, content: @Composable () -> Unit) {
        val scene = TestScene(width, 2400, density = Density(DENSITY)) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp), contentAlignment = Alignment.TopCenter) { content() }
        }
        scene.use {
            repeat(3) { _ -> it.render().close() }
            body(it)
        }
    }

    @Test
    fun `the levels stand whole on a phone beside a choice of logs, each with how many there are`() {
        for (width in listOf(PHONE_WIDTH, NARROW_PHONE)) {
            for (lead in listOf(null, picker)) {
                onPhone(width, body = { scene ->
                    for (text in listOfNotNull("INFO", "WARN  1234", "ERROR  567", CRASH.takeIf { lead != null })) {
                        val label = assertNotNull(scene.text(text), "no $text")
                        val drawn = label.boundsInRoot
                        assertTrue(label.size.width > 20 * DENSITY, "$text is left ${label.size.width} of $width")
                        assertTrue(drawn.height >= label.size.height - 1f && drawn.width >= label.size.width - 1f, "$text is drawn ${drawn.width} by ${drawn.height} of ${label.size}")
                        assertTrue(drawn.right <= width - 12 * DENSITY, "$text runs off the page at ${drawn.right} of $width")
                    }
                }) {
                    ConsoleHead(
                        strings = strings, lead = lead, levels = levels,
                        lines = shown, historyOffset = 120_000,
                        settings = ConsoleSettings(), onSettings = {},
                        searching = false, onSearch = {}, onSave = {}, onCopyAll = {}, onClear = null,
                    )
                }
            }
        }
    }

    @Test
    fun `the search leaves its field a width to type in on a phone, however long the query`() {
        for (query in listOf("", "net.minecraft.client.renderer.entity.LivingEntityRenderer")) {
            onPhone(NARROW_PHONE, body = { scene ->
                val field = scene.semantics { owners ->
                    owners.asSequence().flatMap { it.unmergedRootSemanticsNode.withDescendants() }.first { SemanticsProperties.EditableText in it.config }.size.width
                }
                assertTrue(field >= 200 * DENSITY, "the field is left ${field / DENSITY} dp with '$query'")
                val close = scene.semantics { owners ->
                    owners.asSequence().flatMap { it.unmergedRootSemanticsNode.withDescendants() }
                        .first { strings.text("consoleSearchClose") in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }.boundsInRoot
                }
                assertTrue(close.width > 0f && close.right <= NARROW_PHONE - 12 * DENSITY, "the cross stands at $close")
            }) {
                SearchLine(
                    strings = strings,
                    search = SearchState(query, regex = false, regexValid = true, filters = false, current = 4_321, matches = 5_000, capped = true),
                    onQuery = {}, onRegex = {}, onFilter = {}, onNext = {}, onPrevious = {}, onClose = {},
                    focusRequester = remember { FocusRequester() }, onFocus = {},
                )
            }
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
        const val DENSITY = 2.5f
        const val PHONE_WIDTH = 1080
        const val NARROW_PHONE = 900
        const val CRASH = "crash-2025-12-25_20.13.11-client.txt"
    }
}
