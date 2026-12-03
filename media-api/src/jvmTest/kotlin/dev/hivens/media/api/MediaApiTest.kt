package dev.hivens.media.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals

class MediaApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.mediaApi")) { "the build did not pass nexira.mediaApi" }
        assertEquals(MediaApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the window's video lives at the window's level`() {
        assertEquals(ScopeLevel.Window, MediaKeys.ShowVideo.level)
        assertEquals(ScopeLevel.Window, MediaKeys.Shown.level)
        assertEquals(ScopeLevel.Window, MediaKeys.CloseVideo.level)
    }
}
