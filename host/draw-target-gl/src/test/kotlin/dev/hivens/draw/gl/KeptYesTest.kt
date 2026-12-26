package dev.hivens.draw.gl

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A yes is worth one start: it is there for the next one only where that one came as far as drawing. */
class KeptYesTest {

    @TempDir
    lateinit var dir: Path

    private val attempt get() = dir.resolve("cache").resolve("gl-probe.attempt")

    @Test
    fun `nothing kept is no driver`() {
        assertNull(KeptYes.take(attempt).driver)
    }

    @Test
    fun `a yes is kept by the driver it was given on`() {
        KeptYes.take(attempt).write("Mesa 26.1")
        assertEquals("Mesa 26.1", KeptYes.take(attempt).driver)
    }

    @Test
    fun `a start that took it and drew nothing leaves none for the next`() {
        KeptYes.take(attempt).write("Mesa 26.1")
        val taken = KeptYes.take(attempt)
        assertEquals("Mesa 26.1", taken.driver)
        assertNull(KeptYes.take(attempt).driver)
    }
}
