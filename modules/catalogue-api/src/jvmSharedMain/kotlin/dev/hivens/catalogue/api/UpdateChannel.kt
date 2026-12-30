package dev.hivens.catalogue.api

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
enum class UpdateChannel(val rungs: List<Set<VersionChannel>>) {
    Release(listOf(setOf(VersionChannel.Release), setOf(VersionChannel.Beta), setOf(VersionChannel.Alpha))),
    Beta(listOf(setOf(VersionChannel.Release, VersionChannel.Beta), setOf(VersionChannel.Alpha))),
    Alpha(listOf(setOf(VersionChannel.Release, VersionChannel.Beta, VersionChannel.Alpha)));

    /** The newest of [builds] on the first rung that has any, the first listed of those published at one moment. */
    fun <B> newestOf(builds: List<B>, channel: (B) -> VersionChannel, published: (B) -> String): B? =
        rungs.firstNotNullOfOrNull { rung -> builds.filter { channel(it) in rung }.maxWithOrNull(compareBy { publishedAt(published(it)) }) }
}

/**
 * The channel a check should ask about for a file, given what the instance
 * prefers and what the file actually IS. A whole pack goes by it too, with the
 * build it is on in the place of the file.
 *
 * A player on a beta gets asked about betas. The preference is a floor, not a
 * ceiling: someone who installed a prerelease build by hand has already said
 * which channel they are on for that mod, and holding them to the stabler
 * setting means either silence or, worse, an offer to move them backwards onto
 * the newest release.
 */
fun effectiveChannel(preferred: UpdateChannel, installedType: String?): UpdateChannel =
    when (installedType?.lowercase()) {
        "alpha" -> UpdateChannel.Alpha
        "beta"  -> if (preferred == UpdateChannel.Alpha) preferred else UpdateChannel.Beta
        else    -> preferred
    }
