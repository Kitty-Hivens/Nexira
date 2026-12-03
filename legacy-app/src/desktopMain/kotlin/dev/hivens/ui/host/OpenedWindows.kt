package dev.hivens.ui.host

import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.ui.theme.ProvideInterfaceText
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.rememberWindowState
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.ui.CompositionContent
import dev.hivens.ui.ShellLook
import dev.hivens.ui.ShellLookValues
import dev.hivens.ui.chrome.LocalChromeClose
import dev.hivens.ui.chrome.LocalComposeWindow
import dev.hivens.ui.chrome.LocalWindowHide
import dev.hivens.ui.chrome.LocalWindowHost
import dev.hivens.ui.chrome.LocalWindowState
import dev.hivens.ui.chrome.ProvideDesktopWindowFrame
import dev.hivens.ui.chrome.WindowResizeHandles
import dev.hivens.ui.chrome.allows
import dev.hivens.ui.chrome.minimum
import dev.hivens.ui.chrome.size
import dev.hivens.ui.chrome.titleIn
import dev.hivens.ui.customization.LocalCustomization
import dev.hivens.ui.i18n.nexiraStrings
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
import dev.hivens.window.WindowHost
import dev.hivens.window.WindowManagerProbe
import kotlinx.coroutines.flow.MutableStateFlow
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent

/**
 * A window for each composition of the document drawn that [CompositionWindows] has open, beside the main window: the
 * console, say. Each is a window of the application in its own right, so it lives until it is closed or the launcher
 * quits, whatever the main window does meanwhile, and hiding the main window to the tray leaves it open.
 *
 * [graph] is the launcher's services, which they are drawn inside (see [HostGraph]).
 */
@Composable
fun OpenedWindows(look: ShellLook, graph: LauncherGraph) {
    // Inside the launcher's graph here rather than by the caller, so no caller can open
    // a window without the graph it injects from.
    HostGraph(graph) {
        val windows: CompositionWindows = hostService()
        val store: DocumentStore = hostService()
        val document by store.document.collectAsState()
        val open by windows.open.collectAsState()
        open.forEach { name ->
            val composition = document.compositions[name] ?: return@forEach
            key(name) {
                CompositionWindow(name, composition, WindowId(name.value), WindowOwner.Launcher, windows, look)
            }
        }
    }
}

/**
 * A window for each composition [windows] has open, owned by the composition this is drawn in: a window of its own
 * for each, which goes when that composition goes, whether it closes or the window showing it does. Drawn inside the
 * owner, so the window reads what the owner reads and its level stands under the owner's.
 */
@Composable
fun OwnedCompositionWindows(document: Document, windows: CompositionWindows) {
    val open by windows.open.collectAsState()
    if (open.isEmpty()) return
    // A composition drawn where the host has no window for it, a test say, owns nothing it could be held to.
    val opener = LocalHostWindow.current ?: return
    open.forEach { name ->
        val composition = document.compositions[name] ?: return@forEach
        key(name) {
            CompositionWindow(name, composition, WindowId("${opener.composition}/${name.value}"), WindowOwner.Composition(opener.composition), windows, look = null)
        }
    }
}

/**
 * The window [composition] is shown in, [id] in the host's registry and held by [owner], with its own [WindowHost],
 * its own window level, its own layers and dismiss stack, and the window locals of its own window. It draws in the
 * answers of every axis of the look, read off the app level as the main window reads them. A window apart from any
 * composition is drawn beside the main window and takes the words, the face and the customization the main shell
 * decided through [look], and the kernel's locals. One a composition owns is drawn inside it, has a null [look], and
 * takes all of that from where it is drawn.
 *
 * The frame is what the composition asks of the window when the window is made, and stays that for the window's life:
 * a frame changed by an edit takes hold when the window is made again. A window that wears its own frame gets the
 * pieces the main window's does, read off its own published state: the caption buttons and the drag lane for its
 * widgets to put up, and the resize grips at its edges.
 */
@Composable
private fun CompositionWindow(
    name: CompositionName,
    composition: Composition,
    id: WindowId,
    owner: WindowOwner,
    windows: CompositionWindows,
    look: ShellLook?,
) {
    val frame = remember { composition.frame }
    val appLevel: WidgetScope = hostService()
    val windowState = rememberWindowState(
        placement = if (frame.opensMaximized) WindowPlacement.Maximized else WindowPlacement.Floating,
        width     = frame.size.width.dp,
        height    = frame.size.height.dp,
    )
    val layers = rememberWindowLayers()
    val close = remember(windows, name) { { windows.close(name) } }
    val ownFrame = remember(frame) { ownFrameAllowedBy(frame, WindowManagerProbe.allowsCustomFrame) }

    Apart(look) {
        Window(
            onCloseRequest    = close,
            state             = windowState,
            title             = frame.titleIn(nexiraStrings()),
            alwaysOnTop       = false,
            undecorated       = ownFrame,
            resizable         = frame.resizable,
            // The window's own dismiss stack hears every key first and last, as the
            // main window's does. Escape that nothing in it used closes the topmost
            // of its layers.
            onPreviewKeyEvent = layers.dismiss::onPreviewKeyEvent,
            onKeyEvent        = layers.dismiss::onKeyEvent,
        ) {
            // Attached once the window is on screen. In its first composition the
            // window already has a native handle but is not mapped yet, and the
            // window manager marks only a mapped window as one it manages, so an
            // earlier attach finds nothing to read what it allows from.
            val hosts = remember { MutableStateFlow<WindowHost?>(null) }
            DisposableEffect(window) {
                fun attach() {
                    if (hosts.value != null || !window.isShowing || window.windowHandle == 0L) return
                    hosts.value = WindowHost.attach(window = window, handle = window.windowHandle, customFrame = ownFrame, allows = frame.allows, firstRestore = null, restoreSize = frame.size)
                        .also { host -> frame.minimum?.let(host::keepMinimumSize) }
                }
                val opened = object : WindowAdapter() {
                    override fun windowOpened(e: WindowEvent) = attach()
                }
                window.addWindowListener(opened)
                attach()
                onDispose {
                    window.removeWindowListener(opened)
                    hosts.value?.close()
                    hosts.value = null
                }
            }
            val host by hosts.collectAsState()
            val scope = rememberCoroutineScope()
            val backend = remember(hosts) {
                DesktopWindowBackend(hosts, scope, WindowCommand.entries.toSet(), frame, ownFrame, onClose = close)
            }
            // Asked for again while it is open: it comes to the front.
            LaunchedEffect(windows, name, backend) {
                windows.raises.collect { raised -> if (raised == name) backend.raise() }
            }

            // Apart from any composition, the kernel's locals around the window's level: the
            // app level among them is what the window's own level is made under. One a
            // composition owns stands under the owner's level, which it has from where it is.
            Kernel(look) {
            CompositionLocalProvider(
                LocalComposeWindow         provides window,
                LocalWindowHost            provides host,
                LocalWindowState           provides windowState,
                LocalChromeClose           provides close,
                LocalWindowHide            provides close,
            ) {
                appLevel.read(ShellLookValues.Look).Provide {
                    HostedWindow(id, owner, backend) {
                        // Inside the window's level, which publishes what the frame offers.
                        ProvideDesktopWindowFrame(window, host, close) {
                            // Around the theme, as in the main window: the layers belong to the
                            // window, and a layer takes its theme from where it is opened.
                            LayerHost(layers, Modifier.fillMaxSize()) {
                                Themed(look) {
                                    NxSurface(SurfaceKind.Page, Modifier.fillMaxSize(), shape = RectangleShape) {
                                        CompositionContent(name, composition.start)
                                    }
                                }
                                // Over the content, as in the main window. They stand down by what the window publishes.
                                host?.let { WindowResizeHandles(window = window, host = it) }
                            }
                        }
                    }
                }
            }
            } // end Kernel
        }
    }
}

/** The words and the customization the main shell decided, for a window apart from any composition. One drawn inside a composition has them already. */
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
