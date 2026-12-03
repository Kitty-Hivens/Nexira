package dev.hivens.net.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey

/**
 * The network API: what another module compiles against to read whether the launcher's own server is reached past a
 * certificate it does not trust, and to answer the question about one that was refused ([NetKeys]). The host answers it.
 */
object NetApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.net"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. Module
     * builds stamp their manifests from the `nexira.netApi` Gradle property, which a test holds equal to this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}

/** The network's keys, at the app level. */
object NetKeys {
    const val SSL_BYPASS_ID: String = "ssl.bypass"
    const val CERTIFICATE_QUESTION_ID: String = "net.certificate.question"
    const val TRUST_CERTIFICATE_ID: String = "net.certificate.trust"
    const val DECLINE_CERTIFICATE_ID: String = "net.certificate.decline"

    /** Whether the person let the launcher reach its own server past a certificate it does not trust. */
    val SslBypass: SourceKey<Boolean> = SourceKey(SSL_BYPASS_ID, ScopeLevel.App)

    /**
     * The host whose certificate was refused and waits for the person's answer, null while nothing waits. Answered
     * through [TrustCertificate] or [DeclineCertificate].
     */
    val CertificateQuestion: SourceKey<String?> = SourceKey(CERTIFICATE_QUESTION_ID, ScopeLevel.App)

    /**
     * Trusts the host [CertificateQuestion] names until this time, in milliseconds since the epoch, and runs what waited
     * for it. Does nothing while no question waits.
     */
    val TrustCertificate: CommandKey<Long> = CommandKey(TRUST_CERTIFICATE_ID, ScopeLevel.App)

    /** Turns the question down: nothing asks about that host again until the launcher starts again. */
    val DeclineCertificate: CommandKey<Unit> = CommandKey(DECLINE_CERTIFICATE_ID, ScopeLevel.App)
}
