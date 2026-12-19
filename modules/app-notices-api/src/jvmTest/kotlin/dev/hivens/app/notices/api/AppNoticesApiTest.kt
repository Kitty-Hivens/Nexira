package dev.hivens.app.notices.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppNoticesApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.appNoticesApi")) { "the build did not pass nexira.appNoticesApi" }
        assertEquals(AppNoticesApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `the api is named by the id a manifest uses`() {
        assertEquals("nexira.app.notices", AppNoticesApi.ID)
    }

    /** This module's own class path carries no provider, which is an assembly with nothing to say, not a fault. */
    @Test
    fun `with no provider on the class path the contract answers nothing`() {
        assertNull(AppNotices.found)
    }

    @Test
    fun `copyleft is the families that ask for changes shared alike`() {
        assertTrue(LicenseFamily.Gpl.copyleft && LicenseFamily.WeakCopyleft.copyleft && LicenseFamily.Font.copyleft)
        assertTrue(!LicenseFamily.Apache.copyleft && !LicenseFamily.Notice.copyleft && !LicenseFamily.Unknown.copyleft)
    }
}
