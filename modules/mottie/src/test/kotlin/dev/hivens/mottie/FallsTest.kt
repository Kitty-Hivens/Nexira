package dev.hivens.mottie

import dev.hivens.launcher.CrashReporter
import dev.hivens.launcher.platform.PlatformPaths
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class FallsTest {
    @Test
    fun `an interface is drawn anew a few times, and again once it has stood for a while`() {
        val clock = TestTimeSource()
        val falls = Falls(CrashReporter(PlatformPaths(Files.createTempDirectory("mottie-falls"))), clock)
        assertEquals(listOf(true, true, true, false), List(4) { clock += 5.seconds; falls.mayTryAgain() })
        clock += Falls.WITHIN + 1.seconds
        assertEquals(true, falls.mayTryAgain())
    }
}
