package dev.hivens.ui.diag

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Which graphics backend the shell is actually drawing through.
 *
 * `skiko.renderApi` is a request, and the launcher never sets it, so every
 * readout built on that property says "default" no matter what Skiko settled
 * on. The distinction the property cannot make is the one that matters: a
 * driver that refuses a device drops the whole UI onto `SOFTWARE_FAST`, where a
 * full-screen window is rasterised on the CPU and the cost lands on the machine
 * rather than on the launcher alone. Reported as "everything went slow", with
 * nothing in a bundle to separate it from a launcher that is merely busy.
 *
 * A desktop host probes the window and publishes what it finds; any other host
 * leaves the readout at `unknown`.
 */
object RenderBackend {

    @Volatile
    private var cached: String? = null

    private val resolved = MutableStateFlow(UNKNOWN)

    /** The resolved backend as it changes, `unknown` before a host has published one. What widgets read it through. */
    val state: StateFlow<String> = resolved.asStateFlow()

    /** The resolved backend, or `unknown` before a host has published one. */
    val current: String get() = cached ?: UNKNOWN

    /** The published backend, or null while none has been. */
    val published: String? get() = cached

    /** Records the backend the host found. Stable for the process: the API is picked once per layer. */
    fun publish(value: String) {
        cached = value
        resolved.value = value
    }

    internal const val UNKNOWN = "unknown"

    /** Drawn through OpenGL, which is what the desktop host draws with where the machine allows it. */
    const val OPENGL = "OPENGL"

    /**
     * Drawn by the processor, into the window's own surface.
     *
     * What a machine with no reachable GPU gets: no graphics driver installed, a virtual machine, a remote session.
     * Worth showing, because it explains a launcher that is slow for a reason nothing else on the machine shares.
     */
    const val SOFTWARE = "SOFTWARE"
}
