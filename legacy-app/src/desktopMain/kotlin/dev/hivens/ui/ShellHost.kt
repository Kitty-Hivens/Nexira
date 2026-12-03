package dev.hivens.ui

import dev.hivens.ui.theme.NxColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import dev.hivens.core.platform.OS
import dev.hivens.launcher.platform.AppRelauncher
import dev.hivens.ui.bootstrap.GuiBootstrap
import dev.hivens.ui.chrome.OPENING_FLOOR
import dev.hivens.ui.chrome.size
import dev.hivens.ui.chrome.titleIn
import dev.hivens.ui.generated.resources.Res
import dev.hivens.ui.generated.resources.icon
import dev.hivens.ui.host.OpenedWindows
import dev.hivens.ui.host.ownFrameAllowedBy
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.layout.DocumentStore
import dev.hivens.ui.threshold.BootOutcome
import dev.hivens.ui.threshold.BootStage
import dev.hivens.ui.threshold.ThresholdOverlay
import dev.hivens.ui.update.StartupUpdate
import dev.hivens.boot.api.BootKeys
import dev.hivens.i18n.api.LocalTranslator
import androidx.compose.runtime.CompositionLocalProvider
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.Frame
import dev.hivens.window.SavedWindow
import dev.hivens.window.WindowManagerProbe
import dev.hivens.window.currentWorkAreas
import dev.hivens.window.fillUnpainted
import dev.hivens.window.openingFrame
import dev.hivens.window.screenWorkArea
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.painterResource
import java.awt.Color as AwtColor

/**
 * Late-bound window callbacks. The window is created BEFORE the services exist, so
 * its close / key handlers cannot capture shell services at creation time;
 * the shell content assigns the real handlers once it mounts. Plain vars,
 * not State -- the window reads them at event time, not composition time.
 */
class WindowChromeHooks(defaultClose: () -> Unit) {
    var onCloseRequest: () -> Unit = defaultClose
    /** Sees every key before anything focused does. */
    var onPreviewKey: (KeyEvent) -> Boolean = { false }
    /** Sees a key after everything focused has left it. */
    var onKey: (KeyEvent) -> Boolean = { false }
}

/**
 * The main window, owned from the first frame to process exit, and once the boot
 * is done the console window beside it. Boot happens
 * BEHIND it: while the boot thread runs, the [ThresholdOverlay] covers the
 * canvas; when [outcomeFlow] flips to Ready the shell content mounts UNDER
 * the still-opaque overlay (masking its expensive first composition), and
 * the overlay's flood transition reveals it. Content switches, the window
 * never remaps -- the whole point on XWayland, where window recreation is
 * a visible flash.
 *
 * Window-creation-time values that normally live in the services come from before
 * it: the frame the composition asks for from the document drawn, read off the
 * disk the way the store reads it ([GuiBootstrap.PreBoot.document]) until the
 * store exists, which a shell made again after a crash reads it from instead, and
 * the words and the look from what the modules compiled in answered before the boot
 * ([GuiBootstrap.PreBoot.boot]). The boot screen is drawn day or night as that look
 * answers whether it is dark. Once the boot is ready,
 * the shell and the console each draw themselves inside the boot's own services,
 * which is never registered globally.
 *
 * A composition opened in a window of its own, the console say, is a window of the
 * application in its own right, a sibling of the main window here rather than a part
 * of its content: hiding the main window to the tray leaves it open, and quitting ends
 * the application and every window with it. It draws in the look the main shell
 * publishes to [ShellLook].
 */
@Composable
fun ApplicationScope.ShellHost(
    pre: GuiBootstrap.PreBoot,
    outcomeFlow: StateFlow<BootOutcome?>,
    stageFlow: StateFlow<BootStage>,
    startupUpdate: StartupUpdate,
    isRestart: Boolean = false,
) {
    val outcome by outcomeFlow.collectAsState()

    // What the composition asks of its window, in the document drawn, fixed for the window's life. Whether the
    // window wears its own frame is that and what the window manager allows, decided here once.
    val frame = remember { drawnDocument(pre, outcomeFlow.value).startComposition?.frame ?: Frame() }
    val undecorated = remember(frame) { ownFrameAllowedBy(frame, WindowManagerProbe.allowsCustomFrame) }
    // Opens the way it was left: maximised, or as a window with the frame it had.
    // A first run opens the way the frame asks, and under a window manager that places
    // windows itself it is born at the size that will be (see [openingFrame]).
    //
    // The OS owns the maximised geometry per its own rules -- never a
    // hand-computed frame -- and a tiling compositor assigns the frame regardless
    // of what we ask for.
    //
    // The size still matters before any of that happens: Compose draws one frame
    // before showing the window, sized to this request, so asking for less than
    // the window becomes leaves the rest of the frame bare white. That is what a
    // tiled launcher did with the old 1100x720 -- see [initialWindowSize].
    val opening = remember {
        val areas = currentWorkAreas()
        openingFrame(
            saved     = SavedWindow.read(pre.core.initialPaths.dataDir),
            workAreas = areas,
            primary   = areas.firstOrNull() ?: screenWorkArea(null),
            restore   = frame.size,
            floor     = OPENING_FLOOR,
            placeable = WindowManagerProbe.allowsCustomFrame,
            firstMaximized = frame.opensMaximized,
        )
    }
    // Windows is the one system where an app decides how big its maximised window
    // is: it asks the app, and AWT answers with the whole monitor for a frame that
    // has no border of its own, taskbar included. maximizedBounds is that answer,
    // and it has to be in place before the window is maximised, so there the
    // window is created as a window over its work area and maximised from inside
    // (below). Elsewhere the window manager works the size out, and asking for it
    // at creation is the state it reads before the window maps.
    val maximizeFromInside = opening.maximized && OS.isWindows
    val windowState = rememberWindowState(
        placement = if (opening.maximized && !maximizeFromInside) WindowPlacement.Maximized else WindowPlacement.Floating,
        position  = if (WindowManagerProbe.allowsCustomFrame) WindowPosition(opening.bounds.x.dp, opening.bounds.y.dp)
                    else WindowPosition.PlatformDefault,
        size      = DpSize(opening.bounds.width.dp, opening.bounds.height.dp),
    )
    val visibleState = remember { mutableStateOf(true) }
    val chrome = remember { WindowChromeHooks(defaultClose = { exitApplication() }) }
    val windowIcon = painterResource(Res.drawable.icon)
    // The window speaks and is drawn before any module's keys are up, so it reads what the
    // modules compiled in answered before the boot, which the pre-boot started working out off
    // this thread (see PreBoot.boot), and the shell's fallbacks for what none answered.
    val boot = remember { pre.boot.join() }
    val bootWords = remember(boot) { ShellLookValues.Words.atBoot(boot) }
    val thresholdStrings = remember(bootWords) { bootWords.strings(NexiraStrings.NAMESPACE) }
    val look = remember { ShellLook(words = bootWords) }
    // The look the boot window opens in, the person's choice as the look manager answered it before
    // the boot. The shell's own look takes its place inside once it mounts.
    val bootLook = remember(boot) { ShellLookValues.Look.atBoot(boot) }
    // The screen the boot is drawn behind, as a module answered it, none where the document names no such module.
    val bootScreen = remember(boot) { boot[BootKeys.Screen] }

    // A recovery restart with boot already done skips the threshold entirely
    // (no black frame). The restart flag is EXPLICIT, not inferred from the
    // outcome: a first boot that finishes before this first composition must
    // still play the threshold -- the readout always shows -- and must keep
    // masking the shell's expensive first composition. A restart that crashed
    // MID-boot (outcome still null) also keeps the threshold, or the window
    // would sit empty until boot lands.
    var thresholdDone by remember { mutableStateOf(isRestart && outcomeFlow.value is BootOutcome.Ready) }

    Window(
        onCloseRequest = { chrome.onCloseRequest() },
        state          = windowState,
        visible        = visibleState.value,
        title          = frame.titleIn(thresholdStrings),
        // Replace the OS title bar with our own -- but ONLY where the window
        // manager leaves the frame to the window (WindowManagerProbe). One that
        // manages every window itself draws no title bar to replace, and an
        // undecorated AWT window there ignores its external fullscreen state
        // (_NET_WM_STATE_FULLSCREEN), so super+F breaks.
        // Peeked before the services because flipping undecorated later recreates the
        // AWT peer -- a visible flash.
        undecorated    = undecorated,
        resizable      = frame.resizable,
        icon           = windowIcon,
        onPreviewKeyEvent = { chrome.onPreviewKey(it) },
        onKeyEvent        = { chrome.onKey(it) },
    ) {
        if (maximizeFromInside) {
            LaunchedEffect(Unit) {
                window.maximizedBounds = screenWorkArea(window.graphicsConfiguration)
                // Through the state, not the frame: Compose applies the state's
                // placement to the frame, and a frame maximised behind its back
                // is put back to the Floating the state still says.
                windowState.placement = WindowPlacement.Maximized
            }
        }
        bootLook.Provide {
            // What shows where Skia has not drawn yet, until the shell's theme takes
            // over (see AppShell): the boot screen's own page, not white.
            val bootPage = NxColor.page
            LaunchedEffect(Unit) {
                window.fillUnpainted(AwtColor(bootPage.toArgb(), false))
            }
            Box(Modifier.fillMaxSize()) {
                (outcome as? BootOutcome.Ready)?.let { ready ->
                    AppShellContent(
                        boot            = ready.result,
                        windowState     = windowState,
                        visibleState    = visibleState,
                        chrome          = chrome,
                        opening         = opening,
                        frame           = frame,
                        ownFrame        = undecorated,
                        look            = look,
                        exitApp         = { exitApplication() },
                    )
                }
                if (!thresholdDone) CompositionLocalProvider(LocalTranslator provides bootWords) {
                    ThresholdOverlay(
                        stageFlow = stageFlow,
                        update    = startupUpdate.coming,
                        onStartNow = startupUpdate::skip,
                        screen    = bootScreen,
                        outcome   = outcome,
                        strings   = thresholdStrings,
                        dataDir   = pre.core.initialPaths.dataDir,
                        logsDir   = pre.core.initialPaths.logsDir,
                        onQuit    = { exitApplication() },
                        onDone    = { thresholdDone = true },
                        onRestart = { AppRelauncher.relaunch().also { relaunched -> if (relaunched) exitApplication() } },
                    )
                }
            }
        }
    }
    // The services are up once the boot is ready, and the windows the compositions are opened in
    // beside this one, the console among them, are drawn inside it.
    (outcome as? BootOutcome.Ready)?.let { ready -> OpenedWindows(look, ready.result.graph) }
}

/** The document drawn now: the store's once the boot made it, and before that the same read off the disk. */
private fun drawnDocument(pre: GuiBootstrap.PreBoot, outcome: BootOutcome?): Document =
    (outcome as? BootOutcome.Ready)?.result?.graph?.find<DocumentStore>()?.document?.value ?: pre.document()
