// The test plays the host: it makes the app level and brings in the controls module's keys.
@file:OptIn(HostApi::class)

package dev.hivens.ui.screens.settings

import dev.hivens.widget.api.widgets
import dev.hivens.settings.page.AppearanceSection
import dev.hivens.settings.page.SettingsFormState
import dev.hivens.ui.testGraph
import dev.hivens.ui.host.HostGraph
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.core.data.SettingsData
import dev.hivens.i18n.ShippedLanguages
import dev.hivens.look.colour.nx.controls.ColourNxControls
import dev.hivens.look.motion.nx.controls.MotionNxControls
import dev.hivens.themes.Themes
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.i18n.ShippedLanguageProvider
import dev.hivens.ui.Standing
import dev.hivens.ui.containerOf
import dev.hivens.ui.onEventThread
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import dev.hivens.background.page.AppearanceThemeIsland
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import dev.hivens.widget.api.CompositeWidgetRegistry
import dev.hivens.services.ContributedServices
import dev.hivens.services.HostApi
import dev.hivens.widget.api.KeyContribution
import dev.hivens.services.LevelServices
import dev.hivens.services.LevelServicesHost
import dev.hivens.widget.api.LocalScope
import dev.hivens.widget.api.LocalWidgetCommandRegistry
import dev.hivens.widget.api.LocalWidgetDataRegistry
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.WidgetCommandRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.registerModuleKeys
import dev.hivens.services.ScopeLevel
import dev.hivens.widget.model.SlotContent
import dev.hivens.widget.model.StandardDocument
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import dev.hivens.widget.model.widgets
import kotlinx.coroutines.Dispatchers
import kotlin.reflect.KClass
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The host screens whose slots the look providers' controls fill, with neither colour nor motion drawn
 * by nx: the settings Appearance section and the Appearance studio's theme island take exactly the room
 * they would take if those slots were not in them at all.
 *
 * "Not there" is measured, not drawn by hand: the same screen with a block of [PROBE] in each of the
 * slots is taller by the blocks and one gap of the screen's own for each, no more and no less. A slot
 * whose controls are left out then has to give back its gap as well, which a column spacing them out
 * would not.
 */
@OptIn(ExperimentalComposeUiApi::class)
class ControllerSlotsAbsenceTest {

    private val launcherGraph = testGraph()

    @AfterTest fun tearDown() = launcherGraph.close()

    /** A block of [PROBE] across the width, standing in for what a slot could hold. */
    private object Probe : WidgetDescriptor {
        override val kind = WidgetKind("test.probe")
        override val displayName = "Probe"
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) = Box(Modifier.fillMaxWidth().height(PROBE.dp))
    }

    private val registry: WidgetRegistry = CompositeWidgetRegistry(
        listOf(
            ColourNxControls.widgets,
            MotionNxControls.widgets,
            // The host's widget the appearance page's effects slot holds, which draws nothing where no module list answers.
            GeneratedWidgetRegistry,
            object : WidgetRegistry {
                override fun all(): Map<WidgetKind, WidgetDescriptor> = mapOf(Probe.kind to Probe)
                override fun get(kind: WidgetKind): WidgetDescriptor? = Probe.takeIf { it.kind == kind }
            },
        ),
    )

    // The controls modules' keys and nothing that says what draws the look: no look manager answers,
    // so nx draws neither colour nor motion and the controls are left out.
    private val data = WidgetDataRegistry()
    private val commands = WidgetCommandRegistry()

    init {
        ColourNxControls.contributions.filterIsInstance<KeyContribution>().forEach {
            registerModuleKeys(ColourNxControls.ID, it, data, commands, ContributedServices())
        }
        MotionNxControls.contributions.filterIsInstance<KeyContribution>().forEach {
            registerModuleKeys(MotionNxControls.ID, it, data, commands, ContributedServices())
        }
    }

    private val app = WidgetScope.app(data, NoServices, Dispatchers.Unconfined, commands)

    /** The screen [kind] with the given slots each holding one [Probe]. */
    private fun probed(kind: String, vararg slots: String) =
        containerOf(kind, *slots.map { it to SlotContent(widgets = listOf(WidgetInstance(Probe.kind, "probe-$it"))) }.toTypedArray())

    /** The screen [kind] as the standard document has it. */
    private fun standard(kind: String): WidgetInstance =
        StandardDocument.load().compositions.values.flatMap { it.widgets().toList() }.first { it.kind.value == kind }

    /** The screen [kind] holding nothing. */
    private fun empty(kind: String) = containerOf(kind)

    /** Draws [content] for [screen] and hands back the scene to read, closed by [read]. */
    private fun <T> drawn(screen: WidgetInstance, content: @Composable (WidgetInstance) -> Unit, read: (ImageComposeScene) -> T): T = onEventThread {
        val scene = ImageComposeScene(900, 2000, density = Density(1f)) {
            HostGraph(launcherGraph) {
                ShippedLanguageProvider("en") {
                    NxThemed(Themes.default, dark = true) {
                        CompositionLocalProvider(
                            LocalWidgetDataRegistry provides data,
                            LocalWidgetCommandRegistry provides commands,
                            LocalScope provides app,
                            LocalWidgetRegistry provides registry,
                        ) { Standing(screen, content) }
                    }
                }
            }
        }
        try {
            scene.render(scene.settle(8)).close()
            read(scene)
        } finally {
            scene.close()
        }
    }

    /** The height the settings Appearance section takes in [screen]. */
    private fun sectionHeight(screen: WidgetInstance): Int {
        var height = -1
        drawn(screen, { instance ->
            val form = remember { SettingsFormState(SettingsData()) }
            Column(Modifier.width(720.dp).onSizeChanged { height = it.height }) {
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
        }) {}
        return height
    }

    /**
     * How far the theme island's content scrolls in [screen], drawn short enough that it always
     * does: its content's height less the window's, read off the scroll the island reports.
     */
    private fun islandReach(screen: WidgetInstance): Int = drawn(screen, { instance ->
        AppearanceThemeIsland(instance, Modifier.width(320.dp).height(20.dp))
    }) { scene ->
        val ranges = scene.semanticsOwners.asSequence()
            .flatMap { it.rootSemanticsNode.withDescendants() }
            .mapNotNull { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }
            .toList()
        assertEquals(1, ranges.size, "the island scrolls in one place")
        ranges.single().maxValue().toInt()
    }

    private fun SemanticsNode.withDescendants(): Sequence<SemanticsNode> =
        sequenceOf(this) + children.asSequence().flatMap { it.withDescendants() }

    @Test
    fun `the settings Appearance section takes the room of one without the controls' slots`() {
        val hidden = sectionHeight(standard("screen.settings"))
        assertEquals(hidden, sectionHeight(empty("screen.settings")), "the controls, left out, take what empty slots take")
        val probed = sectionHeight(probed("screen.settings", "theme.link", "theme.daynight"))
        assertEquals(2 * (PROBE + SECTION_GAP), probed - hidden, "each slot left out takes its block and one gap with it")
    }

    @Test
    fun `the theme island takes the room of one without the controls' slots`() {
        val hidden = islandReach(standard("screen.background"))
        assertEquals(hidden, islandReach(empty("screen.background")), "the controls, left out, take what empty slots take")
        val probed = islandReach(probed("screen.background", "theme", "motion", "theme.link"))
        // Every row of the island is a slot now, so the first of them takes no gap before it.
        assertEquals(3 * PROBE + 2 * ISLAND_GAP, probed - hidden, "each slot left out takes its block and one gap with it")
    }

    /** A level with no services: the controls' condition is read from keys alone. */
    private object NoServices : LevelServicesHost {
        override val services: LevelServices = object : LevelServices {
            override fun <T : Any> find(type: KClass<T>): T? = null

            override fun <T : Any> get(type: KClass<T>): T = throw NoSuchElementException("no services here")
        }

        override fun child(level: ScopeLevel): LevelServicesHost = this

        override fun close() = Unit
    }

    private companion object {
        /** A height no row of either screen has, so a match is not a coincidence. */
        const val PROBE = 37

        /** The gap between the rows of the section and of the island, at a density of one. */
        const val SECTION_GAP = 12
        const val ISLAND_GAP = 16
    }
}
