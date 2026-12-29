package dev.hivens.widget.api

import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.widget.model.CompositionName

/**
 * App-level keys for compositions shown in windows of their own, apart from the start window. Every host answers them.
 * App level, because a window outlives what opened it.
 */
object AppWindowKeys {
    /** Compositions currently shown in a window of their own, opened by [Show]. */
    val Open = SourceKey<Set<CompositionName>>("windows.open")

    /**
     * Shows a composition in a window of its own, or raises the window it is already in. Does nothing for a composition
     * the document does not have. A host with one window, such as a phone, shows it over that window.
     */
    val Show = CommandKey<CompositionName>("windows.show")

    val Close = CommandKey<CompositionName>("windows.close")
}
