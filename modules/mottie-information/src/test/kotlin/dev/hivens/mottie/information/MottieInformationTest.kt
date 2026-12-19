package dev.hivens.mottie.information

import dev.hivens.app.information.api.AppInformation
import java.nio.file.Path
import kotlin.io.path.readLines
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MottieInformationTest {
    /** A window is matched to its entry by these words, and where they part it wears another icon or none. */
    @Test
    fun `the window and the desktop entry say the same`() {
        val entry = Path.of(checkNotNull(System.getProperty("mottie.desktopEntry"))).readLines()
        fun said(key: String) = entry.first { it.startsWith("$key=") }.substringAfter('=')
        val mottie = assertIs<MottieInformation>(AppInformation.found)
        assertEquals(said("StartupWMClass"), mottie.windowClass)
        assertEquals(said("Icon"), mottie.icon)
        assertTrue(mottie.version.isNotBlank())
    }
}
