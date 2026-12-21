package dev.hivens.ui.nx

import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.hivens.ui.theme.NxThemed
import dev.hivens.ui.theme.TestTheme
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * Tabs wider together than the row keep every label whole and scroll instead. A
 * pack's settings on a phone held upright showed its last tab as "D..." and the
 * ones before it hardly better.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class NxTabRowFitTest {

    private val labels = listOf("Основное", "Запуск", "Версия", "Содержимое", "Данные")

    @Test
    fun `labels too wide for the row keep their width and the row scrolls`() {
        val widths = labels.associateWith { naturalWidth(it) }
        rowOf(selected = 0) { scene ->
            labels.forEach { label ->
                val tab = assertNotNull(scene.tab(label), "no tab says $label")
                val natural = widths.getValue(label)
                assertTrue(tab.size.width >= natural, "$label was squeezed to ${tab.size.width} of its $natural")
            }
        }
    }

    @Test
    fun `the selected tab is scrolled into view`() {
        rowOf(selected = labels.lastIndex) { scene ->
            // Where it is drawn, not clipped to the row, which would always lie inside it.
            val last = assertNotNull(scene.tab(labels.last()))
            val left = last.positionInRoot.x
            val right = left + last.size.width
            assertTrue(left >= 0f && right <= ROW_WIDTH + 1f, "the selected tab sits at $left..$right, outside the row")
        }
    }

    // A tabs widget in a horizontal slot must not push what comes after it away.
    @Test
    fun `tabs that fit take only their own width`() {
        var neighbourAt = -1f
        val scene = TestScene(1200, 120, density = Density(1f)) {
            NxThemed(TestTheme, dark = true) {
                Row {
                    NxTabRow(tabs = labels.take(2), selected = 0, onSelect = {})
                    Box(Modifier.size(10.dp).onGloballyPositioned { neighbourAt = it.positionInRoot().x })
                }
            }
        }
        try {
            repeat(4) { scene.render() }
            val last = assertNotNull(scene.tab(labels[1]))
            val tabsEnd = last.positionInRoot.x + last.size.width
            assertTrue(neighbourAt in (tabsEnd - 1f)..(tabsEnd + 1f), "the neighbour sits at $neighbourAt, the tabs end at $tabsEnd")
        } finally {
            scene.close()
        }
    }

    /** Draws the five tabs in a row narrower than they are together and runs [check] on it. */
    private fun rowOf(selected: Int, check: (TestScene) -> Unit) {
        val scene = TestScene(400, 120, density = Density(1f)) {
            NxThemed(TestTheme, dark = true) {
                Box(Modifier.fillMaxSize()) {
                    NxTabRow(tabs = labels, selected = selected, onSelect = {}, modifier = Modifier.width(ROW_WIDTH.dp))
                }
            }
        }
        try {
            var time = 0L
            repeat(30) {
                time += 16_000_000L
                scene.render(time)
            }
            check(scene)
        } finally {
            scene.close()
        }
    }

    /** How wide [label] draws as a tab with nothing holding it in. */
    private fun naturalWidth(label: String): Int {
        var width = -1
        val scene = TestScene(1000, 120, density = Density(1f)) {
            NxThemed(TestTheme, dark = true) {
                NxSteadyText(
                    text = label,
                    weight = FontWeight.Normal,
                    style = NxType.titleSmall,
                    modifier = Modifier.onGloballyPositioned { width = it.size.width },
                )
            }
        }
        scene.render()
        scene.close()
        assertTrue(width > 0, "nothing was measured")
        return width
    }

    /** A tab's laid out size and where it is drawn, read on the scene's thread. */
    private class Laid(val size: IntSize, val positionInRoot: Offset)

    private fun TestScene.tab(label: String): Laid? = semantics { owners ->
        owners.asSequence()
            .flatMap { it.rootSemanticsNode.withDescendants() }
            .firstOrNull { node ->
                SemanticsActions.OnClick in node.config &&
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
            }
            ?.let { Laid(it.size, it.positionInRoot) }
    }

    private fun SemanticsNode.withDescendants(): Sequence<SemanticsNode> =
        sequenceOf(this) + children.asSequence().flatMap { it.withDescendants() }

    private companion object {
        /** Narrower than the five labels side by side, at density one. */
        const val ROW_WIDTH = 180f
    }
}
