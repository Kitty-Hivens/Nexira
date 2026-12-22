package dev.hivens.launcher.network

/**
 * Where the launcher's upstream is read in a browser, as the shell needs it: the address its news links are
 * built from.
 *
 * It exists so that the shell does not read the configuration of whoever speaks the upstream's protocol. What the
 * upstream is, and how its addresses are built, belongs to that provider.
 */
data class UpstreamSite(
    val baseUrl: String,
)
