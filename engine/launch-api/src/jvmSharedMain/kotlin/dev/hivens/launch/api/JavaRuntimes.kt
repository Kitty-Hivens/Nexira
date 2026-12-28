package dev.hivens.launch.api

import java.nio.file.Path

/**
 * The Javas the launcher keeps for games, one for each major. A launch brings the one it needs by itself.
 * This is for a person who wants to see them, to have one ahead of time or to have the room back.
 *
 * A service the host offers: `services.find<JavaRuntimes>()`, null on a phone, which starts games on the Java it ships.
 *
 * There is no one Java for every pack here on purpose. A loader is written against a major, and the old ones reach
 * into the insides of Java 8, which a newer one does not have.
 */
interface JavaRuntimes {
    /** The majors there is a build of for this machine, the oldest first. */
    val majors: List<Int>

    /** What is on the disk now. One that is there and does not say its version is not among them. */
    suspend fun installed(): List<JavaRuntime>

    /** Brings [major] unless a working one is there, with how much of it has come, 0 to 100. */
    suspend fun install(major: Int, onPercent: (Int) -> Unit = {})

    /** Takes [major] off the disk. The next pack that needs it brings it again. */
    suspend fun remove(major: Int)
}

/** A Java on the disk: [version] as it calls itself, and the room it takes. */
data class JavaRuntime(val major: Int, val version: String, val folder: Path, val bytes: Long)
