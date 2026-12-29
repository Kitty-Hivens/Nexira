package dev.hivens.pack.page

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.take
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.theme.NxThemed
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Tag

/** The rows of the Files tab: a folder takes a press, and the line that says a folder is empty does not. */
@Tag("integration")
class FileTreeRowTest {

    private val folder: Path = Files.createTempDirectory("pack-files")
    private val english = I18nEngine(null, "en").apply { take(PackPageModule.ID, PackPageModule.strings) }.current.value
    private val empty = english.strings(PackPageModule.ID).text("fileBrowserEmptyFolder")

    @AfterTest
    fun cleanUp() = Files.delete(folder)

    @Test
    fun `the line of an empty folder takes no press`() {
        val scene = TestScene(800, 400) {
            CompositionLocalProvider(LocalTranslator provides english) {
                NxThemed(Themes.default, dark = true) { FileBrowserPane(folder) }
            }
        }
        try {
            var time = 0L
            val until = System.nanoTime() + 30_000_000_000L
            // The folder is read off the thread that draws.
            while (scene.rows().none { (text, _) -> text == empty } && System.nanoTime() < until) {
                time += 16_000_000L
                scene.render(time).close()
                Thread.sleep(5)
            }
            val pressable = scene.rows().filter { (text, _) -> text == empty || text == folder.fileName.toString() }
            assertEquals(mapOf(folder.fileName.toString() to true, empty to false), pressable.toMap())
        } finally {
            scene.close()
        }
    }

    /** Each text on screen, and whether a press on it is taken. */
    private fun TestScene.rows(): List<Pair<String, Boolean>> = semantics { owners ->
        owners.flatMap { it.rootSemanticsNode.withDescendants() }.mapNotNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.let { said -> said.joinToString("") { it.text } to (SemanticsActions.OnClick in node.config) }
        }
    }

    private fun SemanticsNode.withDescendants(): List<SemanticsNode> = listOf(this) + children.flatMap { it.withDescendants() }
}
