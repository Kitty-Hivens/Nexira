package dev.hivens.ui.host

import dev.hivens.widget.api.widgets
import dev.hivens.widget.model.WidgetKind
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.console.page.ConsolePageModule
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.ui.testGraph
import dev.hivens.ui.levelServices
import kotlinx.coroutines.flow.MutableStateFlow
import dev.hivens.widget.api.flowSource
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.themes.Themes
import dev.hivens.ui.CompositionContent
import dev.hivens.ui.i18n.ShippedLanguageProvider
import dev.hivens.ui.layout.DocumentStore
import dev.hivens.ui.navigation.LauncherConfigs
import dev.hivens.ui.onEventThread
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import dev.hivens.ui.uiCommandRegistry
import dev.hivens.ui.utils.ConsoleSettingsStore
import dev.hivens.console.GameConsoleService
import dev.hivens.ui.widgets.modules.NoWidgetModuleHost
import dev.hivens.ui.widgets.modules.WidgetModules
import dev.hivens.ui.widgets.state.WidgetStateStore
import dev.hivens.widget.api.LocalScope
import dev.hivens.widget.api.LocalWidgetCommandRegistry
import dev.hivens.widget.api.LocalWidgetDataRegistry
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.LocalWidgetServiceRegistry
import dev.hivens.widget.api.LocalWidgetStateHost
import dev.hivens.widget.api.WidgetCommandRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.WidgetServiceRegistry
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.StandardDocument
import kotlin.test.AfterTest
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.jetbrains.skia.Bitmap
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What a window of a composition draws inside itself, drawn off screen with exactly what such a window is handed: the
 * launcher's graph and the kernel's locals. The console's window once drew with less than its widget reads and took
 * the interface down every time it opened, and again at every restart, since the window stays open across one.
 */
@OptIn(ExperimentalComposeUiApi::class)
class CompositionWindowContentTest {

    private val dir = Files.createTempDirectory("composition-window-")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val json = Json { ignoreUnknownKeys = true }
    private val paths = PlatformPaths(
        osName = "linux",
        home = dir,
        bootstrapDataDir = { null },
        env = { name -> if (name == "NEXIRA_DATA_DIR") dir.toString() else null },
    )
    private val console = GameConsoleService(paths)

    /** The host's own widgets and the console page's, which draws the console's composition. */
    private val withConsole = object : WidgetRegistry {
        override fun all(): Map<WidgetKind, WidgetDescriptor> = GeneratedWidgetRegistry.all() + ConsolePageModule.widgets.all()
        override fun get(kind: WidgetKind): WidgetDescriptor? = GeneratedWidgetRegistry[kind] ?: ConsolePageModule.widgets[kind]
    }

    /** The launcher's graph as far as a window drawing widgets reaches into it. */
    private val graph = testGraph { graph ->
        levelServices()
        single { ConsoleSettingsStore(dir.resolve("console.json"), json, scope) }
        single<Document> { StandardDocument.load() }
        single { DocumentStore(dir.resolve("interface.json"), { get<Document>() }) }
        single { WidgetModules(dir.resolve("widgets"), dir.resolve("widget-modules.json"), json, withConsole, scope, NoWidgetModuleHost) }
        single { WidgetServiceRegistry() }
        // What the console reads, answered the way the host answers it.
        single {
            WidgetDataRegistry().apply {
                register(ConsoleKeys.Settings, flowSource(get<ConsoleSettingsStore>().settings))
                register(ConsoleKeys.Console, flowSource(MutableStateFlow(console)))
            }
        }
        single { uiCommandRegistry({}, {}, {}) }
        single { WidgetStateStore(dir.resolve("widget-state.json"), json, scope) }
        single { WidgetScope.app(get(), graph.app, Dispatchers.Unconfined, get()) }

    }

    @AfterTest
    fun tearDown() {
        graph.close()
        runBlocking { console.close() }
        scope.cancel()
        dir.toFile().deleteRecursively()
    }

    @Test
    fun `the kernel's locals are the graph's own`() {
        val seen = ArrayList<Any?>()
        onEventThread {
            val scene = ImageComposeScene(10, 10, density = Density(1f)) {
                HostGraph(graph) {
                    KernelLocals {
                        seen += LocalWidgetRegistry.current
                        seen += LocalWidgetDataRegistry.current
                        seen += LocalWidgetCommandRegistry.current
                        seen += LocalWidgetServiceRegistry.current
                        seen += LocalWidgetStateHost.current
                        seen += LocalScope.current
                    }
                }
            }
            try {
                scene.render().close()
            } finally {
                scene.close()
            }
        }
        assertEquals(
            listOf<Any?>(
                graph.get<WidgetModules>().state.value.registry, graph.get<WidgetDataRegistry>(), graph.get<WidgetCommandRegistry>(),
                graph.get<WidgetServiceRegistry>(), graph.get<WidgetStateStore>(), graph.get<WidgetScope>(),
            ),
            seen,
        )
    }

    @Test
    fun `the console's composition draws the console inside the kernel's locals and nothing more`() {
        val errors = ArrayList<Throwable>()
        var inked = 0
        val start = StandardDocument.load().compositions.getValue(LauncherConfigs.ConsoleComposition).start
        onEventThread {
            val scene = ImageComposeScene(600, 400, density = Density(1f), coroutineContext = Dispatchers.Unconfined + CoroutineExceptionHandler { _, e -> errors += e }) {
                HostGraph(graph) {
                    KernelLocals {
                        ShippedLanguageProvider("en") {
                            NxThemed(Themes.default, dark = true) {
                                CompositionContent(LauncherConfigs.ConsoleComposition, start)
                            }
                        }
                    }
                }
            }
            try {
                val image = scene.render(scene.settle(6))
                val bitmap = Bitmap.makeFromImage(image)
                try {
                    val info = bitmap.imageInfo
                    val pixels = checkNotNull(bitmap.readPixels(info, info.minRowBytes, 0, 0))
                    inked = (pixels.indices step 4).count { pixels[it + 3] != 0.toByte() }
                } finally {
                    bitmap.close()
                    image.close()
                }
            } finally {
                scene.close()
            }
        }
        assertEquals(emptyList(), errors.map { it.toString() })
        assertTrue(inked > 2_000, "the console itself was drawn ($inked pixels)")
    }
}
