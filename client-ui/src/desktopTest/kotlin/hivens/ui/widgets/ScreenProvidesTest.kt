package hivens.ui.widgets

import hivens.services.Declarations
import hivens.ui.testGraph
import hivens.launcher.di.LauncherGraph
import hivens.ui.host.HostGraph
import hivens.ui.feature.catalogue.project.ProjectPageSource
import hivens.ui.feature.catalogue.project.sampleProjectPage
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import hivens.catalogue.api.ProjectTarget
import hivens.themes.Themes
import hivens.themes.api.ThemesKeys
import hivens.ui.Standing
import hivens.background.api.BackgroundSettings
import hivens.catalogue.pack.page.CataloguePackDetailScreen
import hivens.catalogue.pack.page.CataloguePackPageHost
import hivens.catalogue.pack.page.CataloguePackPageModule
import hivens.ui.feature.catalogue.project.ModDetailScreen
import hivens.ui.i18n.ShippedLanguageProvider
import hivens.ui.onEventThread
import hivens.ui.settle
import hivens.ui.theme.NxThemed
import hivens.ui.uiCommandRegistry
import hivens.ui.uiDataRegistry
import hivens.about.page.AboutSurface
import hivens.ui.widgets.modules.CompiledModules
import hivens.theme.picker.page.ThemePickerSurface
import hivens.widget.api.LocalMisplacedWidget
import hivens.widget.api.LocalScope
import hivens.widget.api.LocalWidgetCommandRegistry
import hivens.widget.api.LocalWidgetDataRegistry
import hivens.widget.api.LocalWidgetRegistry
import hivens.widget.api.WidgetDescriptor
import hivens.widget.api.WidgetRegistry
import hivens.widget.api.WidgetScope
import hivens.widget.api.flowSource
import hivens.widget.generated.GeneratedWidgetRegistry
import hivens.widget.model.FlowSpec
import hivens.widget.model.ScopeLevel
import hivens.widget.model.SlotContent
import hivens.widget.model.WidgetInstance
import hivens.widget.model.WidgetKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import hivens.widget.api.CompiledModule
import hivens.widget.api.KeyContribution
import hivens.widget.api.ModuleKeys
import hivens.widget.api.SourceFactory
import hivens.widget.api.CommandFactory
import hivens.widget.model.SourceKey
import hivens.widget.model.CommandKey
import hivens.services.SettingsDomain
import hivens.services.SettingsChange
import hivens.services.ServiceContext
import kotlin.reflect.KClass

/**
 * What a screen declares it hands the widgets in its slots (@Widget(hands = ...)) is what
 * it actually hands them: a probe widget needing every declared key is put in each of the
 * screen's slots, the screen is drawn in a page of its own, and the probe has to draw
 * rather than be found misplaced.
 *
 * The catalogue's pages are drawn with no catalogue module behind them: what they
 * hand their widgets is the screen's own, so it is there whether or not the module
 * answers the page.
 */
@OptIn(ExperimentalComposeUiApi::class)
class ScreenProvidesTest {

    private val data = uiDataRegistry(
        activity         = MutableStateFlow(emptyList()),
        notifications    = MutableStateFlow(emptyList()),
        doNotDisturb     = MutableStateFlow(false),
        sslBypass        = flowSource(MutableStateFlow(false)),
        background       = MutableStateFlow(BackgroundSettings()),
    )

    private val commands = uiCommandRegistry({}, {}, {})

    init {
        // The launcher's screens module declares what its pages hand their widgets, and a page that is a module of its
        // own declares its own. This probe draws the screens without bringing either in, so it declares the same here.
        data.declare(ProjectPageSource, ::sampleProjectPage)
        declareOwned(CataloguePackPageModule)
    }

    /** Declares into [data] what [module] says its pages hand their own widgets, each with its sample. */
    private fun declareOwned(module: CompiledModule) {
        val keys = object : ModuleKeys {
            override fun <T> source(key: SourceKey<T>, sample: (() -> T)?, factory: SourceFactory<T>) = Unit
            override fun <P> command(key: CommandKey<P>, factory: CommandFactory<P>) = Unit
            override fun <T> owned(key: SourceKey<T>, sample: (() -> T)?) = data.declare(key, checkNotNull(sample) { "${key.id} has no sample" })
            override fun owned(key: CommandKey<*>) = Unit
            override fun <T : Any> settings(domain: SettingsDomain<T>, source: SourceKey<T>, update: CommandKey<SettingsChange<T>>) = Unit
            override fun <T : Any> service(level: ScopeLevel, type: KClass<T>, make: (ServiceContext) -> T) = Unit
        }
        module.contributions.filterIsInstance<KeyContribution>().forEach { it.declare(keys) }
    }

    /** The services of an app level that also holds [services], which is where a screen drawn below it reads from. */
    private fun graph(services: Declarations.() -> Unit): LauncherGraph = testGraph { graph ->
        single { WidgetScope.app(data, graph.app, Dispatchers.Unconfined, commands) }
        services()
    }

    /** The screen widget of [kind], the launcher's own or that of a page that is a module of its own. */
    private fun screenOf(kind: String): WidgetDescriptor? =
        GeneratedWidgetRegistry[WidgetKind(kind)] ?: CompiledModules.firstNotNullOfOrNull { it.widgets[WidgetKind(kind)] }

    private class Probe(override val needs: List<String>, val drew: MutableList<String>) : WidgetDescriptor {
        override val kind = WidgetKind("test.probe")
        override val displayName = "Probe"
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) {
            drew += instance.instanceId
        }
    }

    /**
     * Draws [screen], the container [kind] that once drew [surface], with a probe in every slot it declares, and says
     * what the probes drew and what they missed.
     */
    private fun probe(
        surface: String,
        kind: String,
        services: Declarations.() -> Unit = {},
        screen: @Composable (WidgetInstance) -> Unit,
    ): Pair<List<String>, Set<String>> {
        val graph = graph(services)
        val app: WidgetScope = graph.get()
        val provides = screenOf(kind)?.hands.orEmpty()
        val drew = ArrayList<String>()
        val missed = HashSet<String>()
        val descriptor = Probe(provides, drew)
        val registry = object : WidgetRegistry {
            override fun all() = mapOf(descriptor.kind to descriptor)
            override fun get(kind: WidgetKind) = descriptor.takeIf { it.kind == kind }
        }
        val slots = screenOf(kind)?.slots.orEmpty()
        val container = WidgetInstance(
            kind = WidgetKind(kind),
            instanceId = kind,
            children = slots.associateWith {
                SlotContent(widgets = listOf(WidgetInstance(kind = descriptor.kind, instanceId = "probe-${it.value}")), flow = FlowSpec.Column)
            },
        )
        onEventThread {
            val scene = ImageComposeScene(1200, 800, density = Density(1f)) {
                HostGraph(graph) {
                    ShippedLanguageProvider("en") {
                        NxThemed(Themes.default, dark = true) {
                            CompositionLocalProvider(
                                LocalWidgetDataRegistry provides data,
                                LocalWidgetCommandRegistry provides commands,
                                LocalScope provides app,
                                LocalWidgetRegistry provides registry,
                                LocalMisplacedWidget provides { _, _, missing -> missed += missing },
                            ) {
                                ChildLevel(ScopeLevel.Composition) {
                                    ChildLevel(ScopeLevel.Page) { Box(Modifier.fillMaxSize()) { Standing(container, screen) } }
                                }
                            }
                        }
                    }
                }
            }
            try {
                scene.settle(6)
            } finally {
                scene.close()
                graph.close()
            }
        }
        assertTrue(slots.isNotEmpty(), "$kind declares no slots, so nothing was probed")
        return drew to missed
    }

    @Test
    fun `the theme picker hands its widgets what it declares`() {
        // The themes on offer and the one in use are the app's values here rather than the
        // themes module's answers, since this probe's services hold no manager to answer them.
        data.register(ThemesKeys.Offered, flowSource(MutableStateFlow(Themes.all)))
        data.register(ThemesKeys.Active, flowSource(MutableStateFlow(Themes.default)))
        val (drew, missed) = probe("theme.picker", "screen.theme.picker") { ThemePickerSurface(it) }
        assertEquals(emptySet(), missed)
        assertTrue(drew.isNotEmpty())
    }

    @Test
    fun `the about page hands its widgets what it declares`() {
        // The page keeps no update of its own: its panel reads the update module's keys.
        val (drew, missed) = probe("about", "screen.about") { AboutSurface(it, onBack = {}) }
        assertEquals(emptySet(), missed)
        assertTrue(drew.isNotEmpty())
    }

    @Test
    fun `a catalogue pack's page hands its widgets what it declares`() {
        val (drew, missed) = probe("catalogue.pack", "screen.catalogue.pack") {
            CataloguePackDetailScreen(it, origin = "Mirror", packId = "probe", onBack = {}, onInstalled = {}, host = NoPlayer)
        }
        assertEquals(emptySet(), missed)
        assertTrue(drew.isNotEmpty())
    }

    @Test
    fun `a project's page hands its widgets what it declares`() {
        val (drew, missed) = probe("project", "screen.project") {
            ModDetailScreen(it, target = ProjectTarget.Catalogue("probe"), onOpenVersion = { _, _ -> })
        }
        assertEquals(emptySet(), missed)
        assertTrue(drew.isNotEmpty())
    }

    @Test
    fun `each screen declares the keys it hands, under the ids its keys have`() {
        fun hands(kind: String) = screenOf(kind)?.hands.orEmpty()
        assertEquals(emptyList(), hands("screen.about"), "the update panel reads the update module's keys, the page hands none")
        assertEquals(listOf("catalogue.pack.page"), hands("screen.catalogue.pack"))
        assertEquals(listOf(ProjectPageSource.id), hands("screen.project"))
        assertEquals(emptyList(), hands("screen.theme.picker"))
    }

    /** A window that plays no video, which a probe of what a page hands its widgets never asks for. */
    private object NoPlayer : CataloguePackPageHost {
        @Composable
        override fun FullscreenVideo(url: String, posterUrl: String?, onDismiss: () -> Unit) = Unit
    }
}
