package dev.hivens.launcher.imports

import org.slf4j.LoggerFactory

/**
 * What can be imported from the launchers already on this machine, over every
 * [LauncherInstanceSource]. A failure in one source (a corrupt config, a permission
 * error) is logged and isolated so it cannot hide the instances the others found.
 *
 * Discovery alone: [ForeignInstanceImporter] copies one of them. Nothing in the
 * interface asks either yet.
 */
class LauncherImportService(
    private val sources: List<LauncherInstanceSource>,
) {
    private val log = LoggerFactory.getLogger(LauncherImportService::class.java)

    /** Every importable instance across all supported launchers. */
    fun discoverAll(): List<DiscoveredInstance> = sources.flatMap { source ->
        runCatching { source.discover() }
            .onFailure { log.warn("import discovery failed for {}", source.launcher, it) }
            .getOrDefault(emptyList())
    }

    /** Importable instances from a single launcher. */
    fun discover(launcher: ForeignLauncher): List<DiscoveredInstance> =
        sources.firstOrNull { it.launcher == launcher }
            ?.let { runCatching { it.discover() }.getOrDefault(emptyList()) }
            ?: emptyList()
}
