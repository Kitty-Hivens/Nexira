package dev.hivens.module.api

import dev.hivens.services.LevelServices
import dev.hivens.services.SettingsDomain
import java.nio.file.Path

/** What the host hands a module asked for what it answers before the host is up. */
interface BootContext {
    /** The module's files as [HostFiles] hands them once the host is up, read and never written before it is. */
    val files: BootFiles

    /**
     * What [domain] holds as the host opens it: its own file, or what the launcher's former settings
     * file holds of it while it has none (see [SettingsDomain.imported]). Read and not kept, and nothing
     * is written, so a value taken back from the former file is taken again when the host opens it.
     * Throws for a domain the asking module does not declare.
     */
    fun <T : Any> settings(domain: SettingsDomain<T>): T

    /**
     * What the host can hand over before it is up: the words the host and every module compiled in
     * ship, and [TakenContributions], holding what the modules compiled in carry of the kinds this
     * module takes, and nothing of a jar's. Each contribution carries its own module's boot context
     * ([TakenContribution.boot]), which it is opened with.
     */
    val services: LevelServices
}

/** What of [HostFiles] a module reads before the host is up: the same paths, nothing written. */
interface BootFiles {
    /** See [HostFiles.own]. */
    val own: Path

    /** See [HostFiles.claimed]. */
    fun claimed(name: String): Path

    /** See [HostFiles.carried]. */
    fun carried(name: String): Path?
}
