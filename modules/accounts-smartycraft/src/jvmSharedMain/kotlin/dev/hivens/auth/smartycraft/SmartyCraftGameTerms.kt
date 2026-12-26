package dev.hivens.auth.smartycraft

import dev.hivens.accounts.provider.api.GameTerms
import dev.hivens.authlib.redirect.AuthlibRedirect

/**
 * What a game joins a server of SmartyCraft with: its authlib asks the bridge about sessions and not Mojang.
 *
 * authlib reads the hosts all or none, and joins against Mojang where one it knows is missing: session and services from
 * Minecraft 1.16.4, profiles beside them from 1.21.11. From 26.3 it reads the address of one document that names every
 * endpoint. The agent does what no property can: the calls of an older authlib, and an answer and skins that are not signed.
 */
internal class SmartyCraftGameTerms(private val config: BridgeConfig) {
    fun terms(): GameTerms {
        val origin = "https://${config.host}"
        return GameTerms(
            jvmArgs = listOf(
                "-Dminecraft.api.auth.host=${config.baseUrl}/launcher/",
                "-Dminecraft.api.account.host=${config.baseUrl}/launcher/",
                "-Dminecraft.api.session.host=$origin",
                "-Dminecraft.api.services.host=$origin",
                "-Dminecraft.api.profiles.host=$origin",
                "-Dminecraft.api.discovery.host=$origin/minecraft/client",
            ),
            agents = listOf(redirect(origin).agent()),
            launcherName = LAUNCHER_NAME,
        )
    }

    /** Their three calls at [origin], whose answers keep to no signature of Mojang's, and their skins, which are on their site. */
    private fun redirect(origin: String) = AuthlibRedirect(
        join = "$origin/launcher/auth_joinserver.php",
        hasJoined = "$origin/launcher/auth_has_joined.php",
        profile = "$origin/launcher/auth_profile.php?user=",
        skinHost = SmartyCraftSite.HOST,
        skinDomains = listOf(SmartyCraftSite.HOST, config.host).map { it.removePrefix("www.") },
        unsignedTextures = true,
        joinAnswersBody = true,
    )

    private companion object {
        /** The service's own launcher, which is what its players are expected to come from. */
        const val LAUNCHER_NAME = "smartycraft"
    }
}
