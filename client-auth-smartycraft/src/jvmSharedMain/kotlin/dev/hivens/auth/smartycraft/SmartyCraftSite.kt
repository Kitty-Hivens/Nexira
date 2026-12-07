package dev.hivens.auth.smartycraft

/**
 * SmartyCraft's own site, which is not the bridge and is not an API.
 *
 * It is here because two different things are needed and used to be one value: where the launcher
 * ASKS, which is the bridge, and where a person READS, which is the site. A sign-up page, a news
 * entry's picture and a player's page are links somebody opens in a browser, and they must keep
 * pointing at the site whatever address the launcher happens to ask at.
 */
object SmartyCraftSite {
    const val BASE: String = "https://www.smartycraft.ru"

    /** The host the certificate a person let through is keyed by, for the direct path to it. */
    const val HOST: String = "www.smartycraft.ru"

    /** Where somebody makes an account. */
    val REGISTER: String get() = "$BASE/register"
}
