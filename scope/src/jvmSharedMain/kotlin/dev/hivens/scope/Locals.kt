package dev.hivens.scope

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The nearest live level of the scope tree above the caller, or null outside any.
 *
 * Each owner provides the level it made around what it draws, so a reader climbs from here to the level a
 * key declares (see [rememberScopedSource]). Static: a level changes only when its owner replaces it, and
 * that is a whole-subtree event.
 */
val LocalScope: ProvidableCompositionLocal<LevelScope?> = staticCompositionLocalOf { null }

/**
 * The app's sources, provided once by the host at its composition root.
 *
 * Static: the registry is one object for the app. The reactivity is inside each source's StateFlow, and a
 * key registered later, a module brought in, reaches the readers that found it missing through their level
 * ([LevelScope.forgetMade]).
 */
val LocalSourceRegistry: ProvidableCompositionLocal<SourceRegistry> =
    staticCompositionLocalOf {
        error("LocalSourceRegistry not provided: the host provides its SourceRegistry at the composition root")
    }

/**
 * The app's commands, the write counterpart of [LocalSourceRegistry], provided once by the host at its
 * composition root. Static for the same reason, and a command registered later reaches its readers
 * through their level too.
 */
val LocalCommandRegistry: ProvidableCompositionLocal<CommandRegistry> =
    staticCompositionLocalOf {
        error("LocalCommandRegistry not provided: the host provides its CommandRegistry at the composition root")
    }
