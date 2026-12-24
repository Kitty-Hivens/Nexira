package dev.hivens.window.input.api

import androidx.compose.ui.geometry.Offset
import dev.hivens.module.ApiVersion
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel

/** The window input API: what a person does in a window that nothing drawn in it took, in [WindowInputKeys]. */
object WindowInputApi {
    const val ID: String = "nexira.window.input"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.windowInputApi` Gradle property. */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}

/** The keys of a window's input, at its level. Answered by whoever opened the window. */
object WindowInputKeys {
    const val UNTAKEN_ID: String = "window.input"
    const val POINTER_ID: String = "window.pointer"

    /**
     * What no focused element and nothing under the pointer took: keys, the side buttons of the pointer, presses on empty
     * space, the system's back. Absent where the host delivers none.
     */
    val Untaken: SourceKey<WindowInput> = SourceKey(UNTAKEN_ID, ScopeLevel.Window)

    /**
     * Where the pointer is over the window's content, in dp from the top left, whatever is drawn there, so a background under
     * everything follows it too. Null while it is outside the window and after a touch ends.
     */
    val Pointer: SourceKey<Offset?> = SourceKey(POINTER_ID, ScopeLevel.Window)
}
