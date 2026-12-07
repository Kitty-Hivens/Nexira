package dev.hivens.launcher.di

import dev.hivens.module.api.HostApis
import dev.hivens.services.ContributedServices
import dev.hivens.services.Declarations
import dev.hivens.services.HostApi
import dev.hivens.services.LevelServicesHost
import dev.hivens.services.declare

/** A test's own host services: what [block] declares under the host, laid over nothing, nothing made at start. */
@OptIn(HostApi::class)
internal class TestServices(block: Declarations.() -> Unit) : AutoCloseable {
    val services = ContributedServices(HostApis.HOST).apply { declare(HostApis.HOST, block) }

    val app: LevelServicesHost = services.host()

    /** The service of [T] as the host sees it. */
    inline fun <reified T : Any> get(): T = app.hostServices.get(T::class)

    override fun close() = app.close()
}
