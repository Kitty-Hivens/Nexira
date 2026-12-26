package dev.hivens.accounts.provider.api

import java.util.UUID

/**
 * The uuid the game itself derives from a name, which is what a game started with no token plays under, whoever's
 * session it was. Derived the same way, a world or a whitelist lines up with the same name in any other launcher.
 */
object NameUuid {

    /**
     * The offline UUID Minecraft derives for [name]:
     * `UUID.nameUUIDFromBytes("OfflinePlayer:<name>")` (a version-3 name UUID over
     * the UTF-8 bytes). This is the vanilla `Util.createOfflineUUID` scheme.
     */
    fun uuidFor(name: String): UUID =
        UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray(Charsets.UTF_8))

    /** [uuidFor] as the dash-free 32-hex form the game args and SessionData use. */
    fun dashlessUuidFor(name: String): String =
        uuidFor(name).toString().replace("-", "")
}
