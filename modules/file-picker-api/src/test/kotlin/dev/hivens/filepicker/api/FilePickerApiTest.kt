package dev.hivens.filepicker.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class FilePickerApiTest {

    @Test
    fun `the version a jar is stamped with is the version of the API`() {
        val stamped = requireNotNull(System.getProperty("nexira.filePickerApi")) { "the build did not pass nexira.filePickerApi" }
        assertEquals(FilePickerApi.VERSION, ApiVersion.parse(stamped))
    }
}
