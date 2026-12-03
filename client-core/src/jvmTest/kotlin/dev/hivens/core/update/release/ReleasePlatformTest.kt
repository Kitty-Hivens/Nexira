package dev.hivens.core.update.release

import kotlin.test.Test
import kotlin.test.assertEquals

class ReleasePlatformTest {
    @Test
    fun `the platforms a release is published for are named the same whatever the JVM calls them`() {
        assertEquals("linux-x64", ReleasePlatform.of("Linux", "amd64"))
        assertEquals("linux-arm64", ReleasePlatform.of("Linux", "aarch64"))
        assertEquals("windows-x64", ReleasePlatform.of("Windows 11", "amd64"))
        assertEquals("macos-arm64", ReleasePlatform.of("Mac OS X", "aarch64"))
        assertEquals("macos-x64", ReleasePlatform.of("Mac OS X", "x86_64"))
    }
}
