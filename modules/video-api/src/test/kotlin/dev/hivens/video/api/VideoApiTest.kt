package dev.hivens.video.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VideoApiTest {
    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.videoApi")) { "the build did not pass nexira.videoApi" }
        assertEquals(VideoApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `a build that brings no engine has none`() = assertNull(VideoEngine.found)
}
