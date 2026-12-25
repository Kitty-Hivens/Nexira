package dev.hivens.pack.versions.page

import dev.hivens.packs.api.PackBuild

/**
 * Collapse the build list into runs of consecutive builds shipping identical
 * content (equal non-null fingerprints): a version-label-only rebuild chain
 * renders as one group instead of N identical "changes". Builds without a
 * fingerprint never group. Order is preserved.
 */
internal fun groupRebuildRuns(builds: List<PackBuild>): List<List<PackBuild>> {
    val runs = ArrayList<MutableList<PackBuild>>()
    for (build in builds) {
        val current = runs.lastOrNull()
        if (current != null && build.fingerprint != null && build.fingerprint == current.last().fingerprint) {
            current += build
        } else {
            runs += mutableListOf(build)
        }
    }
    return runs
}
