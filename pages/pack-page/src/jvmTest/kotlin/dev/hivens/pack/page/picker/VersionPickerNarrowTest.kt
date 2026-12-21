package dev.hivens.pack.page.picker

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.hivens.catalogue.api.VersionChannel
import dev.hivens.themes.Themes
import androidx.compose.runtime.CompositionLocalProvider
import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.take
import dev.hivens.pack.page.PackPageModule
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.ui.layers.LayerHost
import dev.hivens.ui.layers.WindowLayers
import dev.hivens.ui.theme.NxThemed
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * The version picker on a phone held upright, 1080 by 2400 at density 2.5. The list
 * kept its fixed measure and left the notes beside it a column so narrow that the
 * build's date stood one character per line. Where there is no room beside the list
 * the notes go under it.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class VersionPickerNarrowTest {

    private val versions = listOf(
        PickerVersion(
            id = "8",
            label = "0.1.8",
            channel = VersionChannel.Beta,
            publishedAt = "2026-06-27T19:11:00Z",
            runtimeLine = "Minecraft 1.20.1  Forge",
            installed = true,
        ),
        PickerVersion(id = "7", label = "0.1.7", channel = VersionChannel.Release, publishedAt = "2026-06-01T10:00:00Z"),
    )

    private val russian = I18nEngine(null, "ru").apply {
        take(PackPageModule.ID, PackPageModule.strings)
        take(PackUiKitModule.ID, PackUiKitModule.strings)
    }.current.value

    @Test
    fun `the notes keep a readable width on a phone`() {
        val scene = TestScene(1080, 2400, density = Density(2.5f)) {
            // The page's and the kit's words in Russian, as the language module serves them.
            CompositionLocalProvider(LocalTranslator provides russian) {
                NxThemed(Themes.default, dark = true) {
                    LayerHost(WindowLayers(), Modifier.fillMaxSize()) {
                        VersionPickerWindow(
                            title = "Версии",
                            packName = "Sodium",
                            packIcon = null,
                            versions = versions,
                            intentFor = { PickerIntent.Switch },
                            onConfirm = {},
                            onDismiss = {},
                        )
                    }
                }
            }
        }
        try {
            var time = 0L
            repeat(6) {
                scene.render(time)
                time += 16_000_000L
            }
            // The detail pane's title names the build the picker opened on.
            val title = assertNotNull(scene.texts().lastOrNull { it.text == "0.1.8" && it.size.width > 0 }, "no detail title")
            val date = assertNotNull(scene.texts().firstOrNull { it.text.startsWith("2026") }, "no date in the notes")
            assertTrue(
                date.size.width > date.size.height * 3,
                "the date is ${date.size.width} wide and ${date.size.height} high, wrapped down a narrow column",
            )
            assertTrue(title.boundsInRoot.width > 300f, "the notes are ${title.boundsInRoot.width} px wide")
        } finally {
            scene.close()
        }
    }

    /** A text on screen as read on the scene's thread: what it says, its laid out size and where it is drawn. */
    private class Laid(val text: String, val size: IntSize, val boundsInRoot: Rect)

    private fun TestScene.texts(): List<Laid> = semantics { owners ->
        owners.asSequence()
            .flatMap { it.unmergedRootSemanticsNode.withDescendants() }
            .mapNotNull { node ->
                node.config.getOrNull(SemanticsProperties.Text)
                    ?.let { Laid(it.joinToString("") { line -> line.text }, node.size, node.boundsInRoot) }
            }
            .toList()
    }

    private fun SemanticsNode.withDescendants(): Sequence<SemanticsNode> =
        sequenceOf(this) + children.asSequence().flatMap { it.withDescendants() }
}
