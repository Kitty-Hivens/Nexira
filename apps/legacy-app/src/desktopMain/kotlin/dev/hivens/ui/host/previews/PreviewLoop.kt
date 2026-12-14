package dev.hivens.ui.host.previews

import dev.hivens.platform.api.Platform
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Runs a tile's composition as a plain task on the platform's loop rather than inside the coroutine that asked for it.
 *
 * The gallery asks for a tile from a `LaunchedEffect`, so the composition of the widget happens inside a coroutine.
 * A widget that reads a compose-resource then parks the thread in `ResourceAwaiter.await` and never comes back, and a
 * dump of the live coroutines showed why: the lazily started `Deferred` the resource cache loads through sat in state
 * CREATED, its body never run, while the thread that would have run it was the parked one. The same widget draws
 * without trouble in the window's own composition, which is driven from a frame rather than from a coroutine, and
 * that is the only difference between the two.
 *
 * So the render is posted. `dispatch` is called on the dispatcher directly rather than through `withContext`, because
 * the platform's dispatcher answers `isDispatchNeeded` with false when it is already on its own thread, and a hop
 * that is skipped leaves the coroutine frame exactly where it was. Same thread either way, which the gallery requires
 * (see [OffscreenPreviewHost]), and no coroutine around the composition.
 *
 * Set once at start, like the rest of what the launcher's process holds alone. Absent in a test or a bench that never
 * opened a window, and the caller then composes in place as it used to.
 */
internal object PreviewLoop {

    @Volatile
    private var platform: Platform? = null

    fun install(platform: Platform) {
        this.platform = platform
    }

    /** Whether there is a loop to post to. False in a bench with no window. */
    val present: Boolean get() = platform != null

    /** Runs [block] on the platform's thread, from its task queue, outside whatever coroutine asked. */
    fun post(block: () -> Unit) {
        val main = platform?.main ?: run { block(); return }
        main.dispatch(EmptyCoroutineContext, Runnable(block))
    }
}
