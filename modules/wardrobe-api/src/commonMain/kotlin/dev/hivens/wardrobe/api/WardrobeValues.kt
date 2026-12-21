package dev.hivens.wardrobe.api

import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SkinUploadStatus

enum class LookKind { Skin, Cape }

/**
 * One skin or cape.
 *
 * - [texture]: the PNG path. Its content does not change while the id stays, so a derived picture can be cached.
 * - [slim]: a skin for narrow arms, read from the picture.
 * - [standard]: a game skin or a cape given by the service. It can be worn, not renamed or removed.
 */
data class LookView(
    val id: String,
    val name: String,
    val kind: LookKind,
    val texture: String,
    val slim: Boolean,
    val standard: Boolean,
)

/**
 * The wardrobe.
 *
 * - [skins]: the user's skins, newest first.
 * - [standard]: the game's skins, read from an installed client. Empty until one is installed.
 * - [capes]: the user's capes, newest first, or the account's capes where [CapeStanding.Given].
 * - [wornSkin], [wornCape]: ids of the worn look, null where unknown. An account without its own skin wears a standard
 *   one.
 * - [account]: the player [WardrobeKeys.Wear] applies to, the one playing. Null where nobody can be dressed.
 */
data class WardrobeView(
    val skins: List<LookView>,
    val standard: List<LookView>,
    val capes: List<LookView>,
    val wornSkin: String? = null,
    val wornCape: String? = null,
    val account: PlayerRef? = null,
    val capeStanding: CapeStanding = CapeStanding.Unknown,
) {
    /** The look with this id, in any list. */
    fun look(id: String): LookView? = skins.find { it.id == id } ?: standard.find { it.id == id } ?: capes.find { it.id == id }
}

/**
 * Whether the account may wear a cape, as its service decides. Treat [Unknown] as allowed: a wrong offer costs one
 * refusal. [Given]: the service gives capes itself, the user picks among them and uploads none.
 */
enum class CapeStanding { Allowed, Refused, Unknown, Given }

/** A player of the service [provider], by name and, where the service has one, uuid. */
data class PlayerRef(val name: String, val provider: String = AccountKeys.SMARTYCRAFT, val uuid: String = "") {
    /** The identity key: the name at SmartyCraft, the uuid elsewhere. */
    val key: String get() = if (provider == AccountKeys.SMARTYCRAFT) name else "$provider:${uuid.ifBlank { name }}"
}

/** A look to apply. [ticket] is the caller's, returned in [WearingView]. */
data class WearLook(val lookId: String, val ticket: String = "")

/** The latest look requested and its upload status. */
data class WearingView(val lookId: String, val ticket: String, val status: SkinUploadStatus)

/** A PNG to add as [name]. [ticket] is the caller's, returned in [AddedView]. */
class AddLook(val png: ByteArray, val name: String, val kind: LookKind, val ticket: String = "")

/** The result of an [AddLook]: the [lookId], or a [refusal] code below. */
data class AddedView(val ticket: String, val lookId: String? = null, val refusal: String? = null) {
    companion object {
        /** The bytes are not a picture. */
        const val NOT_A_PICTURE: String = "not-a-picture"

        /** Not a skin size: 64 by 64, 64 by 32, or a multiple of either. */
        const val WRONG_SIZE: String = "wrong-size"

        /** The file could not be written. */
        const val NOT_KEPT: String = "not-kept"
    }
}

data class RenameLook(val lookId: String, val name: String)

/** A skin lookup. [again] bypasses the cached skin. */
data class AskPlayer(val player: PlayerRef, val again: Boolean = false)

/**
 * A player's skin. [texture] is the PNG path or null. [revision] changes when the file at [texture] changes, since the
 * path stays the same.
 */
data class PlayerSkinView(
    val status: Status,
    val texture: String? = null,
    val revision: Long = 0L,
) {
    /** [None]: the player has no skin, or there is nobody to ask. */
    enum class Status { Looking, Found, None }
}
