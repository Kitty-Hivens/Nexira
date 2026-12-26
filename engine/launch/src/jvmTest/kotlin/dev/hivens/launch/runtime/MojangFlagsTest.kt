package dev.hivens.launch.runtime

import dev.hivens.launch.api.loader.MojangArguments
import dev.hivens.machine.HostSystem
import dev.hivens.machine.OS
import kotlinx.serialization.json.Json
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MojangFlagsTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun arguments(entries: String): MojangArguments =
        json.decodeFromString("""{"jvm":["-Dx=1"],"default-user-jvm":$entries}""")

    private fun flags(os: String, version: String, entries: String = OF_26_3): List<String>? =
        MojangFlags.of(arguments(entries), 25, os, version)?.args

    @Test
    fun `each system gets the one collector chosen for it, and the heap stays the launcher's`() {
        val common = listOf("-XX:+UseCompactObjectHeaders", "-XX:+AlwaysPreTouch", "-XX:+UseStringDeduplication")
        val zgc = common + "-XX:+UseZGC"
        val g1 = common + listOf("-XX:+UnlockExperimentalVMOptions", "-XX:+UseG1GC", "-XX:G1NewSizePercent=20", "-XX:G1ReservePercent=20", "-XX:MaxGCPauseMillis=50", "-XX:G1HeapRegionSize=32M")

        assertEquals(zgc, flags("linux", "7.3.7-arch1-1"))
        assertEquals(zgc, flags("osx", "15.5"))
        assertEquals(zgc, flags("windows", "10.0.22631"))
        assertEquals(zgc, flags("windows", "10.0.17134"), "the version the two sets meet at is the newer one's")
        assertEquals(g1, flags("windows", "10.0.17133"))
        assertEquals(g1, flags("windows", "6.3.9600"))
        assertEquals(g1, flags("windows", "10.0"), "where the build could not be read, the set any Windows starts with")
        assertEquals(common, flags("windows", "unknown"), "and neither where nothing was")
    }

    @Test
    fun `a condition that is not understood is not met`() {
        assertNull(flags("linux", "1", """[{"rules":[{"action":"allow","features":{"is_demo_user":true}}],"value":"-XX:+A"}]"""))
        assertNull(flags("linux", "1", """[{"rules":[{"action":"allow","os":{"name":"linux","arch":"x86"}}],"value":["-XX:+A"]}]"""))
        assertNull(flags("linux", "1", """[{"rules":[{"action":"allow"},{"action":"disallow","os":{"name":"linux"}}],"value":["-XX:+A"]}]"""))
        assertEquals(listOf("-XX:+A"), flags("linux", "1", """["-XX:+A",{"value":"-Xmx9G"}]"""))
    }

    @Test
    fun `a version that recommends nothing has none`() = assertNull(MojangFlags.of(MojangArguments(), 21, "linux", "1"))

    /** Two collectors, or one the system is too old for, and a JVM ends before the game. */
    @Test
    fun `a Java starts with what this machine is given`() {
        val java = Path.of(System.getProperty("java.home"), "bin", if (OS.isWindows) "java.exe" else "java").toString()
        val given = checkNotNull(flags(OS.platform.mojang, HostSystem.info.osVersion))
        val process = ProcessBuilder(listOf(java, "-Xms64M", "-Xmx512M") + given + "-version").redirectErrorStream(true).start()
        val said = process.inputStream.bufferedReader().readText()
        assertTrue(process.waitFor(60, TimeUnit.SECONDS) && process.exitValue() == 0, "$given: $said")
    }

    private companion object {
        /** The block of 26.3 as Mojang publishes it. */
        const val OF_26_3 = """[
            {"value":["-Xms2G","-Xmx4G","-XX:+UseCompactObjectHeaders","-XX:+AlwaysPreTouch","-XX:+UseStringDeduplication"]},
            {"rules":[{"action":"allow","os":{"name":"osx"}},{"action":"allow","os":{"name":"linux"}},{"action":"allow","os":{"name":"windows","versionRange":{"min":"10.0.17134"}}}],"value":["-XX:+UseZGC"]},
            {"rules":[{"action":"allow","os":{"name":"windows","versionRange":{"max":"10.0.17134"}}}],"value":["-XX:+UnlockExperimentalVMOptions","-XX:+UseG1GC","-XX:G1NewSizePercent=20","-XX:G1ReservePercent=20","-XX:MaxGCPauseMillis=50","-XX:G1HeapRegionSize=32M"]}
        ]"""
    }
}
