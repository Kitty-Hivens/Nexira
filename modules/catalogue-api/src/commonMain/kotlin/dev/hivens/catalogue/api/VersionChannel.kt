package dev.hivens.catalogue.api

/**
 * The release channel of a published build, as [ProjectBuild.versionType] spells it on the wire.
 *
 * [of] reads the wire value. A build with no value, or with one this build does not know, gets the
 * channel its version number implies: a `SNAPSHOT-` prefix is a beta, which is how the mirror labelled
 * its builds before it published a channel, and anything else is a release.
 */
enum class VersionChannel(val wire: String) {
    Release("release"),
    Beta("beta"),
    Alpha("alpha");

    companion object {
        /** The channel [wire] names, or the one [version] implies where [wire] is absent or unknown. */
        fun of(wire: String?, version: String): VersionChannel =
            entries.firstOrNull { it.wire.equals(wire, ignoreCase = true) } ?: impliedBy(version)

        private fun impliedBy(version: String): VersionChannel =
            if (version.startsWith("SNAPSHOT-")) Beta else Release
    }
}
