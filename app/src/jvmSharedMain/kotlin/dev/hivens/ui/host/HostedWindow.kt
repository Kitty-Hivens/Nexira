package dev.hivens.ui.host

import dev.hivens.widget.api.WindowKeys
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import dev.hivens.ui.navigation.MainWindowRequests
import dev.hivens.ui.navigation.NavRequests
import dev.hivens.ui.widgets.LevelHost
import dev.hivens.widget.api.LocalScope
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.command
import dev.hivens.services.find
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.api.rememberChildScope
import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.ui.utils.FileDialogOwner
import dev.hivens.ui.utils.answer
import dev.hivens.ui.utils.pick
import dev.hivens.ui.utils.rememberFileDialogOwner
import kotlinx.coroutines.CoroutineScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * One window's handle on the host: which window it is, who owns it, the
 * composition it shows, and the registry it is in. Exists from the window's first
 * composition, before the window is registered once that composition applies.
 */
class HostWindow internal constructor(
    val id: WindowId,
    val owner: WindowOwner,
    val composition: CompositionId,
    val registry: WindowRegistry,
) {
    /**
     * Holds a system dialog this window's composition opened. When the composition
     * goes first, [revoke] runs, which is the host taking the dialog back.
     */
    fun holdDialog(revoke: () -> Unit): AutoCloseable = registry.holdDialog(composition, revoke)
}

/** The window a composable is drawn in, or null outside any window the host knows. */
val LocalHostWindow: ProvidableCompositionLocal<HostWindow?> = staticCompositionLocalOf { null }

/**
 * Draws [content] as the window [id]: registers it with the host while this call
 * stays composed, makes the window's level of the scope tree under the level of its
 * [owner], and puts there what lives per window. That is [WindowKeys.State] read from
 * [backend], the window commands [backend] takes, the file dialogs owned by the window,
 * and the window's own services, the surface families among them.
 *
 * Called inside the OS window, by whoever opened it. A window the registry refuses
 * is still drawn, since it is already on screen, and the refusal is logged. It then
 * has no [LocalHostWindow], so nothing it opens is held against a registration it
 * never had.
 */
@Composable
fun HostedWindow(
    id: WindowId,
    owner: WindowOwner,
    backend: WindowBackend,
    registry: WindowRegistry = hostService(),
    content: @Composable () -> Unit,
) {
    val composition = remember(id) { CompositionId.of(id) }
    val host = remember(id, owner, composition, registry) { HostWindow(id, owner, composition, registry) }
    val scope = rememberCoroutineScope()
    val registered = remember(host, backend) { Registered(host, backend, scope) }
    val level = LocalScope.current?.levelOf(owner)?.let { rememberChildScope(it, ScopeLevel.Window) }
    val dialogs = rememberFileDialogOwner(host.takeUnless { registered.refused })
    val pointer = remember { MutableStateFlow<Offset?>(null) }
    // In the composition, before LevelHost composes the content that reads the window.
    // An effect runs after that content, which would find no window on its first pass.
    @Suppress("RememberReturnType")
    if (level != null) remember(level, backend, dialogs) { level.provideWindow(backend, dialogs, scope, pointer) }
    CompositionLocalProvider(
        // A refused window is in no registry, so nothing may be held against it.
        LocalHostWindow provides host.takeUnless { registered.refused },
    ) {
        Box(Modifier.fillMaxSize().followsPointer(pointer), propagateMinConstraints = true) {
            LevelHost(level, content)
        }
    }
}

/**
 * Keeps [pointer] where the pointer is over this, in dp, heard before anything inside takes it and never taken, so what
 * is drawn under everything follows it as well. A finger lifted, or a pointer gone out, leaves it null.
 */
private fun Modifier.followsPointer(pointer: MutableStateFlow<Offset?>): Modifier = pointerInput(pointer) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull() ?: continue
            val touch = change.type == PointerType.Touch
            pointer.value = when {
                event.type == PointerEventType.Exit -> null
                touch && event.type == PointerEventType.Release -> null
                else -> Offset(change.position.x / density, change.position.y / density)
            }
        }
    }
}

/**
 * The level a window of [owner] stands under, for a caller drawn at this one. Not the
 * caller's own: the launcher's window reads nothing of the composition that happened to
 * open it, and a nested one reads its composition and not the page open in it. A nested
 * window drawn under no composition, which the registry refuses, stands under the app.
 */
private fun WidgetScope.levelOf(owner: WindowOwner): WidgetScope? = when (owner) {
    WindowOwner.Launcher -> nearest(ScopeLevel.App)
    is WindowOwner.Composition -> nearest(ScopeLevel.Composition) ?: nearest(ScopeLevel.App)
}

/**
 * Puts the window's state, its input, its [pointer] and its commands on its level, where they live until the level is
 * closed: what [backend] takes, and the file dialogs, which open under [dialogs] and are waited for on [scope], the window's own, until the
 * window goes or the caller stops waiting.
 */
private fun WidgetScope.provideWindow(backend: WindowBackend, dialogs: FileDialogOwner, scope: CoroutineScope, pointer: StateFlow<Offset?>) {
    val _ = provideSource(WindowKeys.State, flowSource(backend.state))
    val _ = provideSource(WindowKeys.Pointer, flowSource(pointer))
    backend.input?.let { input -> val _ = provide(WindowKeys.Input, input) }
    backend.commands.forEach { which ->
        val _ = when (which) {
            WindowCommand.Resize -> provideCommand(WindowKeys.Resize, command { edge -> backend.resize(edge) })
            else -> provideCommand(which.key, command { backend.run(which) })
        }
    }
    val _ = provideCommand(WindowKeys.PickFiles, command { request -> scope.answer(request) { pick(dialogs, it) } })
}

/** The key of a command that carries nothing. [WindowCommand.Resize] carries its edge and is provided apart. */
private val WindowCommand.key: CommandKey<Unit>
    get() = when (this) {
        WindowCommand.Maximize -> WindowKeys.Maximize
        WindowCommand.Minimize -> WindowKeys.Minimize
        WindowCommand.Restore -> WindowKeys.Restore
        WindowCommand.Close -> WindowKeys.Close
        WindowCommand.Move -> WindowKeys.Move
        WindowCommand.Resize -> error("the resize carries its edge")
    }

/**
 * The window's place in the registry, for as long as the composition holds it.
 * Registered once the composition applies and taken out when it lets go, abandoned
 * included, so a window whose first frame never landed leaves nothing behind. The
 * leave is keyed on the composition, so a window whose id a newer composition took
 * over leaves the newer one in place.
 */
private class Registered(
    private val host: HostWindow,
    private val backend: WindowBackend,
    private val scope: CoroutineScope,
) : RememberObserver {
    /** True once the registry turned the window down, which takes it off [LocalHostWindow]. */
    var refused by mutableStateOf(false)
        private set

    override fun onRemembered() {
        val outcome = host.registry.register(host.id, host.owner, host.composition, backend, scope)
        refused = outcome is Registration.Refused
    }

    override fun onForgotten() = leave()

    override fun onAbandoned() = leave()

    private fun leave() {
        host.registry.unregister(host.id, host.composition)
    }
}

/**
 * Takes what is asked of the main window from outside every window, a
 * notification action say, into this window's own history, and raises the window
 * once it was handed over, unless it holds the focus already. For the main window's
 * shell, inside its [HostedWindow].
 */
@Composable
fun MainWindowNavigation(raise: () -> Unit) {
    val requests: MainWindowRequests = hostService()
    val window: NavRequests = levelService()
    val host = LocalHostWindow.current
    val currentRaise by rememberUpdatedState(raise)
    LaunchedEffect(requests, window, host) {
        requests.deliverTo(window) {
            if (host == null || host.registry.focused.value != host.id) currentRaise()
        }
    }
}
