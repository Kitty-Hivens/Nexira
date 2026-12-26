package dev.hivens.auth.smartycraft

import dev.hivens.accounts.provider.api.GameAgent
import dev.hivens.accounts.provider.api.GameTerms

/**
 * What a game joins a server of SmartyCraft with: its authlib asks the bridge about sessions and not Mojang.
 *
 * authlib reads the hosts all or none, and joins against Mojang where one it knows is missing: session and services from
 * Minecraft 1.16.4, profiles beside them from 1.21.11. From 26.3 it reads the address of one document that names every
 * endpoint. The agent does what no property can: the calls of an older authlib, and an answer and skins that are not signed.
 */
internal class SmartyCraftGameTerms(
    private val config: BridgeConfig,
    /** Whether the person lets the agent into the game. */
    private val agentOn: () -> Boolean,
) {
    fun terms(): GameTerms {
        val origin = "https://${config.host}"
        val on = agentOn()
        return GameTerms(
            jvmArgs = listOf(
                "-Dminecraft.api.auth.host=${config.baseUrl}/launcher/",
                "-Dminecraft.api.account.host=${config.baseUrl}/launcher/",
                "-Dminecraft.api.session.host=$origin",
                "-Dminecraft.api.services.host=$origin",
                "-Dminecraft.api.profiles.host=$origin",
                "-Dminecraft.api.discovery.host=$origin/minecraft/client",
            ),
            agents = if (on) listOf(GameAgent("authlib-agent", "host=${config.host}") { javaClass.getResourceAsStream(AGENT) }) else emptyList(),
            launcherName = LAUNCHER_NAME,
            warning = if (on) null else "The network agent is switched off, the SmartyCraft join will be rejected",
        )
    }

    private companion object {
        const val AGENT = "/runtime/authlib-agent.jar"

        /** The service's own launcher, which is what its players are expected to come from. */
        const val LAUNCHER_NAME = "smartycraft"
    }
}
