package dev.hivens.module.api

/**
 * The APIs the launcher's host offers modules beside the modules' own, by id. A module declares the ones it depends on,
 * compiled in or a jar alike, and is handed their services, and a module that declares none is handed none of them.
 * Each is at version 1.0.
 *
 * Here with the module contract, beside [HostFiles], because these are ids a module writes in a manifest rather than
 * anything the host keeps: a module naming one had to depend on the whole engine to read four strings out of it. Every
 * entry below is a stand-in for a domain the host still answers, and each disappears as that domain becomes a module
 * with an API of its own, which is what a module would then declare instead.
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
