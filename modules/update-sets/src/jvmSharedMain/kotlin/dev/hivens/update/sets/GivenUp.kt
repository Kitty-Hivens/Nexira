package dev.hivens.update.sets

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText

/** The mark a start leaves in the set until it is up: how many starts in a row went without an answer. */
internal const val STARTING = ".starting"

/** The file a launcher writes when it draws its first frame. */
internal const val HEALTHY = ".healthy"

/** Why the set was given up, beside [STARTING]. An installed launcher from before it leaves the mark alone. */
private const val GIVEN_UP = ".given-up"

/** Starts in a row that end with nothing said before a set is given up. */
internal const val MAX_TRIES = 2

/**
 * Why a set is not started any more, as the installed launcher left it in the set: the [cause], and its [detail], the
 * exit code of [Cause.Exited], the seconds of [Cause.Silent], the message of [Cause.Unstarted] and [Cause.Refused].
 */
data class GivenUp(val cause: Cause, val detail: String? = null) {

    enum class Cause {
        /** It ended before it was up. */
        Exited,

        /** It ran and was not up within the wait. */
        Silent,

        /** The system did not start it. */
        Unstarted,

        /** Its index does not check for the installed launcher. */
        Refused,

        /**
         * It was not up after it was started, and nothing says more: nobody was there to see it end, or the installed
         * launcher is one that keeps no cause, or a newer one with a cause not known here.
         */
        Unknown,
    }
}

/** Keeps [why] in the set, for the launcher that runs instead of it. */
internal fun InstalledSet.keepGivenUp(why: GivenUp) =
    dir.resolve(GIVEN_UP).writeText(listOfNotNull(why.cause.name, why.detail).joinToString("\n"))

/** Takes back that the set was given up, and with it the count of its starts. */
internal fun InstalledSet.forgetGivenUp() {
    val _ = Files.deleteIfExists(dir.resolve(GIVEN_UP))
    val _ = Files.deleteIfExists(dir.resolve(STARTING))
}

/** Why the set was given up, or null where it was not. */
internal fun InstalledSet.givenUp(): GivenUp? {
    val kept = dir.resolve(GIVEN_UP)
    if (kept.exists()) return read(kept)
    val starting = dir.resolve(STARTING)
    if (!starting.exists() || dir.resolve(HEALTHY).exists()) return null
    // An installed launcher from before the count writes a time, and refuses the set from its first failure on.
    val tries = runCatching { starting.readText().trim().toInt() }.getOrDefault(MAX_TRIES)
    return if (tries >= MAX_TRIES) GivenUp(GivenUp.Cause.Unknown) else null
}

private fun read(file: Path): GivenUp {
    val lines = runCatching { file.readText().split('\n', limit = 2) }.getOrDefault(emptyList())
    val cause = GivenUp.Cause.entries.firstOrNull { it.name == lines.firstOrNull()?.trim() } ?: GivenUp.Cause.Unknown
    return GivenUp(cause, lines.getOrNull(1)?.trim()?.ifEmpty { null })
}
