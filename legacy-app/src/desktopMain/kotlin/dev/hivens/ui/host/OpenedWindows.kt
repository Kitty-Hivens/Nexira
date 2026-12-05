package dev.hivens.ui.host

import dev.hivens.app.windows.AppWindow
import dev.hivens.app.windows.AppWindows
import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.toolkit.compose.ComposeUi
import dev.hivens.ui.host.hostServiceOrNull
import dev.hivens.ui.theme.ProvideInterfaceText
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.ui.CompositionContent
import dev.hivens.ui.ShellLook
import dev.hivens.ui.ShellLookValues
import dev.hivens.ui.chrome.LocalChromeClose
import dev.hivens.ui.chrome.LocalFrameRegions
import dev.hivens.ui.chrome.LocalWindow
import dev.hivens.ui.chrome.LocalWindowHide
import dev.hivens.ui.chrome.ProvideDesktopWindowFrame
import dev.hivens.ui.chrome.allows
import dev.hivens.ui.chrome.minimum
import dev.hivens.ui.chrome.size
import dev.hivens.ui.chrome.titleIn
import dev.hivens.ui.customization.LocalCustomization
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.layers.LayerHost
import dev.hivens.ui.layers.rememberWindowLayers
import dev.hivens.ui.layout.DocumentStore
import dev.hivens.ui.read
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.model.Composition
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.Document
import dev.hivens.window.FrameRegions
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowChrome
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.api.WindowSurface
import dev.hivens.window.keepMinimumSize
import dev.hivens.window.useFrameRegions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("dev.hivens.ui.host.OpenedWindows")

/** How wide the band along each edge of a window that draws its own frame is, in pixels. */
private const val GRIP_PIXELS = 6

/**
 * A window for each composition of the document drawn that [CompositionWindows] has open, beside the main window: the
 * console, say. Each is a window of the application in its own right, so it lives until it is closed or the launcher
 * quits, whatever the main window does meanwhile, and hiding the main window to the tray leaves it open.
 *
 * Opened by asking the application for a window rather than by drawing one. A window on the host is a thing that is
 * opened and closed, not something a composition declares and the framework reconciles, so what is composed here is
 * an effect that watches which compositions are open and tells the application about it. Nothing is drawn by this
 * call itself.
 *
 * [graph] is the launcher's services, which they are drawn inside (see [HostGraph]).
 */
@Composable
fun OpenedWindows(look: ShellLook, graph: LauncherGraph) {
    HostGraph(graph) {
        val app: AppWindows<ComposeUi> = hostService()
        val platform: Platform = hostService()
        val windows: CompositionWindows = hostService()
        val store: DocumentStore = hostService()
        val appLevel: WidgetScope = hostService()
        val registry: WindowRegistry = hostService()
        val surface: WindowSurface = hostService()

        LaunchedEffect(app, windows) {
            val opener = CompositionWindowOpener(app, platform, registry, appLevel, graph, look, surface)
            opener.follow(windows, look.words) { name -> store.document.value.compositions[name] }
        }
    }
}

/**
 * The windows a composition owns: one for each composition [windows] has open, which goes when the composition that
 * owns it goes, whether it closes or the window showing it does.
 */
@Composable
fun OwnedCompositionWindows(document: Document, windows: CompositionWindows) {
    val open by windows.open.collectAsState()
    // Asked for rather than required, every one of them: a composition is drawn in places with no application to open
    // a window with, an off-screen render of a widget or a test say, and there it owns no windows at all.
    val app: AppWindows<ComposeUi>? = hostServiceOrNull()
    val platform: Platform? = hostServiceOrNull()
    val registry: WindowRegistry? = hostServiceOrNull()
    val appLevel: WidgetScope? = hostServiceOrNull()
    val graph: LauncherGraph? = hostServiceOrNull()
    val surface: WindowSurface? = hostServiceOrNull()
    // A composition drawn where the host has no window for it owns nothing it could be held to.
    val opener = LocalHostWindow.current
    if (open.isEmpty() || opener == null) return
    if (app == null || platform == null || registry == null || appLevel == null || graph == null || surface == null) return
    // Read here, where there is a composition to read it in: a window is titled when it opens, which is outside one.
    val words = appLevel.read(ShellLookValues.Words)
    LaunchedEffect(app, windows, opener, words) {
        CompositionWindowOpener(app, platform, registry, appLevel, graph, look = null, surface = surface, under = opener.composition.value)
            .follow(windows, words) { name -> document.compositions[name] }
    }
}

/**
 * Opens and closes the windows the compositions are shown in, following what [CompositionWindows] says.
 *
 * One of these per owner: the launcher itself, whose windows take the words, the face and the customization the main
 * shell decided through [look], and a composition, whose windows are drawn in what it is drawn in and have none of
 * their own.
 */
private class CompositionWindowOpener(
    private val app: AppWindows<ComposeUi>,
    private val platform: Platform,
    private val registry: WindowRegistry,
    private val appLevel: WidgetScope,
    private val graph: LauncherGraph,
    private val look: ShellLook?,
    private val surface: WindowSurface,
    private val under: String? = null,
) {
    private val open = HashMap<CompositionName, AppWindow<ComposeUi>>()

    /** Follows [windows] until cancelled, opening and closing as it says, and taking every window down on the way out. */
    suspend fun follow(
        windows: CompositionWindows,
        words: dev.hivens.i18n.api.Translator,
        compositionOf: (CompositionName) -> Composition?,
    ) {
        val scope = CoroutineScope(platform.main)
        scope.launch {
            windows.raises.collect { name -> open[name]?.window?.raise() }
        }
        try {
            windows.open.collectLatest { names ->
                (open.keys - names).toList().forEach { gone ->
                    open.remove(gone)?.close()
                }
                names.filter { it !in open }.forEach { name ->
                    val composition = compositionOf(name) ?: return@forEach
                    runCatching { openOne(name, composition, windows, words) }
                        .onFailure { log.error("The window for '{}' would not open", name.value, it) }
                }
            }
        } finally {
            open.values.toList().forEach { it.close() }
            open.clear()
            scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        }
    }

    private fun openOne(
        name: CompositionName,
        composition: Composition,
        windows: CompositionWindows,
        words: dev.hivens.i18n.api.Translator,
    ) {
        val frame = composition.frame
        val ownFrame = ownFrameAllowedBy(frame, wmLeavesFrame = true)
        val regions = FrameRegions()
        val close = { windows.close(name) }
        val window = app.open(
            spec = WindowSpec(
                title = frame.titleIn(words.strings(NexiraStrings.NAMESPACE)),
                width = frame.size.width,
                height = frame.size.height,
                minWidth = frame.minWidth.coerceAtLeast(0),
                minHeight = frame.minHeight.coerceAtLeast(0),
                allows = frame.allows,
                chrome = if (ownFrame) WindowChrome.None else WindowChrome.System,
                visibility = if (frame.opensMaximized) WindowVisibility.Maximized else WindowVisibility.Normal,
                // The same kind the application settled on: a window made for one way of drawing cannot be drawn
                // the other way, and this application draws every window through one thing.
                surface = surface,
            ),
            content = ComposeUi {},
            // Closing the window closes the composition, which is what takes this window out of the list.
            onCloseRequest = { close() },
            // Closing the window is not enough on its own: the composition it showed would still be in the open set,
            // so asking for it again would change nothing and the window would never come back for the rest of the
            // session. The composition goes too, which is what the main window's own crash path does and what
            // nothing did for these.
            onCrash = { which, _ ->
                which.close()
                open.remove(name)
                close()
            },
        )
        open[name] = window
        if (ownFrame) window.window.useFrameRegions(regions, GRIP_PIXELS)
        val id = WindowId(under?.let { "$it/${name.value}" } ?: name.value)
        val owner = under?.let { WindowOwner.Composition(CompositionId(it)) } ?: WindowOwner.Launcher
        window.reopen(ComposeUi { Content(window.window, regions, name, composition, frame, ownFrame, id, owner, close) })
    }

    /**
     * What is drawn in the window: its own level in the host's registry, its own layers and dismiss stack, and the
     * window locals of its own window. It draws in the answers of every axis of the look, read off the app level as
     * the main window reads them.
     */
    @Composable
    private fun Content(
        window: Window,
        regions: FrameRegions,
        name: CompositionName,
        composition: Composition,
        frame: dev.hivens.widget.model.Frame,
        ownFrame: Boolean,
        id: WindowId,
        owner: WindowOwner,
        close: () -> Unit,
    ) {
        HostGraph(graph) {
            val layers = rememberWindowLayers()
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val backend = remember(window) {
                DesktopWindowBackend(
                    window = window,
                    platform = platform,
                    scope = scope,
                    commands = WindowCommand.entries.toSet(),
                    frame = frame,
                    ownFrame = ownFrame,
                    regions = regions,
                    onClose = close,
                )
            }
            frame.minimum?.let { least ->
                LaunchedEffect(window, least) { window.keepMinimumSize(least, platform) }
            }
            Apart(look) {
                // Apart from any composition, the kernel's locals around the window's level: the app level among them
                // is what the window's own level is made under. One a composition owns stands under the owner's level,
                // which it has from where it is.
                Kernel(look) {
                    CompositionLocalProvider(
                        LocalWindow provides window,
                        LocalFrameRegions provides regions,
                        LocalChromeClose provides close,
                        LocalWindowHide provides close,
                    ) {
                        appLevel.read(ShellLookValues.Look).Provide {
                            HostedWindow(id, owner, backend, registry) {
                                // Inside the window's level, which publishes what the frame offers.
                                ProvideDesktopWindowFrame(window, regions, close) {
                                    // Around the theme, as in the main window: the layers belong to the window, and a
                                    // layer takes its theme from where it is opened.
                                    LayerHost(layers, Modifier.fillMaxSize()) {
                                        Themed(look) {
                                            NxSurface(SurfaceKind.Page, Modifier.fillMaxSize(), shape = RectangleShape) {
                                                CompositionContent(name, composition.start)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The words and the customization the main shell decided, for a window apart from any composition. One drawn inside a
 * composition has them already.
 */
@Composable
private fun Apart(look: ShellLook?, content: @Composable () -> Unit) {
    if (look == null) {
        content()
    } else {
        CompositionLocalProvider(LocalTranslator provides look.words, LocalCustomization provides look.customization, content = content)
    }
}

/** The bridge to the look for a window apart. One a composition owns is drawn in the bridge of its owner already. */
@Composable
private fun Themed(look: ShellLook?, content: @Composable () -> Unit) {
    if (look == null) content() else ProvideInterfaceText(look.interfaceText, content)
}

@Composable
private fun Kernel(look: ShellLook?, content: @Composable () -> Unit) {
    if (look == null) content() else KernelLocals(content)
}
