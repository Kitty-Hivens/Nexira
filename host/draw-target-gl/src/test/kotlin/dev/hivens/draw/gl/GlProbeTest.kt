package dev.hivens.draw.gl

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The probe has to reach the process that asks. What it answers belongs to the machine and is not asserted, only
 * that it was the question that was answered: the packaged launcher used to start a second launcher instead, and
 * read its quiet exit as yes.
 */
class GlProbeTest {

    @Test
    fun `the child hears the question and answers it`() {
        val java = assertNotNull(GlProbe.runtimeIn(Path.of(System.getProperty("java.home"))), "this runtime has no java")
        // The dummy driver, so the answer needs no display and no graphics driver of the machine.
        val child = GlProbe.question(java, System.getProperty("java.class.path"))
            .apply { environment()["SDL_VIDEO_DRIVER"] = "dummy" }
            .start()
        assertTrue(child.waitFor(60, TimeUnit.SECONDS), "the child never came back")
        assertTrue(child.exitValue() in setOf(GlProbe.YES, GlProbe.NO), "left with ${child.exitValue()}, which is no answer")
    }

    @Test
    fun `the runtime is the one under its home, and a runtime without java is none`() {
        val home = Files.createTempDirectory("nexira-runtime-")
        try {
            assertNull(GlProbe.runtimeIn(home))
            val java = Files.createFile(Files.createDirectory(home.resolve("bin")).resolve("java"))
            assertEquals(java, GlProbe.runtimeIn(home))
        } finally {
            home.toFile().deleteRecursively()
        }
    }
}
