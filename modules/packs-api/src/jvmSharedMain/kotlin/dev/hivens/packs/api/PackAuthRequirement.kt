package dev.hivens.packs.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Who a pack needs the person signed in as before the game starts, carried on
 * [CachedManifestSnapshot.authRequirement]. Null is a pack that names nobody, and it wants a licence: the
 * player's own Microsoft account, whatever source the pack came from.
 *
 * It answers two things when a person presses play. Whether to start at all: a pack whose provider nobody is
 * signed in with is refused by name, rather than started and left to fail later on a token the server has
 * already dropped. And whether to mint a session first: where the provider is there, the launcher signs in
 * again right before the spawn, so the game's first join carries a fresh session. A cold mod load takes
 * minutes, and a session minted before it can age out inside them.
 *
 * A requirement is held to only where the build carries its provider. One that signs nobody in with Microsoft
 * starts such a pack with no token.
 */
@Serializable
sealed interface PackAuthRequirement {
    /**
     * The SmartyCraft game-server id this content joins, or null for content
     * that needs no SC join (Microsoft-only). Lets the SC-binding path read
     * one accessor rather than match the variants.
     */
    val scServerId: String?

    /**
     * The providers this content asks the player to be signed in with, by their
     * registry id, for a screen that names them. The names are the providers' own,
     * from the auth registry, so a requirement says which and never spells a brand
     * itself.
     */
    val providerKeys: List<String>

    /**
     * Pack joins a SmartyCraft game server identified by [serverId].
     * The launcher re-runs `authService.login(player, pass, serverId)`
     * before spawn, so the game is handed a session minted for that launch.
     */
    // The name its records were written under, which stays as the package moves.
    @SerialName("hivens.core.data.PackAuthRequirement.SmartyCraft")
    @Serializable
    data class SmartyCraft(val serverId: String) : PackAuthRequirement {
        override val scServerId: String get() = serverId
        override val providerKeys: List<String> get() = listOf(PROVIDER_KEY)

        companion object {
            /**
             * Stable provider identifier shared by the launcher and
             * the UI. Carried on `LaunchError.MissingAuthProvider`;
             * each locale's `console.missing.auth.provider(providerKey)` of the console module
             * and `notifReasonMissingAuthProvider(providerKey)` keys
             * the localized string off this constant. Lives here so
             * the three sites (launcher controller, UI rendering,
             * tests) reference one source of truth instead of
             * trading bare strings.
             */
            const val PROVIDER_KEY: String = "smartycraft"
        }
    }

    /**
     * Licensed play via a Microsoft account (vanilla, Modrinth, CurseForge).
     * No SmartyCraft join, so [scServerId] is null.
     */
    // The name its records were written under, which stays as the package moves.
    @SerialName("hivens.core.data.PackAuthRequirement.Microsoft")
    @Serializable
    data object Microsoft : PackAuthRequirement {
        override val scServerId: String? get() = null
        override val providerKeys: List<String> get() = listOf(PROVIDER_KEY)

        const val PROVIDER_KEY: String = "microsoft"
    }
}
