package dev.hivens.diagnostics.api

import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DiagnosticsApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.diagnosticsApi")) { "the build did not pass nexira.diagnosticsApi" }
        assertEquals(DiagnosticsApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `every key carries the id its constant names, at the app level`() {
        assertEquals(DiagnosticsKeys.FOLDERS_ID, DiagnosticsKeys.Folders.id)
        assertEquals(DiagnosticsKeys.BUNDLE_ID, DiagnosticsKeys.Bundle.id)
        assertEquals(DiagnosticsKeys.MAKE_BUNDLE_ID, DiagnosticsKeys.MakeBundle.id)
        assertEquals(DiagnosticsKeys.REPORT_BUNDLE_ID, DiagnosticsKeys.ReportBundle.id)
        listOf(DiagnosticsKeys.Folders.level, DiagnosticsKeys.Bundle.level, DiagnosticsKeys.MakeBundle.level, DiagnosticsKeys.ReportBundle.level)
            .forEach { assertEquals(ScopeLevel.App, it) }
    }

    @Test
    fun `an assembly that brings nothing to write crashes down answers null`() = assertNull(CrashReports.found)
}
