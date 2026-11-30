package hivens.launcher.di

import hivens.core.api.HostApis
import hivens.services.ContributedServices
import hivens.services.Declarations
import hivens.services.HostApi
import hivens.services.LevelServicesHost
import hivens.services.declare

/** A test's own host services: what [block] declares under the host, laid over nothing, nothing made at start. */
@OptIn(HostApi::class)
internal class TestServices(block: Declarations.() -> Unit) : AutoCloseable {
    val services = ContributedServices(HostApis.HOST).apply { declare(HostApis.HOST, block) }

    val app: LevelServicesHost = services.host()

    /** The service of [T] as the host sees it. */
    inline fun <reified T : Any> get(): T = app.hostServices.get(T::class)

    override fun close() = app.close()
}
