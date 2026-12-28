package dev.hivens.ui.settings

import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleSetting
import dev.hivens.module.api.ModuleValues
import dev.hivens.module.api.NoServices
import dev.hivens.module.api.TakenContribution
import dev.hivens.scope.CommandKey
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelScope
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceKey
import dev.hivens.scope.command
import dev.hivens.scope.current
import dev.hivens.scope.flowSource
import dev.hivens.settings.page.api.SettingValue
import dev.hivens.settings.page.api.SettingsPageApi
import dev.hivens.settings.page.api.SettingsSectionContribution
import dev.hivens.test.stopThenDelete
import dev.hivens.ui.HostKeys
import dev.hivens.ui.ModuleAppLevel
import dev.hivens.ui.host.LauncherHostAccess
import dev.hivens.ui.launcherServices
import dev.hivens.ui.moduleKeys
import dev.hivens.ui.testGraph
import dev.hivens.ui.uiCommandRegistry
import dev.hivens.ui.uiDataRegistry
import dev.hivens.ui.widgets.modules.CompiledModules
import dev.hivens.ui.widgets.modules.HostTakenContributions
import dev.hivens.video.api.VideoKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A section a module brings to the launcher's settings, by a module made up here and by the one the launcher ships: the page
 * is handed it with the module, and what the page sets comes back as what is set.
 */
class BroughtSectionTest {

    private object ClockSection : SettingsSectionContribution {
        override val id = "clock.section"
        override val label = "clock.name"
        override val icon = "schedule"
        override val settings = listOf<ModuleSetting>(ModuleSetting.Toggle("seconds", "clock.seconds"), ModuleSetting.Amount("size", "clock.size"))
        override val values = SourceKey<Map<String, String>>("clock.values")
        override val change = CommandKey<SettingValue>("clock.set")
    }

    private object ClockKeys : KeyContribution {
        private val set = MutableStateFlow<Map<String, String>>(emptyMap())
        override val id = "clock.keys"
        override val label = "Clock"
        override fun declare(keys: ModuleKeys) {
            keys.source(ClockSection.values) { flowSource(set) }
            keys.command(ClockSection.change) { command { value -> set.update { it + (value.key to value.value) } } }
        }
    }

    private object ClockModule : CompiledModule {
        override val id = "clock"
        override val name = "clock.name"
        override val uses = mapOf(SettingsPageApi.ID to SettingsPageApi.VERSION)
        override val contributions: List<ModuleContribution> = listOf(ClockKeys, ClockSection)
    }

    /** What the page draws its brought sections from, by the id it declares it under. */
    private val sections = SourceKey<List<TakenContribution<SettingsSectionContribution>>>("settings.page.sections")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dir = Files.createTempDirectory("brought-section-")

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    private fun <T> launcherOf(build: List<CompiledModule>, block: (LevelScope) -> T): T {
        val taken = HostTakenContributions(build, MutableStateFlow(ModuleAppLevel.noJars()), scope) { NoServices }
        val keys = HostKeys(uiDataRegistry(), uiCommandRegistry(), launcherServices(build, dir) { id -> taken.forModule(id, scope) })
        moduleKeys(keys, compiled = build, jars = emptyList())
        val app: LevelScope = testGraph { graph ->
            single {
                LevelScope.app(
                    keys.sources, keys.appServices(keys.services.host(graph.app, Dispatchers.Unconfined)), Dispatchers.Unconfined,
                    keys.commands, access = LauncherHostAccess,
                )
            }
        }.get()
        try {
            return block(app)
        } finally {
            keys.close()
        }
    }

    @Test
    fun `the page is handed the section of a module, and what it sets is what is set`() = launcherOf(CompiledModules + ClockModule) { app ->
        val section = assertNotNull(app.current(sections)).single { it.moduleId == ClockModule.id }
        assertEquals("clock" to "clock.section", section.moduleId to section.item.id)

        fun values() = ModuleValues(section.item.settings, assertNotNull(app.current(section.item.values)))
        assertEquals(false, values().toggle("seconds"), "what it declares where nothing is set")
        assertNotNull(app.findCommand(section.item.change)).run(SettingValue("seconds", ModuleValues.encode(true)))
        assertTrue(values().toggle("seconds"))
        assertEquals(0.5f, values().amount("size"), "and the other stays where it was")
    }

    @Test
    fun `with no module bringing one the page has its own alone`() =
        launcherOf(CompiledModules.filter { module -> module.contributions.none { it is SettingsSectionContribution } }) { app ->
            assertEquals(emptyList(), app.current(sections))
        }

    @Test
    fun `the quicker drawing of a video is set by the section and by the player alike, and kept`() {
        val section = CompiledModules.single { it.id == "nexira.video.quick" }.contributions.filterIsInstance<SettingsSectionContribution>().single()
        val key = section.settings.single().key
        fun ModuleAppLevel.both() = ModuleValues(section.settings, value(section.values)).toggle(key) to value(VideoKeys.Quick)
        ModuleAppLevel(dir, CompiledModules, scope).use { launcher ->
            assertEquals(false to false, launcher.both(), "off until somebody turns it on")
            launcher.fire(VideoKeys.SetQuick, true)
            eventually(true to true) { launcher.both() }
            launcher.fire(section.change, SettingValue(key, ModuleValues.encode(false)))
            eventually(false to false) { launcher.both() }
            launcher.fire(section.change, SettingValue(key, ModuleValues.encode(true)))
            eventually(true to true) { launcher.both() }
        }
        ModuleAppLevel(dir, CompiledModules, scope).use { assertEquals(true to true, it.both(), "after a start anew") }
    }

    /** The two are told of a change on the scope of the app, one after the other. */
    private fun <T> eventually(expected: T, read: () -> T) {
        val until = System.nanoTime() + 5_000_000_000L
        while (read() != expected && System.nanoTime() < until) Thread.sleep(5)
        assertEquals(expected, read())
    }
}
