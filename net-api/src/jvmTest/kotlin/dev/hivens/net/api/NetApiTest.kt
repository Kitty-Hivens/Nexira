package dev.hivens.net.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals

class NetApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.netApi")) { "the build did not pass nexira.netApi" }
        assertEquals(NetApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `every key carries the id its constant names, at the app level`() {
        assertEquals(NetKeys.SSL_BYPASS_ID, NetKeys.SslBypass.id)
        assertEquals(NetKeys.CERTIFICATE_QUESTION_ID, NetKeys.CertificateQuestion.id)
        assertEquals(NetKeys.TRUST_CERTIFICATE_ID, NetKeys.TrustCertificate.id)
        assertEquals(NetKeys.DECLINE_CERTIFICATE_ID, NetKeys.DeclineCertificate.id)
        listOf(NetKeys.SslBypass.level, NetKeys.CertificateQuestion.level, NetKeys.TrustCertificate.level, NetKeys.DeclineCertificate.level)
            .forEach { assertEquals(ScopeLevel.App, it) }
    }
}
