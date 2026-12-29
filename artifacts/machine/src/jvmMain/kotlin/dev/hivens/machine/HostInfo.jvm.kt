package dev.hivens.machine

import org.slf4j.LoggerFactory
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT

internal actual fun readHostInfo(): HostInfo = HostInfo(
    osName = System.getProperty("os.name") ?: "unknown",
    osVersion = windowsVersion() ?: System.getProperty("os.version") ?: "unknown",
    osArch = System.getProperty("os.arch") ?: "unknown",
    javaVersion = System.getProperty("java.version") ?: "unknown",
    javaVendor = System.getProperty("java.vendor") ?: "unknown",
)

/**
 * The version of Windows with its build, `10.0.22631`, or null on another system and where it could not be read. The
 * property of the JVM stops at `10.0`, which is every Windows from 2015 on, 11 included.
 */
private fun windowsVersion(): String? {
    if (!OS.isWindows) return null
    return runCatching {
        Arena.ofConfined().use { arena ->
            val read = Linker.nativeLinker().downcallHandle(
                SymbolLookup.libraryLookup("ntdll", arena).find("RtlGetVersion").orElseThrow(),
                FunctionDescriptor.of(JAVA_INT, ADDRESS),
            )
            // OSVERSIONINFOW: its own size, major, minor, build, platform and 128 characters of the service pack.
            val info: MemorySegment = arena.allocate(OS_VERSION_INFO_SIZE, 4)
            info.set(JAVA_INT, 0, OS_VERSION_INFO_SIZE.toInt())
            val status = read.invokeExact(info) as Int
            check(status == 0) { "RtlGetVersion answered $status" }
            (1L..3L).joinToString(".") { "${info.getAtIndex(JAVA_INT, it)}" }
        }
    }.onFailure { LoggerFactory.getLogger(HostSystem::class.java).warn("The build of Windows could not be read", it) }.getOrNull()
}

private const val OS_VERSION_INFO_SIZE = 276L
