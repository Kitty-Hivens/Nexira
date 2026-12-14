package dev.hivens.ui.nx

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

/** That a jar built against this library is told the truth about the version it was built against. */
class NxUiTest {

    /**
     * The number a module build stamps into its manifest and the number this library answers with live
     * in two files, a Gradle property and a constant, and nothing but this holds them together. Apart,
     * a jar is refused for a version this carries or accepted for one it does not.
     */
    @Test
    fun `the version module builds stamp is the version the library says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.nxUiApi")) { "the build did not pass nexira.nxUiApi" }
        assertEquals(NxUi.VERSION, ApiVersion.parse(stamped))
    }
}
