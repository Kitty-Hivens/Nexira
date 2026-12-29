package dev.hivens.ui.nx

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import dev.hivens.module.api.ModuleSetting
import dev.hivens.module.api.ModuleValues
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.theme.NxThemed
import dev.hivens.ui.theme.TestTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.jupiter.api.Tag

/** The control of a setting a module declared, in the module's strings, and what a press on it sets. */
@Tag("integration")
class NxModuleSettingTest {

    private val settings = listOf(
        ModuleSetting.Toggle("seconds", "clock.seconds"),
        ModuleSetting.Choice("face", "clock.face", options = listOf(ModuleSetting.Choice.Option("round", "clock.round"), ModuleSetting.Choice.Option("square", "clock.square"))),
    )
    private var stored by mutableStateOf(emptyMap<String, String>())

    private fun TestScene.press(what: String, matches: (SemanticsNode) -> Boolean) {
        val at: Offset? = semantics { owners -> owners.flatMap { it.rootSemanticsNode.all() }.firstOrNull(matches)?.boundsInRoot?.center }
        click(assertNotNull(at, "$what is not drawn"))
        settle()
    }

    private fun TestScene.settle() = repeat(4) { render().close() }

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

    @Test
    fun `a press sets the setting by its key, and it is drawn at what is set`() {
        TestScene(400, 300) {
            NxThemed(TestTheme) {
                Column(Modifier.width(400.dp)) {
                    settings.forEach { setting ->
                        NxModuleSetting(setting, ModuleValues(settings, stored), { key -> key.substringAfter("clock.") }) { key, value -> stored = stored + (key to value) }
                    }
                }
            }
        }.use { scene ->
            scene.settle()
            val switch = { node: SemanticsNode -> node.config.getOrNull(SemanticsProperties.Role) == Role.Switch }
            scene.press("the switch", switch)
            assertEquals(mapOf("seconds" to "true"), stored)
            scene.press("the switch", switch)
            assertEquals(mapOf("seconds" to "false"), stored)
            scene.press("the option") { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "square" } }
            assertEquals("square", stored["face"])
        }
    }
}
