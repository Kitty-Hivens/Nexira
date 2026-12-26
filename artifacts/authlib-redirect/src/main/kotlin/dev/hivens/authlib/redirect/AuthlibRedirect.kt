package dev.hivens.authlib.redirect

import dev.hivens.accounts.provider.api.GameAgent
import java.io.InputStream

/**
 * Where the game's authlib asks about sessions in place of Mojang, and what it takes from there. [agent] is what a provider
 * puts into its game terms.
 *
 * An address left out stays Mojang's. The properties `minecraft.api.*.host` of the game do for the calls of authlib from
 * Minecraft 1.16.4 on and are the provider's to set beside this. The agent is for the versions before, and for what no
 * property reaches: where skins may come from, their signature, and what a join is answered with.
 */
class AuthlibRedirect(
    /** Where a game says that it joins a server. */
    val join: String? = null,
    /** Where a server asks whether a player did, a world opened to the local network among them. */
    val hasJoined: String? = null,
    /** What the address of a player's profile starts with. The uuid without dashes is written right behind it. */
    val profile: String? = null,
    /** The one host skins are at. authlib 7.0.63 to 9 compares the host of a skin with it whole. */
    val skinHost: String? = null,
    /** The domains skins are on, any host of theirs, for an authlib before that. It has room for two. */
    val skinDomains: List<String> = emptyList(),
    /** Whether the service's skins are shown though Mojang did not sign them. */
    val unsignedTextures: Boolean = false,
    /** Whether the service answers a join with a body, where Mojang answers with none. authlib from 6 on takes that for a failure. */
    val joinAnswersBody: Boolean = false,
) {
    init {
        require(skinDomains.size <= 2) { "authlib has room for two skin domains, not ${skinDomains.size}" }
    }

    /** The agent with these values as its options. */
    fun agent(): GameAgent = GameAgent(NAME, options()) { jar() }

    private fun options(): String = buildList {
        join?.let { add("join" to it) }
        hasJoined?.let { add("hasJoined" to it) }
        profile?.let { add("profile" to it) }
        skinHost?.let { add("skinHost" to it) }
        skinDomains.forEach { add("skinDomain" to it) }
        if (unsignedTextures) add("unsignedTextures" to "true")
        if (joinAnswersBody) add("joinAnswersBody" to "true")
    }.joinToString(",") { (key, value) -> "$key=${encoded(value)}" }

    private companion object {
        /** What the jar is unpacked as. */
        const val NAME = "authlib-agent"

        /** What an address is made of and the options leave alone. A comma parts them, and a space would part the command line. */
        const val PLAIN = "-._~:/?&="

        fun encoded(value: String): String = buildString {
            for (byte in value.toByteArray()) {
                val char = byte.toInt().toChar()
                if (char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char in PLAIN) append(char) else append("%%%02X".format(byte))
            }
        }

        /** Beside this class among the resources, put there by the build. */
        fun jar(): InputStream? = AuthlibRedirect::class.java.getResourceAsStream("authlib-agent.jar")
    }
}
