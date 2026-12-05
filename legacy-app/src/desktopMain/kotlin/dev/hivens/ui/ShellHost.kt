package dev.hivens.ui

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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import dev.hivens.launcher.platform.AppRelauncher
import dev.hivens.ui.bootstrap.GuiBootstrap
import dev.hivens.ui.host.OpenedWindows
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.threshold.BootOutcome
import dev.hivens.ui.threshold.BootStage
import dev.hivens.ui.threshold.ThresholdOverlay
import dev.hivens.ui.update.StartupUpdate
import dev.hivens.boot.api.BootKeys
import dev.hivens.i18n.api.LocalTranslator
import androidx.compose.runtime.CompositionLocalProvider
import dev.hivens.widget.model.Frame
import dev.hivens.window.FrameRegions
import dev.hivens.window.OpeningFrame
import dev.hivens.window.api.Window
import kotlinx.coroutines.flow.StateFlow

/**
 * Late-bound window callbacks. The window is open and drawing BEFORE the services exist, so its close and key
 * handlers cannot capture shell services when it opens; the shell content assigns the real handlers once it mounts.
 * Plain vars, not state: they are read at event time, not at composition time.
 */
class WindowChromeHooks(defaultClose: () -> Unit) {
    var onCloseRequest: () -> Unit = defaultClose
    /** Sees every key before anything focused does. */
    var onPreviewKey: (KeyEvent) -> Boolean = { false }
    /** Sees a key after everything focused has left it. */
    var onKey: (KeyEvent) -> Boolean = { false }
}

/**
 * What is drawn in the launcher's main window, from the first frame to process exit.
 *
 * Boot happens BEHIND it: while the boot thread runs, the [ThresholdOverlay] covers the canvas; when [outcomeFlow]
 * flips to Ready the shell content mounts UNDER the still-opaque overlay, masking its expensive first composition,
 * and the overlay's flood transition reveals it. The content switches and the window is never made again, which is
 * the whole point: a window taken down and put back is a visible flash and a window manager placing it somewhere else.
 *
 * The window itself is opened by the launcher before this is drawn, so everything that has to be decided at creation
 * time, the frame it wears and where it opens, is settled there and handed down as [frame] and [opening]. What is
 * left here is what is drawn, and the words and the look to draw it in: both read from what the modules compiled in
 * answered before the boot ([GuiBootstrap.PreBoot.boot]), with the shell's fallbacks for what none answered.
 *
 * A composition opened in a window of its own, the console say, is a window of the application in its own right, a
 * sibling of this one rather than a part of its content: hiding this window to the tray leaves it open, and quitting
 * ends the application and every window with it.
 *
 * Nothing fills what Skia has not drawn yet any more. The window draws through a surface of its own, where it used to
 * draw into a Swing panel whose light grey showed in the strip a resize opened before the next frame landed.
 */
@Composable
fun ShellHost(
    window: Window,
    regions: FrameRegions,
    pre: GuiBootstrap.PreBoot,
    outcomeFlow: StateFlow<BootOutcome?>,
    stageFlow: StateFlow<BootStage>,
    startupUpdate: StartupUpdate,
    opening: OpeningFrame,
    frame: Frame,
    ownFrame: Boolean,
    chrome: WindowChromeHooks,
    quit: () -> Unit,
    isRestart: Boolean = false,
) {
    val outcome by outcomeFlow.collectAsState()

    // The window speaks and is drawn before any module's keys are up, so it reads what the modules compiled in
    // answered before the boot, which the pre-boot started working out off this thread.
    val boot = remember { pre.boot.join() }
    val bootWords = remember(boot) { ShellLookValues.Words.atBoot(boot) }
    val thresholdStrings = remember(bootWords) { bootWords.strings(NexiraStrings.NAMESPACE) }
    val look = remember { ShellLook(words = bootWords) }
    // The look the boot window opens in, the person's choice as the look manager answered it before the boot. The
    // shell's own look takes its place inside once it mounts.
    val bootLook = remember(boot) { ShellLookValues.Look.atBoot(boot) }
    // The screen the boot is drawn behind, as a module answered it, none where the document names no such module.
    val bootScreen = remember(boot) { boot[BootKeys.Screen] }

    // A recovery restart with boot already done skips the threshold entirely (no black frame). The restart flag is
    // EXPLICIT, not inferred from the outcome: a first boot that finishes before this first composition must still
    // play the threshold, the readout always shows, and must keep masking the shell's expensive first composition. A
    // restart that crashed MID-boot (outcome still null) also keeps the threshold, or the window would sit empty
    // until boot lands.
    var thresholdDone by remember { mutableStateOf(isRestart && outcomeFlow.value is BootOutcome.Ready) }

    // Something in the window has to hold the focus for a key to reach anything at all.
    //
    // A toolkit's window used to take the window's keys as parameters of the window itself, outside the focus system,
    // so they arrived whether or not anything was focused. Here they are modifiers at the root of the tree, and the
    // tree hands a key down the focus path and back up it: with nothing focused there is no path, and Escape and the
    // shortcuts quietly did nothing until something was clicked. So the root is a focus target and takes the focus
    // once, which is where the focus falls back to when a field gives it up.
    val keyboard = remember { FocusRequester() }
    LaunchedEffect(keyboard) {
        // A tree that has not been laid out yet has nothing to give the focus to, which throws rather than waits.
        val _ = runCatching { keyboard.requestFocus() }
    }

    bootLook.Provide {
        Box(
            Modifier
                .fillMaxSize()
                .focusRequester(keyboard)
                .focusTarget()
                // The window's own keys, where Compose Desktop took them as parameters of the window. Preview runs
                // from here down to whatever has the focus, and the other runs back up from it, so a key a field
                // wanted stays the field's.
                .onPreviewKeyEvent { chrome.onPreviewKey(it) }
                .onKeyEvent { chrome.onKey(it) },
        ) {
            (outcome as? BootOutcome.Ready)?.let { ready ->
                AppShellContent(
                    boot = ready.result,
                    window = window,
                    regions = regions,
                    chrome = chrome,
                    opening = opening,
                    frame = frame,
                    ownFrame = ownFrame,
                    look = look,
                    quitApp = quit,
                )
            }
            if (!thresholdDone) CompositionLocalProvider(LocalTranslator provides bootWords) {
                ThresholdOverlay(
                    stageFlow = stageFlow,
                    update = startupUpdate.coming,
                    onStartNow = startupUpdate::skip,
                    screen = bootScreen,
                    outcome = outcome,
                    strings = thresholdStrings,
                    dataDir = pre.core.initialPaths.dataDir,
                    logsDir = pre.core.initialPaths.logsDir,
                    onQuit = quit,
                    onDone = { thresholdDone = true },
                    onRestart = { AppRelauncher.relaunch().also { relaunched -> if (relaunched) quit() } },
                )
            }
        }
    }
    // The services are up once the boot is ready, and the windows the compositions are opened in beside this one, the
    // console among them, are drawn inside it.
    (outcome as? BootOutcome.Ready)?.let { ready -> OpenedWindows(look, ready.result.graph) }
}
