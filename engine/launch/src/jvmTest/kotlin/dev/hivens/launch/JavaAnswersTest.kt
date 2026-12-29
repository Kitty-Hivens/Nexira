package dev.hivens.launch

import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a Java says of an option when it is started with it, asked of the one that runs the tests. */
class JavaAnswersTest {
    private fun java(path: String) = ProcessRuntime(path, javaMajor = null, logHandler = mockk())

    @Test
    fun `an option the Java has is accepted, and one it does not have or a Java that is not there is not`() = runTest {
        val own = java(File(System.getProperty("java.home"), "bin/java").path)
        assertTrue(own.accepts(listOf("-XX:+UseSerialGC")))
        assertFalse(own.accepts(listOf("-XX:+UseNoSuchCollector")))
        assertFalse(java("/no/such/java").accepts(emptyList()))
    }
}
