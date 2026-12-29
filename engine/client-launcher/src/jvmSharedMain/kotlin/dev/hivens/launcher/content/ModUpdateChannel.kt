package dev.hivens.launcher.content

import dev.hivens.catalogue.api.VersionChannel

/**
 * The release channels an update may be drawn from, widest-first as a ladder. The one rule for a mod and for a whole
 * pack of a source that publishes archives.
 *
 * A mod that publishes releases must not be handed an alpha merely because the
 * alpha is newer, so the check asks for releases first and only widens for the
 * files nothing came back for. The same ladder Modrinth's own launcher walks,
 * and for the same reason: mods on a beta-only or alpha-only release train are
 * common enough that a release-only check reports "everything is current" for a
 * folder full of them.
 */
enum class ModUpdateChannel(val rungs: List<Set<VersionChannel>>) {
    Release(listOf(setOf(VersionChannel.Release), setOf(VersionChannel.Beta), setOf(VersionChannel.Alpha))),
    Beta(listOf(setOf(VersionChannel.Release, VersionChannel.Beta), setOf(VersionChannel.Alpha))),
    Alpha(listOf(setOf(VersionChannel.Release, VersionChannel.Beta, VersionChannel.Alpha)));

    /** The newest of [builds] on the first rung that has any, the first listed of those published at one moment. */
    internal fun <B> newestOf(builds: List<B>, channel: (B) -> VersionChannel, published: (B) -> String): B? =
        rungs.firstNotNullOfOrNull { rung -> builds.filter { channel(it) in rung }.maxWithOrNull(compareBy { publishedAt(published(it)) }) }
}
