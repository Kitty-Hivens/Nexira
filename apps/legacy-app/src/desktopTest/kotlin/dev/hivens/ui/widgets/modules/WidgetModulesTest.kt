package dev.hivens.ui.widgets.modules

import dev.hivens.decor.api.ScreenEffect
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleEntry
import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.wordsOf
import dev.hivens.test.stopThenDelete
import dev.hivens.themes.api.ThemesApi
import dev.hivens.widget.api.CompositeWidgetRegistry
import dev.hivens.widget.api.DerivedWidgets
import dev.hivens.widget.api.WidgetApi
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import dev.hivens.module.ApiVersion
import dev.hivens.module.ModuleWait
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarOutputStream
import java.util.jar.Manifest
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The widget modules of a running launcher: switched off and on, read again from
 * the folder, traced from a crash, and remembered, all without a restart.
 */
class WidgetModulesTest {

    private lateinit var tmp: Path
    private lateinit var folder: Path
    private lateinit var scope: CoroutineScope
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val fixtureKind = WidgetKind("fixture.widget")

    private val fixtureJar: Path = Path.of(requireNotNull(System.getProperty("nexira.test.fixtureModuleJar")))

    @BeforeTest
    fun setUp() {
        tmp = Files.createTempDirectory("widget-modules-test-")
        folder = tmp.resolve("widgets").createDirectories()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    private val opened = OpenedModules()

    @AfterTest
    fun tearDown() = stopThenDelete(scope, tmp, settle = opened::closeAll)

    private fun modules(compiled: List<CompiledModule> = emptyList()) = WidgetModules(
        directory = folder,
        stateFile = tmp.resolve("widget-modules.json"),
        json      = json,
        builtIn   = GeneratedWidgetRegistry,
        scope     = scope,
        // As the launcher reads the folder: the module APIs it carries offered, and the kinds
        // of contribution their modules take read beside the kernel's.
        host      = opened.keptBy(
            DesktopWidgetModuleHost(
                directory         = folder,
                shadowDir         = tmp.resolve("shadow"),
                offered           = offeredApis(),
                contributionKinds = offeredContributionKinds(),
            ),
        ),
        compiled  = compiled,
    )

    private fun install() = fixtureJar.copyTo(folder.resolve("fixture.jar"), overwrite = true)

    @Test
    fun `a module in the folder is in the registry beside the built-in widgets`() {
        install()
        val m = modules()
        assertTrue(m.registry[fixtureKind] != null)
        assertTrue(m.registry.all().keys.containsAll(GeneratedWidgetRegistry.all().keys))
        assertTrue(m.state.value.entries.single() is ModuleEntry.Loaded)
    }

    @Test
    fun `a jar dropped in while running arrives on the next read`() {
        val m = modules()
        assertNull(m.registry[fixtureKind])
        install()
        m.reload()
        assertTrue(m.registry[fixtureKind] != null, "no restart needed")
    }

    @Test
    fun `switching a module off takes its widgets out and keeps them owned`() {
        install()
        val m = modules()
        m.setEnabled("fixture", false)
        assertNull(m.registry[fixtureKind])
        assertTrue(fixtureKind in m.knownKinds(), "its kinds stay known while it is off")
        assertTrue(m.state.value.entries.single() is ModuleEntry.Off)

        m.setEnabled("fixture", true)
        assertTrue(m.registry[fixtureKind] != null)
    }

    @Test
    fun `switching off survives a restart`() {
        install()
        modules().setEnabled("fixture", false)
        assertNull(modules().registry[fixtureKind])
    }

    @Test
    fun `what an earlier build set for the effects outlives a change of the list`() {
        install()
        val file = tmp.resolve("widget-modules.json")
        Files.writeString(file, """{"settings":{"fixture/fixture.effect":{"enabled":"true"}}}""")
        modules().setEnabled("fixture", false)
        assertTrue("fixture/fixture.effect" in Files.readString(file))
    }

    @Test
    fun `a module whose jar is gone is remembered until forgotten`() {
        install()
        val m = modules()
        Files.delete(folder.resolve("fixture.jar"))
        m.reload()
        assertNull(m.registry[fixtureKind])
        assertEquals(ModuleEntry.Gone("fixture"), m.state.value.entries.single())
        assertTrue(fixtureKind in m.knownKinds())

        m.forget("fixture")
        assertTrue(fixtureKind !in m.knownKinds(), "forgotten, its kinds are no longer known")
        assertEquals(emptyList(), m.state.value.entries)
    }

    @Test
    fun `what a module brings is listed with its words`() {
        install()
        val state = modules().state.value
        val effect = state.of<ScreenEffect>().single()

        assertEquals("fixture", effect.moduleId)
        val words = state.words.getValue(effect.moduleId)
        val english = I18nEngine(null, "en").apply { contribute(effect.moduleId, words.wordsOf(effect.moduleId)) }
        assertEquals("Fixture Effect", english.strings(effect.moduleId).text(effect.item.label))
        assertEquals(4, (state.entries.single() as ModuleEntry.Loaded).contributions, "the fixture carries an effect, a theme, its keys and the widgets it brings")
    }

    @Test
    fun `what a compiled module makes of a jar's contributions is the jar's, and one that throws costs only itself`() {
        install()
        val made = WidgetKind("fixture.made")
        val maker = maker("test.maker") { id, brought -> widgetOf(WidgetKind("$id.made")).takeIf { brought.any { it is ScreenEffect } } }
        val broken = maker("test.broken") { _, _ -> error("not today") }
        val m = modules(compiled = listOf(broken, maker))

        assertTrue(m.registry[made] != null)
        assertEquals(listOf("fixture", "test.maker"), m.state.value.widgetModules[made], "named in the jar's words, then in the maker's")
        m.setEnabled("fixture", false)
        assertNull(m.registry[made], "it goes with the jar")
    }

    private fun maker(id: String, make: (String, List<ModuleContribution>) -> WidgetRegistry?) = object : CompiledModule {
        override val id: String = id
        override val name: String = id
        override val contributions: List<ModuleContribution> = listOf(object : DerivedWidgets {
            override val id: String = "made"
            override val label: String = "made"
            override fun widgetsOf(moduleId: String, brought: List<ModuleContribution>) = make(moduleId, brought) ?: CompositeWidgetRegistry(emptyList())
        })
    }

    /** A registry of one widget, which borrows another's drawing. */
    private fun widgetOf(kind: WidgetKind): WidgetRegistry = object : WidgetRegistry {
        private val widget = object : WidgetDescriptor by GeneratedWidgetRegistry.all().values.first() {
            override val kind: WidgetKind = kind
        }

        override fun all(): Map<WidgetKind, WidgetDescriptor> = mapOf(kind to widget)

        override fun get(kind: WidgetKind): WidgetDescriptor? = all()[kind]
    }

    @Test
    fun `a crash from a module's code switches that module off and says so`() {
        install()
        val m = modules()
        val module = m.state.value.registry.all()[fixtureKind]!!
        // The fixture's registry class carries a method that fails from inside the
        // module, which is what a widget's failure looks like from the shell.
        val owner = Class.forName("fixture.FixtureRegistry", true, module.javaClass.classLoader)
        val failure = runCatching { owner.getMethod("explode").invoke(owner.getDeclaredConstructor().newInstance()) }.exceptionOrNull()!!

        assertEquals("fixture", m.culpritOf(failure))
        m.switchOffAfterCrash("fixture", failure)

        assertNull(m.registry[fixtureKind], "switched off")
        val off = m.state.value.entries.single() as ModuleEntry.Off
        assertTrue(off.crash!!.isNotBlank(), "and the list says it crashed")
        assertEquals("Fixture Module", m.crashNotice.value?.name)
        m.consumeCrashNotice()
        assertNull(m.crashNotice.value)
    }

    @Test
    fun `a crash in the launcher's own code is no module's`() {
        install()
        assertNull(modules().culpritOf(IllegalStateException("ours")))
    }

    // -- modules that require each other ---------------------------------------

    /** The fixture under [id], as a module of version 1.0 that requires [requires]. */
    private fun installAs(id: String, requires: String? = null) {
        val themes = "${ThemesApi.ID}=${ThemesApi.VERSION}"
        JarFile(fixtureJar.toFile()).use { source ->
            val manifest = Manifest(source.manifest).apply {
                mainAttributes.putValue(WidgetApi.MANIFEST_ID, id)
                mainAttributes.putValue(WidgetApi.MANIFEST_NAME, "Module $id")
                mainAttributes.putValue(WidgetApi.MANIFEST_MODULE_VERSION, "1.0")
                mainAttributes.putValue(WidgetApi.MANIFEST_REQUIRES, listOfNotNull(themes, requires).joinToString(","))
            }
            JarOutputStream(Files.newOutputStream(folder.resolve("$id.jar")), manifest).use { out ->
                source.entries().asSequence().filterNot { it.isDirectory || it.name.equals("META-INF/MANIFEST.MF", ignoreCase = true) }.forEach { entry ->
                    out.putNextEntry(JarEntry(entry.name))
                    source.getInputStream(entry).use { it.copyTo(out) }
                    out.closeEntry()
                }
            }
        }
    }

    private inline fun <reified T : ModuleEntry> WidgetModules.lines(): List<T> = state.value.entries.filterIsInstance<T>()

    @Test
    fun `a module waits for one that is not there, is not taken for gone, and keeps its widgets`() {
        installAs("base")
        installAs("app", requires = "base=1.0")
        val m = modules()
        assertEquals(listOf("base", "app"), m.lines<ModuleEntry.Loaded>().map { it.id })

        Files.delete(folder.resolve("base.jar"))
        m.reload()

        val waiting = m.lines<ModuleEntry.Waiting>().single()
        assertEquals("app" to "Module app", waiting.id to waiting.name)
        assertEquals(listOf<ModuleWait>(ModuleWait.Missing("base", ApiVersion(1, 0))), waiting.reasons)
        assertEquals(listOf("base"), m.lines<ModuleEntry.Gone>().map { it.id })
        assertNull(m.registry[fixtureKind])
        assertTrue(fixtureKind in m.knownKinds())

        installAs("base")
        m.reload()
        assertEquals(listOf("base", "app"), m.lines<ModuleEntry.Loaded>().map { it.id }, "it comes back by itself")
    }

    @Test
    fun `a module others require can be switched off, says who stops with it, and they wait until it is back`() {
        installAs("base")
        installAs("mid", requires = "base=1.0")
        installAs("top", requires = "mid=1.0")
        val m = modules()
        assertEquals(listOf("Module mid", "Module top"), m.lines<ModuleEntry.Loaded>().single { it.id == "base" }.stops)
        assertEquals(emptyList(), m.lines<ModuleEntry.Loaded>().single { it.id == "top" }.stops)

        m.setEnabled("base", false)

        assertEquals(emptyList(), m.lines<ModuleEntry.Loaded>())
        val reasons = m.lines<ModuleEntry.Waiting>().associate { it.id to it.reasons }
        assertEquals(listOf<ModuleWait>(ModuleWait.Off("base", "base")), reasons["mid"])
        assertEquals(listOf<ModuleWait>(ModuleWait.Stopped("mid", "mid")), reasons["top"])
        assertEquals("Module base", m.state.value.nameOf("base"), "the reason names it as the list does")

        m.setEnabled("base", true)
        assertEquals(listOf("base", "mid", "top"), m.lines<ModuleEntry.Loaded>().map { it.id })
    }

    @Test
    fun `a module that crashed takes those that require it with it, and they are not said to have crashed`() {
        installAs("base")
        installAs("app", requires = "base=1.0")
        val m = modules()

        m.switchOffAfterCrash("base", IllegalStateException("broke"))

        assertEquals("broke", m.lines<ModuleEntry.Off>().single().crash)
        assertEquals(listOf<ModuleWait>(ModuleWait.Off("base", "base")), m.lines<ModuleEntry.Waiting>().single().reasons)
        assertEquals("Module base", m.crashNotice.value?.name)
    }

    @Test
    fun `a waiting module can be switched off, and is off then`() {
        installAs("app", requires = "base=1.0")
        val m = modules()
        m.setEnabled("app", false)
        assertEquals(listOf("app"), m.lines<ModuleEntry.Off>().map { it.id })
        assertEquals(emptyList(), m.lines<ModuleEntry.Waiting>())
    }
}
