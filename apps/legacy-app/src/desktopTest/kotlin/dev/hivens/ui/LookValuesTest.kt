package dev.hivens.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import dev.hivens.i18n.I18nModule
import dev.hivens.i18n.api.I18nApi
import dev.hivens.i18n.api.I18nKeys
import dev.hivens.i18n.api.Translator
import dev.hivens.look.colour.api.Colour
import dev.hivens.look.colour.api.ColourAnswers
import dev.hivens.look.colour.api.ColourApi
import dev.hivens.look.manager.LookManagerModule
import dev.hivens.look.manager.LookSettingsDomain
import dev.hivens.look.manager.api.LookAnswers
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.manager.api.LookAxis
import dev.hivens.look.manager.api.LookChoice
import dev.hivens.look.manager.api.LookContext
import dev.hivens.look.manager.api.LookKeys
import dev.hivens.look.manager.api.LookPack
import dev.hivens.look.manager.api.LookProvider
import dev.hivens.look.manager.api.LookProvision
import dev.hivens.look.manager.api.LookView
import dev.hivens.look.packs.LookPacksModule
import dev.hivens.test.stopThenDelete
import dev.hivens.themes.Themes
import dev.hivens.themes.ThemesModule
import dev.hivens.themes.api.ThemesApi
import dev.hivens.themes.api.ThemesKeys
import dev.hivens.ui.bootstrap.bootValues
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.widgets.modules.CompiledModules
import dev.hivens.scope.BootValues
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LocalScope
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import dev.hivens.services.SettingsStores
import dev.hivens.widget.api.TakenWords
import dev.hivens.scope.current
import dev.hivens.services.get
import dev.hivens.module.ApiVersion
import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import dev.hivens.settings.files.SettingsDomainFiles
import org.junit.jupiter.api.Tag

/**
 * The shell draws its windows in the look and with the words the modules' keys answer at the app level,
 * and with its own fallbacks where the document brings no module that answers them, before the boot as
 * after it.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class LookValuesTest {

    private val dir: Path = Files.createTempDirectory("look-values")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    /** The main ink and the page a window of the shell is drawn in over [shell]'s app level, read the way the shell reads them. */
    private fun drawn(shell: ModuleAppLevel): Pair<Color, Color>? {
        var drawn: Pair<Color, Color>? = null
        onEventThread {
            val scene = ImageComposeScene(64, 64, Density(1f)) {
                shell.app.read(ShellLookValues.Look).Provide {
                    run { drawn = NxInk.main to NxColor.page }
                }
            }
            try {
                scene.settle(2)
            } finally {
                scene.close()
            }
        }
        return drawn
    }

    private val baseDrawn = ColourAnswers.BASE.inkMain to ColourAnswers.BASE.groundPage

    @Test
    fun `a document without the look manager has the shell drawn in the colour axis's base answers`() {
        ModuleAppLevel(dir, listOf(I18nModule, ThemesModule), scope, named = setOf(I18nApi.ID)).use { shell ->
            assertEquals(baseDrawn, drawn(shell), "colourless, dark as a first start opens")
        }
        ModuleAppLevel(dir, listOf(I18nModule, ThemesModule), scope, named = setOf(I18nApi.ID, ThemesApi.ID)).use { shell ->
            assertEquals(baseDrawn, drawn(shell), "the themes module alone draws nothing: nothing reads its keys to draw")
        }
    }

    @Test
    fun `a document with the look manager has the shell drawn in the nx colour provider's answers`() {
        ModuleAppLevel(dir, CompiledModules, scope, named = setOf(I18nApi.ID, LookApi.ID)).use { shell ->
            val celestia = Themes.default.dark.inks[0] to Themes.default.dark.steps[0]
            assertEquals(celestia, eventually(celestia) { drawn(shell) })
        }
    }

    @Test
    fun `the shell's look is made and its first answers published before its first composition`() {
        ModuleAppLevel(dir, CompiledModules, scope, named = setOf(I18nApi.ID, LookApi.ID)).use { shell ->
            shell.app.prepareLook()
            assertTrue(shell.app.lookPublished(), "the manager published its first pass")
            assertEquals("nx", shell.value(LookKeys.State).axis(Colour.id)?.family)
            assertEquals(Themes.default.dark.inks[0], shell.value(LookKeys.Answers).of(Colour).inkMain, "so the first frame is drawn in the theme")
        }
        ModuleAppLevel(dir, CompiledModules, scope, named = setOf(I18nApi.ID)).use { shell ->
            assertTrue(shell.app.lookPublished(), "where no manager is brought in the base answers are the look, and nothing is waited for")
            val start = System.nanoTime()
            shell.app.prepareLook()
            assertTrue(System.nanoTime() - start < LOOK_BOUND.inWholeNanoseconds)
        }
    }

    @Test
    fun `a look whose first pass does not come is waited for no longer than the bound`() {
        dir.resolve(SettingsDomainFiles.DIRECTORY).createDirectories().resolve("look.json").writeText("""{"schema":1,"value":{"pack":"stuck"}}""")
        ModuleAppLevel(dir, listOf(LookManagerModule, StuckModule), scope, named = setOf(LookApi.ID)).use { shell ->
            try {
                val start = System.nanoTime()
                shell.app.prepareLook(bound = 300.milliseconds)
                val waited = (System.nanoTime() - start).nanoseconds
                assertTrue(waited < 3.seconds, "waited $waited")
                assertTrue(stuckGate.count == 1L && !shell.app.lookPublished(), "the first pass is still held by the provider that does not answer")
            } finally {
                stuckGate.countDown()
            }
            assertEquals(true, eventually(true) { shell.app.lookPublished() }, "and is published once it answers")
        }
    }

    private val stuckGate = CountDownLatch(1)

    /** A provider whose opening once the host is up waits on [stuckGate], so the manager's first pass does not finish until the test lets it. */
    private inner class StuckTint : LookProvider<Tint> {
        override val label = "stuck"
        override val contract = ApiVersion(1, 0)
        override val axis = TintAxis.id
        override val family = "stuck"
        override fun open(context: LookContext): LookAnswers<Tint> {
            if (context.boot == null) stuckGate.await(5, TimeUnit.SECONDS)
            return LookAnswers.of(Tint("stuck"))
        }
    }

    private val StuckModule: CompiledModule = object : CompiledModule {
        override val id = "test.look.stuck"
        override val name = id
        override val contributions: List<ModuleContribution> = listOf(TintAxis, StuckTint(), object : LookPack {
            override val id = "stuck"
            override val label = id
            override val providers = mapOf(TintAxis.id to "stuck")
        })
    }

    @Test
    fun `a document without the language module has the shell show every key as itself`() {
        ModuleAppLevel(dir, listOf(I18nModule, ThemesModule), scope, named = setOf(ThemesApi.ID)).use { shell ->
            var words: Translator? = null
            onEventThread {
                val scene = ImageComposeScene(8, 8, Density(1f)) { words = shell.app.read(ShellLookValues.Words) }
                try {
                    scene.settle(1)
                } finally {
                    scene.close()
                }
            }
            assertSame(Translator.KEYS, words)
        }
    }

    @Test
    fun `what a module answers before the boot is what the boot window draws`() {
        val boot = BootValues.of {
            put(I18nKeys.Words, NexiraStrings.translator("de"))
        }
        assertEquals("de", ShellLookValues.Words.atBoot(boot).language.tag)
        assertEquals(listOf(ShellLookValues.Look, ShellLookValues.Words), ShellLookValues.all, "the look and the words, and no theme of the shell's own")
    }

    @Test
    fun `the look is made ahead of the shell's first read, its words among them`() {
        val reads = AtomicInteger()
        val words = object : TakenWords {
            private val flow = MutableStateFlow(mapOf(NexiraStrings.NAMESPACE to NexiraStrings.words()))
            override val all: StateFlow<Map<String, ModuleStrings>> get() = flow.also { reads.incrementAndGet() }
        }
        ModuleAppLevel(dir, listOf(I18nModule, ThemesModule), scope, words = words).use { shell ->
            assertEquals(0, reads.get(), "nothing is made before it is asked for")
            shell.app.prepareLook()
            assertEquals(1, reads.get(), "the language module made its engine")
            shell.app.current(I18nKeys.Words)
            assertEquals(1, reads.get(), "which the shell's read finds made")
        }
    }

    @Test
    fun `what no module answers before the boot is drawn with the same fallbacks`() {
        val boot = bootValues(dir, compiled = emptyList())
        assertSame(LookProvision.NONE, ShellLookValues.Look.atBoot(boot))
        assertSame(Translator.KEYS, ShellLookValues.Words.atBoot(boot))
    }

    @Test
    fun `the shell reads the look through the manager's one key, and draws with none where no manager is brought in`() {
        ModuleAppLevel(dir, listOf(LookManagerModule), scope, named = emptySet()).use { shell ->
            var look: LookProvision? = null
            onEventThread {
                val scene = ImageComposeScene(8, 8, Density(1f)) { look = shell.app.read(ShellLookValues.Look) }
                try {
                    scene.settle(1)
                } finally {
                    scene.close()
                }
            }
            assertSame(LookProvision.NONE, look)
        }
        ModuleAppLevel(dir, listOf(LookManagerModule), scope, named = setOf(LookApi.ID)).use { shell ->
            assertNotSame(LookProvision.NONE, shell.value(LookKeys.Provide))
        }
    }

    @Test
    fun `the build carries the colour axis and the default pack, which reach the manager though the document names neither`() {
        ModuleAppLevel(dir, CompiledModules, scope, named = setOf(LookApi.ID)).use { shell ->
            assertTrue(eventually(true) { shell.value(LookKeys.State).axis(Colour.id) != null }, "the manager answers the colour axis")
            val state = shell.value(LookKeys.State)
            assertEquals(ColourApi.VERSION, state.axis(Colour.id)?.contract)
            assertEquals(listOf(LookPacksModule.ID to LookApi.DEFAULT_PACK), state.packs.map { it.moduleId to it.id }, "and offers the default pack")
        }
    }

    @Test
    fun `colour is answered by the themes module's nx provider, which the manager brings in though the document names only the manager`() {
        ModuleAppLevel(dir, CompiledModules, scope, named = setOf(LookApi.ID)).use { shell ->
            assertEquals("nx", eventually("nx") { shell.value(LookKeys.State).axis(Colour.id)?.family })
            assertTrue(ThemesApi.ID in shell.modulesIn.ids.value, "the manager brought the themes module in")
            val celestia = Themes.default.dark.inks[0]
            assertEquals(celestia, eventually(celestia) { shell.value(LookKeys.Answers).of(Colour).inkMain })

            shell.fire(ThemesKeys.Choose, Themes.Lotus.id)
            val lotus = Themes.Lotus.dark.inks[0]
            assertEquals(lotus, eventually(lotus) { shell.value(LookKeys.Answers).of(Colour).inkMain }, "and follows the theme chosen through the module's own command")
        }
    }

    /** A data class of answers, an axis of them, one provider and a pack naming it, as a compiled look module would carry them. */
    private data class Tint(val name: String)

    private object TintAxis : LookAxis<Tint>("test.tint", ApiVersion(1, 0), Tint::class, Tint("base")) {
        override val label = "tint"
    }

    private object WarmTint : LookProvider<Tint> {
        override val label = "warm"
        override val contract = ApiVersion(1, 0)
        override val axis = TintAxis.id
        override val family = "warm"
        override fun open(context: LookContext): LookAnswers<Tint> = LookAnswers.of(Tint("warm"))
    }

    private object TintModule : CompiledModule {
        override val id = "test.look.tint"
        override val name = id
        override val uses = mapOf(LookApi.ID to LookApi.VERSION)
        override val contributions: List<ModuleContribution> = listOf(TintAxis, WarmTint, object : LookPack {
            override val id = "warm"
            override val label = id
            override val providers = mapOf(TintAxis.id to "warm")
        })
    }

    @Test
    fun `a look module the document does not name reaches the manager, before the boot as after it`() {
        val compiled = listOf(LookManagerModule, TintModule)
        ModuleAppLevel(dir, compiled, scope, named = setOf(LookApi.ID)).use { shell ->
            shell.fire(LookKeys.UpdateSettings, SettingsChange { LookChoice.build { pack = "warm" } })
        }
        val boot = bootValues(dir, compiled = compiled, named = setOf(LookApi.ID))
        val bootState = boot[LookKeys.State]
        assertEquals("warm", bootState?.axis(TintAxis.id)?.family, "the boot window opens with the chosen provider")
        ModuleAppLevel(dir, compiled, scope, named = setOf(LookApi.ID)).use { shell ->
            // The live manager opens its providers off this thread, so its state is read once it settled.
            assertEquals(bootState, eventually(bootState) { shell.value(LookKeys.State) })
        }
    }

    @Test
    fun `outside composition every module reads the look the shell draws, the same before the boot as after it`() {
        val compiled = listOf(LookManagerModule, TintModule)
        val named = setOf(LookApi.ID)
        ModuleAppLevel(dir, compiled, scope, named = named).use { shell ->
            shell.fire(LookKeys.UpdateSettings, SettingsChange { LookChoice.build { pack = "warm" } })
        }
        val atBoot = requireNotNull(bootValues(dir, compiled = compiled, named = named)[LookKeys.Answers]) { "the boot answers no snapshot" }
        assertEquals(Tint("warm"), atBoot.of(TintAxis))
        ModuleAppLevel(dir, compiled, scope, named = named).use { shell ->
            assertEquals(atBoot, eventually(atBoot) { shell.value(LookKeys.Answers) }, "the live snapshot is the boot one")
            // What a module that depends on the look sees, not the host's own view.
            val view = shell.moduleView(TintModule.id).get<LookView>()
            assertEquals(atBoot, view.answers.value)
            assertEquals(shell.value(LookKeys.State), view.state.value)
            assertEquals(drawnTint(shell.value(LookKeys.Provide)), view.answers.value.of(TintAxis).name, "and is what the shell is provided")
        }
    }

    /** What [read] gives once it gives [expected], or after five seconds of not, for a manager working off this thread. */
    private fun <T> eventually(expected: T, read: () -> T): T {
        val end = System.currentTimeMillis() + 5000
        while (System.currentTimeMillis() < end) {
            read().let { if (it == expected) return it }
            Thread.sleep(10)
        }
        return read()
    }

    private val chosen = LookChoice.build {
        pack = "material"
        override("colour", "nx")
    }

    @Test
    fun `an axis brought in cannot replace what the host provides around the look`() {
        val compiled = listOf(LookManagerModule, TintModule)
        ModuleAppLevel(dir, compiled, scope, named = setOf(LookApi.ID)).use { shell ->
            shell.fire(LookKeys.UpdateSettings, SettingsChange { LookChoice.build { pack = "warm" } })
            assertEquals("warm", eventually("warm") { shell.value(LookKeys.State).axis(TintAxis.id)?.family })
            var scopeInside: Any? = "unread"
            var tintInside = ""
            onEventThread {
                val scene = ImageComposeScene(8, 8, Density(1f)) {
                    CompositionLocalProvider(LocalScope provides shell.app) {
                        shell.app.read(ShellLookValues.Look).Provide {
                            scopeInside = LocalScope.current
                            tintInside = TintAxis.local.current.name
                        }
                    }
                }
                try {
                    scene.settle(2)
                } finally {
                    scene.close()
                }
            }
            assertSame(shell.app, scopeInside, "the host's app level is still what the look's subtree reads")
            assertEquals("warm", tintInside, "and the axis is answered under its own local")
        }
    }

    @Serializable
    data class TintSettings(val name: String = "plain")

    object TintDomain : SettingsDomain<TintSettings>("tint", TintSettings.serializer()) {
        override fun defaults() = TintSettings()
    }

    private val tintUpdate = CommandKey<SettingsChange<TintSettings>>("test.tint.settings.update", ScopeLevel.App)

    /**
     * A provider that answers the tint its own module's settings hold, before the boot from its module's
     * boot context and after it from its module's store as it changes, and notes under "boot" and "live"
     * whether it could read the look manager's settings as well. [opens] counts how often it opened once
     * the host was up.
     */
    private class OwnTint(private val tried: MutableMap<String, Boolean>, private val opens: AtomicInteger) : LookProvider<Tint> {
        override val label = "own"
        override val contract = ApiVersion(1, 0)
        override val axis = TintAxis.id
        override val family = "own"
        override fun open(context: LookContext): LookAnswers<Tint> {
            val boot = context.boot
            if (boot != null) {
                tried["boot"] = runCatching { boot.settings(LookSettingsDomain) }.isSuccess
                return LookAnswers.of(Tint(boot.settings(TintDomain).name))
            }
            opens.incrementAndGet()
            val stores = context.services.get<SettingsStores>()
            tried["live"] = runCatching { stores.of(LookSettingsDomain) }.isSuccess
            val store = stores.of(TintDomain)
            return LookAnswers.following(store.value.map { Tint(it.name) }.stateIn(context.coroutineScope, SharingStarted.Eagerly, Tint(store.value.value.name)))
        }
    }

    /** A compiled look module with settings of its own, which its provider answers from. */
    private inner class OwnTintModule(tried: MutableMap<String, Boolean>, opens: AtomicInteger = AtomicInteger()) : CompiledModule {
        override val id = "test.look.own"
        override val name = id
        override val contributions: List<ModuleContribution> = listOf(
            TintAxis,
            OwnTint(tried, opens),
            object : LookPack {
                override val id = "own"
                override val label = id
                override val providers = mapOf(TintAxis.id to "own")
            },
            object : KeyContribution {
                override val id = "test.look.own.keys"
                override val label = "Own"
                override fun declare(keys: ModuleKeys) = keys.settings(TintDomain, SourceKey("test.tint.settings", ScopeLevel.App), tintUpdate)
            },
        )
    }

    /** The tint a window drawn in [look] reads. */
    private fun drawnTint(look: LookProvision): String {
        var tint = ""
        onEventThread {
            val scene = ImageComposeScene(8, 8, Density(1f)) { look.Provide { tint = TintAxis.local.current.name } }
            try {
                scene.settle(1)
            } finally {
                scene.close()
            }
        }
        return tint
    }

    @Test
    fun `a provider reads its own module's settings and no other's, the same before the boot as after it`() {
        val tried = HashMap<String, Boolean>()
        val module = OwnTintModule(tried)
        val compiled = listOf(LookManagerModule, module)
        val named = setOf(LookApi.ID, module.id)
        ModuleAppLevel(dir, compiled, scope, named = named).use { shell ->
            shell.fire(LookKeys.UpdateSettings, SettingsChange { LookChoice.build { pack = "own" } })
            shell.fire(tintUpdate, SettingsChange { TintSettings("dusk") })
        }
        val atBoot = drawnTint(ShellLookValues.Look.atBoot(bootValues(dir, compiled = compiled, named = named)))
        ModuleAppLevel(dir, compiled, scope, named = named).use { shell ->
            assertEquals("own", eventually("own") { shell.value(LookKeys.State).axis(TintAxis.id)?.family })
            assertEquals("dusk", atBoot)
            assertEquals(atBoot, drawnTint(shell.value(LookKeys.Provide)), "the shell draws what the boot window drew")

            shell.fire(tintUpdate, SettingsChange { TintSettings("dawn") })
            assertEquals("dawn", eventually("dawn") { drawnTint(shell.value(LookKeys.Provide)) }, "and follows the module's settings as they change")
        }
        assertEquals(mapOf("boot" to false, "live" to false), tried, "the manager's settings are not the provider's to read")
    }

    @Test
    fun `a provider of a module the document does not name has its module brought in, opens once and answers`() {
        dir.resolve(SettingsDomainFiles.DIRECTORY).createDirectories().resolve("tint.json").writeText("""{"schema":1,"value":{"name":"dusk"}}""")
        val tried = HashMap<String, Boolean>()
        val opens = AtomicInteger()
        val module = OwnTintModule(tried, opens)
        val compiled = listOf(LookManagerModule, module)
        val named = setOf(LookApi.ID)
        ModuleAppLevel(dir, compiled, scope, named = named).use { shell ->
            shell.fire(LookKeys.UpdateSettings, SettingsChange { LookChoice.build { pack = "own" } })
        }
        val atBoot = drawnTint(ShellLookValues.Look.atBoot(bootValues(dir, compiled = compiled, named = named)))
        assertEquals("dusk", atBoot, "before the boot it reads its own files, its module brought in or not")
        ModuleAppLevel(dir, compiled, scope, named = named).use { shell ->
            assertEquals("own", eventually("own") { shell.value(LookKeys.State).axis(TintAxis.id)?.family })
            assertEquals(named + module.id, shell.modulesIn.ids.value, "the manager brought its module in")
            assertEquals(atBoot, drawnTint(shell.value(LookKeys.Provide)))

            shell.fire(tintUpdate, SettingsChange { TintSettings("dawn") })
            assertEquals("dawn", eventually("dawn") { drawnTint(shell.value(LookKeys.Provide)) }, "its own command is in, and its answers follow")
            Thread.sleep(300)
            assertEquals(1, opens.get(), "bringing its module in started no round of opening it again")
        }
        assertEquals(mapOf("boot" to false, "live" to false), tried)
    }

    @Test
    fun `the boot window opens in the look the shell then draws`() {
        ModuleAppLevel(dir, listOf(LookManagerModule), scope, named = setOf(LookApi.ID)).use { shell ->
            shell.fire(LookKeys.UpdateSettings, SettingsChange { chosen })
        }
        val boot = bootValues(dir, compiled = listOf(LookManagerModule), named = setOf(LookApi.ID))
        assertNotSame(LookProvision.NONE, ShellLookValues.Look.atBoot(boot))
        ModuleAppLevel(dir, listOf(LookManagerModule), scope, named = setOf(LookApi.ID)).use { shell ->
            assertEquals(chosen, boot[LookKeys.Settings])
            assertEquals(boot[LookKeys.State], eventually(boot[LookKeys.State]) { shell.value(LookKeys.State) })
        }
    }
}
