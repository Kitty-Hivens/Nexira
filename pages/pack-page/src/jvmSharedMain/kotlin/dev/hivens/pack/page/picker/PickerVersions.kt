package dev.hivens.pack.page.picker

import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.VersionChannel
import dev.hivens.i18n.api.Strings
import dev.hivens.pack.ui.kit.humanSize

/**
 * A project's builds as the picker reads them. [mcVersion] and [modLoaders] say where
 * they would run, see [ProjectBuild.runsOn].
 */
fun pickerVersionsOf(
    versions: List<ProjectBuild>,
    mcVersion: String,
    modLoaders: List<String>?,
    installedId: String?,
    s: Strings,
): List<PickerVersion> {
    // Everything that has a file, newest first. A version with no file is a record
    // of a release nobody can install.
    val shown = versions.filter { it.files.isNotEmpty() }.sortedByDescending { it.datePublished }

    // The newest build that RUNS here, not the newest overall: the newest may be
    // for another loader entirely, and badging that one "latest" points a reader
    // at a dead end.
    val newestId = shown.firstOrNull { it.runsOn(mcVersion, modLoaders) }?.id

    return shown.map { v ->
        PickerVersion(
            id = v.id,
            label = v.versionNumber,
            channel = VersionChannel.of(v.versionType, v.versionNumber),
            publishedAt = v.datePublished,
            changelog = v.changelog,
            runtimeLine = listOf(v.gameVersions.joinToString(", "), v.loaders.joinToString(", "))
                .filter { it.isNotBlank() }
                .joinToString("  |  ")
                .takeIf { it.isNotBlank() },
            sizeLabel = v.file?.size?.let { humanSize(it, s) },
            installed = v.id == installedId,
            latest = v.id == newestId,
            compatible = v.runsOn(mcVersion, modLoaders),
        )
    }
}

/**
 * Which way picking [target] moves an instance already on [installedAt].
 *
 * Dates rather than version strings, because a version string is the author's and
 * orders however they felt: 1.10 sorts before 1.9 as text and after it as a
 * release. Unknown on either side is [PickerIntent.Switch], which is the honest
 * answer when there is nothing to compare.
 */
fun pickerIntentFor(
    target: PickerVersion,
    versions: List<ProjectBuild>,
    installedAt: String?,
): PickerIntent {
    if (target.installed) return PickerIntent.Switch
    val at = versions.firstOrNull { it.id == target.id }?.datePublished
    if (installedAt == null || at == null) return PickerIntent.Switch
    return when {
        at > installedAt -> PickerIntent.Upgrade
        at < installedAt -> PickerIntent.Rollback
        else -> PickerIntent.Switch
    }
}
