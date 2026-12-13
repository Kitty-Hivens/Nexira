package dev.hivens.launcher.network

/**
 * Where the launcher's upstream answers, as the shell needs it: the address every URL of it derives from, and the
 * host a certificate the person let through is keyed by.
 *
 * It exists so that the shell does not read the configuration of whoever speaks the upstream's protocol. What the
 * upstream is, and how its addresses are built, belongs to that provider. The shell needs two strings out of it, one
 * to key a certificate prompt by and one to build the news addresses from, and those two are this.
 */
data class UpstreamSite(
    val baseUrl: String,
    val certificateHost: String,
)
