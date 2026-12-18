package dev.hivens.app.notices

import dev.hivens.app.notices.api.AppNotices
import dev.hivens.app.notices.api.AppNoticesApi
import dev.hivens.app.notices.api.ComponentKind
import dev.hivens.app.notices.api.LicenseFamily
import dev.hivens.module.ApiVersion
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the provider says about itself, and what it reads of a list an assembly's build wrote. */
class AppNoticesModuleTest {

    private val notices = assertIs<ClasspathNotices>(AppNotices.found)

    @Test
    fun `it answers the application notices api at the version the contract declares`() {
        assertEquals(mapOf(AppNoticesApi.ID to AppNoticesApi.VERSION), AppNoticesModule.provides)
        val stamped = requireNotNull(System.getProperty("nexira.appNoticesApi")) { "the build did not pass nexira.appNoticesApi" }
        assertEquals(AppNoticesApi.VERSION, ApiVersion.parse(stamped))
        assertTrue(AppNoticesModule.contributions.isEmpty())
    }

    @Test
    fun `it reads the libraries and the components the build wrote`() {
        assertEquals(listOf("Ktor", "jsoup"), notices.shipped.libraries.map { it.name })
        assertEquals(listOf(ComponentKind.Font, ComponentKind.Native), notices.shipped.components.map { it.kind })
        assertEquals(":look:type-nx", notices.shipped.components.first().module)
    }

    @Test
    fun `a text is the library's own file where it has one and the license's standard text otherwise`() = runBlocking {
        val (ktor, jsoup) = notices.shipped.libraries
        assertTrue(notices.text(jsoup).orEmpty().contains("jsoup test holder"))
        assertTrue(notices.text(ktor).orEmpty().contains("Apache License"))
        val (face, resvg) = notices.shipped.components
        assertTrue(notices.text(face).orEmpty().contains("Some Face test holder"))
        val both = notices.text(resvg).orEmpty()
        assertTrue("APACHE LICENSE 2.0" in both && "MIT LICENSE" in both, "an alternative of two shows both texts")
    }

    /** The application's own license is the repository's, which the build copies in rather than a copy kept here. */
    @Test
    fun `the application's own license is the GPLv3 the repository holds`() = runBlocking {
        val own = notices.ownLicense()
        assertTrue("GNU GENERAL PUBLIC LICENSE" in own && "Version 3" in own)
    }

    @Test
    fun `an expression reads out by name and falls in its family`() {
        assertEquals("Apache License 2.0 / GNU LGPL 2.1 or later", notices.licenseName("Apache-2.0 OR LGPL-2.1-or-later"))
        assertEquals("BSD 3-Clause License + zlib License", notices.licenseName("BSD-3-Clause AND Zlib"))
        assertEquals(LicenseFamily.WeakCopyleft, notices.family("EPL-2.0 OR LGPL-2.1-only"))
        assertEquals(LicenseFamily.Apache, notices.family("Apache-2.0"))
        assertEquals(LicenseFamily.Font, notices.family("OFL-1.1"))
        assertEquals(LicenseFamily.Unknown, notices.family("Something-1.0"))
    }

    @Test
    fun `nothing written is nothing shipped`() {
        val read = readShipped(null)
        assertTrue(read.shipped.libraries.isEmpty() && read.shipped.components.isEmpty())
    }

    @Test
    fun `it is named in every language the launcher ships`() {
        assertEquals(setOf("en", "ru", "de", "ja"), AppNoticesModule.strings.tables.keys)
        assertNotNull(AppNoticesModule.strings.tables.values.all { AppNoticesModule.name in it }.takeIf { it })
    }
}
