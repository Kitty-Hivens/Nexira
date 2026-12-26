package dev.hivens.platform.sdl

import java.nio.file.Files
import java.nio.file.Path

/**
 * Names this process [name] in the lists of processes, where it is `java` like every other program on the JVM. Linux alone
 * takes a name, of 15 bytes at most, and elsewhere there is no such file.
 */
internal fun nameProcess(name: String) {
    val comm = Path.of("/proc/self/comm")
    if (Files.isWritable(comm)) {
        val _ = runCatching { Files.writeString(comm, name) }
    }
}
