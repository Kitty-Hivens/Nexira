package dev.hivens.core.api

/**
 * The APIs the launcher's host offers modules beside the modules' own, by id. A module declares the ones it depends on,
 * compiled in or a jar alike, and is handed their services, and a module that declares none is handed none of them.
 * Each is at version 1.0.
 */
object HostApis {
    /** The host itself as a node of the module graph, the id its own services are declared under. */
    const val HOST: String = "nexira.host"

    /** The engine: packs and their instances, installs, updates and sources, Modrinth, the launch, the launcher's settings. */
    const val ENGINE: String = "nexira.host.engine"

    /** The sign-in machinery and the credentials it keeps, which carry secrets. */
    const val AUTH: String = "nexira.host.auth"

    /** What the launcher's own update needs of the host: where sets are kept, how files come, how it starts again. */
    const val UPDATE: String = "nexira.host.update"
}
