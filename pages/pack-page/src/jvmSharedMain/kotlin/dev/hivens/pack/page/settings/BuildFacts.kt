package dev.hivens.pack.page.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import dev.hivens.catalogue.api.VersionChannel
import dev.hivens.pack.page.packPageEngine
import dev.hivens.packs.api.PackBuild
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.latest
import kotlinx.coroutines.CancellationException

/** The latest build of a pack's source and the one the pack is on, null where the source lists it no longer. */
internal class BuildFacts(val latest: PackBuild?, val installed: PackBuild?) {
    val installedChannel: VersionChannel? get() = installed?.let { VersionChannel.of(it.versionType, it.versionNumber) }
}

/** What [builds], as its source lists them, come to for [pack]. */
internal fun buildFactsOf(builds: List<PackBuild>, pack: PackInstance): BuildFacts =
    BuildFacts(builds.latest(), builds.firstOrNull { it.key == pack.installedBuildKey } ?: builds.firstOrNull { it.versionNumber == pack.installedVersion })

/** [BuildFacts] of [pack], or null while they are read, offline, and for a pack whose source lists no builds. */
@Composable
internal fun rememberBuildFacts(pack: PackInstance): State<BuildFacts?> {
    val updater = packPageEngine().updater
    return produceState(null, pack.id, pack.installedVersion, pack.installedBuildKey) {
        if (!updater.handles(pack)) return@produceState
        val builds = try {
            updater.availableBuilds(pack)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@produceState
        }
        value = buildFactsOf(builds, pack)
    }
}
