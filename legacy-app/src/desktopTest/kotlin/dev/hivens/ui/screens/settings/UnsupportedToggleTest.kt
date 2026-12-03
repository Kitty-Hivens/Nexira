package dev.hivens.ui.screens.settings

import dev.hivens.settings.page.AppearanceSection
import dev.hivens.settings.page.SettingsFormState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Density
import dev.hivens.core.data.SettingsData
import dev.hivens.i18n.ShippedLanguages
import dev.hivens.themes.Themes
import dev.hivens.ui.Standing
import dev.hivens.ui.containerOf
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.i18n.ShippedLanguageProvider
import dev.hivens.ui.puppet.PuppetRegistry
import dev.hivens.ui.theme.NxThemed
import dev.hivens.widget.api.LocalWidgetDataRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A setting this host cannot act on shows its switch disabled and off, whatever is
 * stored. A switch on a phone showed itself turned on above the line saying it is
 * not supported here.
 */
@OptIn(ExperimentalComposeUiApi::class)
class UnsupportedToggleTest {

    // A host that answers no actions does not support hiding after launch.
    private val registry = WidgetDataRegistry()

    @Test
    fun `an unsupported setting stored on shows a switch that is disabled and off`() {
        val form = SettingsFormState(SettingsData(closeAfterStart = true))
        assertTrue(form.closeAfterStart, "the premise: it is stored on")
        val scene = ImageComposeScene(900, 2000, density = Density(1f)) {
            CompositionLocalProvider(LocalWidgetDataRegistry provides registry) {
                ShippedLanguageProvider("en") {
                    NxThemed(Themes.default, dark = true) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Standing(containerOf("screen.settings")) { instance ->
                                AppearanceSection(
                                    instance = instance,
                                    form = form,
                                    save = {},
                                    onOpenBackgroundSettings = {},
                                    currentLanguage = NexiraStrings.translator("en").language,
                                    languages = ShippedLanguages.all,
                                    onLanguageChanged = {},
                                )
                            }
                        }
                    }
                }
            }
        }
        try {
            repeat(4) {
                Snapshot.sendApplyNotifications()
                scene.render()
            }
            val disabled = scene.switches().filter { SemanticsProperties.Disabled in it.config }
            assertEquals(1, disabled.size, "hiding after launch is the unsupported one")
            disabled.forEach { switch ->
                assertEquals(ToggleableState.Off, switch.config.getOrNull(SemanticsProperties.ToggleableState), "an unsupported switch claims to be on")
            }
            assertTrue(form.closeAfterStart, "the stored value is left as it was")
            // The automation hook reads what the screen shows, as every other toggle's does.
            val puppets = PuppetRegistry.snapshot().elements.associateBy { it.id }
            val toggle = assertNotNull(puppets["settings.closeAfterStart"], "no toggle settings.closeAfterStart")
            assertEquals(false, toggle.boolValue, "the toggle reports on under a switch drawn off")
            assertFalse(toggle.enabled)
        } finally {
            scene.close()
        }
    }

    private fun ImageComposeScene.switches(): List<SemanticsNode> =
        semanticsOwners.asSequence()
            .flatMap { it.rootSemanticsNode.withDescendants() }
            .filter { it.config.getOrNull(SemanticsProperties.ToggleableState) != null }
            .toList()

    private fun SemanticsNode.withDescendants(): Sequence<SemanticsNode> =
        sequenceOf(this) + children.asSequence().flatMap { it.withDescendants() }
}
