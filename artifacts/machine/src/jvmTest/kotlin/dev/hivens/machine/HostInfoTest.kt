package dev.hivens.machine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HostInfoTest {

    /** `os.version` says `10.0` for every Windows since 2015. */
    @Test
    fun `the version of Windows has its build, and any other system's is the JVM's own`() {
        val version = HostSystem.info.osVersion
        if (OS.isWindows) assertTrue(Regex("""\d+\.\d+\.\d{4,}""").matches(version), version) else assertEquals(System.getProperty("os.version"), version)
    }
}
