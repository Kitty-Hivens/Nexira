// The shell feeds the window's input, which is the host's to do.
@file:OptIn(HostApi::class)

package dev.hivens.ui

import dev.hivens.ui.host.hostService
import dev.hivens.ui.host.HostGraph
import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.ui.theme.ProvideInterfaceText
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.launch.LaunchState
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.launcher.launch.LauncherController
import dev.hivens.ui.chrome.EscapeAsBack
import dev.hivens.ui.chrome.inputEventOf
import dev.hivens.ui.chrome.unclaimedPresses
import dev.hivens.services.HostApi
import dev.hivens.widget.api.InputEvent
import dev.hivens.ui.chrome.LocalRightRailSheet
import dev.hivens.ui.chrome.keepsFocus
import dev.hivens.ui.console.ConsoleCommands
import dev.hivens.ui.customization.CustomizationStore
import dev.hivens.ui.customization.LocalCustomization
import dev.hivens.ui.debug.IdentitySlotChromeModifier
import dev.hivens.ui.debug.IdentityWidgetDecorator
import dev.hivens.ui.host.CompositionWindows
import dev.hivens.ui.host.HostedWindow
import dev.hivens.ui.host.KernelLocals
import dev.hivens.ui.host.MainWindowNavigation
import dev.hivens.ui.host.WindowId
import dev.hivens.ui.host.WindowOwner
import dev.hivens.ui.host.rememberActivityWindow
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.ui.layers.Layer
import dev.hivens.ui.layers.LayerHost
import dev.hivens.ui.layers.rememberWindowLayers
import dev.hivens.ui.layout.DocumentStore
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.ThemeRevealHost
import dev.hivens.ui.theme.rememberThemeReveal
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.ui.widgets.modules.WidgetModules
import dev.hivens.widget.api.LocalScope
import dev.hivens.widget.api.LocalSlotChromeModifier
import dev.hivens.widget.api.LocalWidgetDecorator
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.model.Frame
import kotlinx.coroutines.CoroutineScope

/**
 * The launcher on a phone: the same [AppRoot] and the same widget graph the desktop shell
 * hosts, around the pieces a window does not apply to.
 *
 * What it leaves to the desktop: the tray and the system notifier, hiding the window while a
 * game runs, the custom window chrome, the wallpaper pipeline, the console as a window of its
 * own (it is a layer here, as is any composition opened in a window of its own) and the quit question (the system owns the lifecycle).
 *
 * [graph] is the launcher's services, which it is drawn inside (see [HostGraph]).
 */
@Composable
fun AndroidShell(graph: LauncherGraph) {
    // Inside the launcher's graph here rather than by the activity, so no host can draw
    // the shell without the graph it injects from.
    HostGraph(graph) { AndroidShellContent() }
}

@Composable
private fun AndroidShellContent() {
    val settingsService: ISettingsService = hostService()
    val controller: LauncherController = hostService()
    val widgetModules: WidgetModules = hostService()
    val appLevel: WidgetScope = hostService()
    // The app level outlives the Activity, and with it the record of which of its
    // parts could not be made. A shell made again for a new Activity gives them
    // another try before anything in it reads them. In the composition itself, which an
    // effect would run after: by then the parts below had already read the failure.
    @Suppress("RememberReturnType")
    remember(appLevel) { appLevel.retryFailed() }
    val applicationScope: CoroutineScope = hostService()
    val windows: CompositionWindows = hostService()
    val openWindows by windows.open.collectAsState()
    // The document drawn, the person's own where they have one: what the Activity's window and the compositions shown
    // over it are read from.
    val store: DocumentStore = hostService()
    val document by store.document.collectAsState()

    val settings = remember { settingsService.getSettings() }

    // The console, where the document brings it in, takes the host's commands while the shell is up. Asking for it is
    // also what starts it writing the launches, before anything can be launched.
    val console = remember(appLevel) { appLevel.find(ConsoleKeys.Console)?.state?.value }
    DisposableEffect(console) {
        val commands = console?.let {
            ConsoleCommands.addTo(
                console = it,
                debugOverlayToggle = null,
                launcherIsBusy = {
                    val state = controller.state.value
                    state !is LaunchState.Idle && state !is LaunchState.Error
                },
                restartWorld = { false },
            )
        }
        onDispose { commands?.close() }
    }

    // How the launcher looks and speaks is the modules'. The shell draws in the look the manager
    // answers and with the words the language module answers at the app level, and with its
    // fallbacks where the document brings no such module (see ShellLookValues). What decides the
    // look, the system's colour scheme among it, the modules read themselves.
    val words = appLevel.read(ShellLookValues.Words)

    // The application makes the look on a thread of its own as the process starts, and the
    // Activity may draw before the manager's first answers are in. Until they are, at most
    // LOOK_BOUND, nothing is drawn, so the first frame is in the look and not in the base answers.
    var lookReady by remember(appLevel) { mutableStateOf(appLevel.lookPublished()) }
    LaunchedEffect(appLevel) {
        if (!lookReady) {
            appLevel.awaitLook()
            lookReady = true
        }
    }

    if (!lookReady) return

    CompositionLocalProvider(LocalTranslator provides words) {
        val s = nexiraStrings()
        val interfaceText = s.text("settingsTitle") + s.text("navLibrary") + s.text("aboutTitle")

        val customizations: CustomizationStore = hostService()
        val customization = customizations.settings

        KernelLocals {
        CompositionLocalProvider(
            LocalCustomization provides customization,
            LocalWidgetDecorator provides IdentityWidgetDecorator,
            LocalSlotChromeModifier provides IdentitySlotChromeModifier,
            LocalRightRailSheet provides true,
        ) {
          // Every axis of the look the manager answers, around all the window draws.
          // The shell knows none of them: it wraps what it draws in the one value.
          appLevel.read(ShellLookValues.Look).Provide {
          // The one window a phone has, the Activity, registered with the host and
          // given its level for as long as this shell draws it.
          val activity = rememberActivityWindow(document.startComposition?.frame ?: Frame())
          HostedWindow(WindowId.Main, WindowOwner.Launcher, activity) {
            // A notification action opens here. The Activity is in front whenever
            // one can be tapped, so there is nothing to raise.
            MainWindowNavigation(raise = {})
            // The window's layers and its dismiss stack, at the root of its level and around
            // the theme, as on the desktop: the host belongs to the window, and a layer takes
            // its theme from where it is opened.
            val layers = rememberWindowLayers()
            // Escape becomes the activity's back here, the path the system's own back
            // takes: the dismiss stack's handler first, then the history, then the hold.
            val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            val escape = remember(layers, backDispatcher) {
                EscapeAsBack(layers.dismiss) { backDispatcher?.onBackPressed() }
            }
            // Around the layers rather than inside the window's own content, so a key
            // from a menu or a dialog that holds the focus passes these hooks as well.
            Box(
                Modifier
                    .fillMaxSize()
                    // The shell's keys are read here, so they stop when nothing in the
                    // shell holds the focus, as after Escape takes it from a field.
                    .keepsFocus()
                    .onPreviewKeyEvent { ev ->
                        layers.dismiss.onPreviewKeyEvent(ev)
                        false
                    }
                    // A hardware Escape, after whatever holds the focus has had it and
                    // before the root of the window takes it for a focus step: made back
                    // here, as the system never does once the root has taken it. A held
                    // key's repeats stop here. Any other key nothing took is the window's
                    // input, for whatever in the document takes it.
                    .onKeyEvent { ev ->
                        escape.onKeyEvent(ev) || inputEventOf(ev, layers.modalOpen)?.let(activity.input::deliver) == true
                    }
                    // A press nothing under the finger or the pointer took is the window's input too.
                    .unclaimedPresses(activity.input) { layers.modalOpen },
            ) {
            LayerHost(layers, Modifier.fillMaxSize()) {
            val themeReveal = rememberThemeReveal()
            ProvideInterfaceText(interfaceText) {
                ThemeRevealHost(themeReveal) {
                    // The system bars and the caption of a freeform window are the system's, so the
                    // layout yields room to them instead of drawing under.
                    // Drawn edge to edge: each region paints under the system bars and pads its own
                    // content by them (see the shell regions), so nothing is padded out here.
                    Box(Modifier.fillMaxSize().background(NxColor.page)) {
                        // The system's back that nothing open took is the window's input, for whatever in
                        // the document takes it. Always on and registered first, so it is asked last, and a
                        // back nothing took never falls through to the system, which would take the person
                        // out of the launcher.
                        BackHandler(enabled = true) { activity.input.deliver(InputEvent.Back(modal = layers.modalOpen)) }
                        AppRoot()

                        // The one Back the window's dismiss stack has, closing what Escape would.
                        // Registered after the window's input, so it is asked first.
                        BackHandler(enabled = layers.dismiss.handlesBack) { layers.dismiss.dismissTop() }

                        // A phone has one window, so a composition opened in a window of its own,
                        // the console say, is shown over the whole window as a modal layer: Escape and
                        // back close it through the window's stack, and the keyboard goes back to the
                        // rail entry that opened it. Drawn in place it had nowhere to give the keyboard back to.
                        document.compositions.forEach { (name, composition) ->
                            key(name) {
                                Layer(
                                    visible = name in openWindows,
                                    modal = true,
                                    onDismissRequest = { windows.close(name) },
                                    dismissOnOutsidePress = false,
                                ) {
                                    NxSurface(SurfaceKind.Page, Modifier.fillMaxSize()) {
                                        // The bars, the gesture bar among them, the strip along the bottom where a swipe is
                                        // the system's, and the keyboard: the status row at the bottom lay under the gesture
                                        // bar with its toggle cut off. Not safeDrawing, which also keeps out the cutout, and a
                                        // phone on its side reports its camera as a band the height of the screen.
                                        val clear = WindowInsets.statusBars
                                            .union(WindowInsets.navigationBars)
                                            .union(WindowInsets.mandatorySystemGestures.only(WindowInsetsSides.Bottom))
                                            .union(WindowInsets.tappableElement)
                                            .union(WindowInsets.ime)
                                        Box(Modifier.fillMaxSize().windowInsetsPadding(clear)) {
                                            CompositionContent(name, composition.start)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            } // end LayerHost
            } // end key hooks
          }
          } // end Look.Provide
        }
        } // end KernelLocals
    }
}
