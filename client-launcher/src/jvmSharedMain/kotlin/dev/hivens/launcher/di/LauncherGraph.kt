package dev.hivens.launcher.di

import dev.hivens.module.api.HostApis
import dev.hivens.services.ContributedServices
import dev.hivens.services.Declarations
import dev.hivens.services.HostApi
import dev.hivens.services.LevelServicesHost
import dev.hivens.services.declare
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel

/**
 * The launcher's services once they are declared and started: what was declared ([services]), the app level's handle
 * over it ([app]) and the app's scope ([scope]). Held by the entry point and handed to what needs it, never global.
 */
@OptIn(HostApi::class)
class LauncherGraph(
    val services: ContributedServices,
    val app: LevelServicesHost,
    val scope: CoroutineScope,
) : AutoCloseable {
    /** The service of [T] as the host sees it. Throws [NoSuchElementException] where none is declared. */
    inline fun <reified T : Any> get(): T = app.hostServices.get(T::class)

    /** The service of [T] as the host sees it, or null where none is declared. */
    inline fun <reified T : Any> find(): T? = app.hostServices.find(T::class)

    /** Closes the app level's services, newest first, and cancels the app's scope. */
    override fun close() {
        app.close()
        scope.cancel()
    }
}

/**
 * Declares the engine's services and what [host] adds, all under the host's node, lays them over nothing and makes the
 * eager ones in the order declared. A start that throws closes what it already made and passes the failure on.
 */
@OptIn(HostApi::class)
fun launcherGraph(host: Declarations.(LauncherGraph) -> Unit): LauncherGraph {
    val services = ContributedServices(HostApis.HOST)
    val scope = appScope()
    val graph = LauncherGraph(services, services.host(scope.coroutineContext), scope)
    services.declare(HostApis.HOST) {
        launcher(scope)
        host(graph)
    }
    try {
        services.start(graph.app)
    } catch (e: Throwable) {
        val _ = runCatching { graph.close() }
        throw e
    }
    return graph
}
