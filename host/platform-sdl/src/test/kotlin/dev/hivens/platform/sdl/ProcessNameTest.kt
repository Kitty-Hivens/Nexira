package dev.hivens.platform.sdl

import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.condition.OS
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

/** The name of this process as the system lists it. */
@EnabledOnOs(OS.LINUX)
class ProcessNameTest {
    private fun listed(): String = Files.readString(Path.of("/proc/self/comm")).trim()

    @Test
    fun `the process is listed under the name of the application`() {
        val before = listed()
        try {
            nameProcess("Nexira")
            assertEquals("Nexira", listed())
        } finally {
            nameProcess(before)
        }
    }
}
