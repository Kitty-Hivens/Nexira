package dev.hivens.module.api

/**
 * The ids the launcher's host hands its own services out under. A module declares the ones it depends on and is
 * handed their services, and a module that declares none is handed none of them.
 *
 * **These are not APIs, and nothing should be built on them.** An API names a subject, carries a contract and moves
 * a version when that contract changes. Each id below names a region of the launcher instead, hands over a list of
 * concrete classes, and sits at version 1.0 for ever because there is no contract for a version to describe. The
 * largest, [ENGINE], hands over thirty-seven of them, which is the shape the root build's own boundary rule exists
 * to refuse one layer down.
 *
 * A jar gets nothing from any of them. What a module sees is the shared set plus the packages of each API it
 * declares, and these ids publish no packages, so a jar that names one is handed services whose types it cannot see
 * and could never have compiled against. Only a module compiled into the launcher can act on one, and such a module
 * already depends on the launcher through the build, so what the declaration adds there is an access list over a
 * dependency it has anyway.
 *
 * So every id here is a stand-in, kept because the launcher still answers these domains itself. Each goes as its
 * domain becomes a module with an API of its own, with packages a jar can see and a version that moves, which is
 * what a module would then declare instead. They are here with the module contract, beside [HostFiles], because a
 * module declaring one had to depend on the whole engine to read four strings out of it.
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
