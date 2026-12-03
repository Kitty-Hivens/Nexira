package dev.hivens.library.page.api

import dev.hivens.widget.model.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryPageApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.libraryPageApi")) { "the build did not pass nexira.libraryPageApi" }
        assertEquals(LibraryPageApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the page is shown as the screen it has always been`() {
        assertEquals("library", LibraryPage.Screen.value)
    }
}
