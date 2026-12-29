package dev.hivens.ui.layout

import dev.hivens.widget.api.widgets
import dev.hivens.ui.widgets.modules.CompiledModules
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import dev.hivens.widget.model.StandardDocument
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.widgets
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every slot a container renders by name is one the data holds.
 *
 * An edit of a slot the data does not hold changes nothing, so a slot drawn without one swallowed every drop: the
 * editor drew its placeholder and took the drop, and the widget vanished with no error and no undo entry. The top bar
 * once rendered `center` and `right` that no layout carried. So a container declares the slots it renders
 * ([dev.hivens.widget.model.Widget.slots]), and the standard document holds every slot each of its widgets declares. The
 * calls are read off the sources as text, because the slot names live in the calls that render them.
 */
class RenderedSlotsDeclaredTest {

    // The host's own sources and those of every project a widget comes from: the containers are the modules'.
    private val sourceRoots: List<File> = listOf("apps/legacy-app").plus(listOf("modules", "pages", "look").flatMap { group ->
        File(REPOSITORY, group).listFiles().orEmpty().filter { it.isDirectory }.map { "$group/${it.name}" }
    }).flatMap { project -> SOURCE_SETS.map { File(REPOSITORY, "$project/src/$it/kotlin") } }.filter { it.isDirectory }

    // SlotRenderer(instance, SlotId("y"), ...) or SlotRenderer(parent = instance, slot = SlotId("y"), ...). A name made
    // as it runs, a tab's say, is left out: it is not known until then.
    private val call = Regex("""SlotRenderer\(\s*(?:parent\s*=\s*)?[a-z][A-Za-z0-9]*\s*,\s*(?:slot\s*=\s*)?SlotId\("([^"$]+)"\)""")

    private fun renderedSlots(): Set<String> =
        sourceRoots.asSequence().flatMap { it.walkTopDown() }
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file -> call.findAll(file.readText()).map { it.groupValues[1] } }
            .toSet()

    // The launcher's own widgets and the compiled modules', whose containers the standard document places as well.
    private val declared: Map<String, Set<String>> =
        (GeneratedWidgetRegistry.all().values + CompiledModules.flatMap { it.widgets.all().values })
            .associate { d -> d.kind.value to d.slots.map { it.value }.toSet() }

    @Test
    fun `the sources are where this test reads them`() {
        assertTrue(File(REPOSITORY, "settings.gradle.kts").isFile, "expected the repository at ${REPOSITORY.absolutePath}")
        // One of each group, so a group whose sources moved does not leave the check below proving less than it says.
        val expected = setOf("top", "layers", "main", "header", "content")
        assertEquals(emptySet(), expected - renderedSlots(), "calls this test no longer recognises")
    }

    @Test
    fun `every slot a container renders by name is one some widget declares`() {
        val anyDeclared = declared.values.flatten().toSet()
        assertEquals(emptySet(), renderedSlots() - anyDeclared, "rendered but declared by no widget, so no data holds it")
    }

    @Test
    fun `every widget of the standard document holds each slot its kind declares`() {
        val missing = StandardDocument.load().compositions.flatMap { (name, composition) ->
            composition.widgets().flatMap { widget -> widget.missingSlots().map { "${name.value}: ${widget.instanceId} has no $it" } }
        }
        assertEquals(emptyList(), missing)
    }

    /** The slots [this] kind declares that it holds no content for, the record's where it is a single. */
    private fun WidgetInstance.missingSlots(): Set<String> =
        declared[kind.value].orEmpty() - children.keys.map { it.value }.toSet()

    private companion object {
        val REPOSITORY = File("../..")
        val SOURCE_SETS = listOf("main", "jvmSharedMain", "desktopMain", "jvmMain", "androidMain")
    }
}
