package dev.hivens.pack.content

import java.nio.file.Files
import java.nio.file.Path

/**
 * What a build may bring and never takes back: a world somebody plays, and the list of servers they keep.
 *
 * A build places both where there are none. From then on the game writes them, so what is on disk is the player's and no
 * longer a copy of what the build shipped, however the two compare.
 */
object PlayersOwn {
    /** The list of servers the game keeps, relative to an instance. */
    const val SERVERS = "servers.dat"

    private const val SAVES = "saves/"

    /** The folder of the world [path] is in, relative to the instance, or null where it is in none. */
    fun worldOf(path: String): String? =
        if (path.startsWith(SAVES)) path.removePrefix(SAVES).substringBefore('/', "").ifEmpty { null }?.let { SAVES + it } else null

    /** The worlds of [paths] that stand in [clientDir] now. Read before anything is written: a world a build is placing stands too. */
    fun worldsIn(clientDir: Path, paths: Collection<String>): Set<String> =
        paths.mapNotNullTo(HashSet(), ::worldOf).filterTo(HashSet()) { Files.isDirectory(clientDir.resolve(it)) }
}
