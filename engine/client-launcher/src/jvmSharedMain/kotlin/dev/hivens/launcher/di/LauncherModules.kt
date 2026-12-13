package dev.hivens.launcher.di

import dev.hivens.services.Declarations
import kotlinx.coroutines.CoroutineScope

/**
 * The engine's services every host declares, in the order they are declared, with [scope] as the app's scope.
 *
 * These ask for paths, a secret store, a Java manager and a game host by type and
 * supply none of them: that is the host's part, and each entry point adds its own
 * (see [dev.hivens.launcher.di.desktop.desktop]). One list, so that every host and the
 * tests that make the whole graph agree on what the graph is.
 */
fun Declarations.launcher(scope: CoroutineScope) {
    network()
    auth()
    cache()
    runtime()
    mirror()
    launchPipeline()
    app(scope)
}
