package dev.hivens.ui

import dev.hivens.module.api.HostApis
import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.services.ContributedServices
import dev.hivens.services.Declarations
import dev.hivens.services.declare
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * A test's own graph of the host's services: what [block] declares under the host, handed the graph it declares into,
 * laid over nothing, with a scope of its own. Nothing is made at start, so a test makes only what it reads.
 */
internal fun testGraph(block: Declarations.(LauncherGraph) -> Unit = {}): LauncherGraph {
    val services = ContributedServices(HostApis.HOST)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val graph = LauncherGraph(services, services.host(scope.coroutineContext), scope)
    services.declare(HostApis.HOST) { block(graph) }
    return graph
}
