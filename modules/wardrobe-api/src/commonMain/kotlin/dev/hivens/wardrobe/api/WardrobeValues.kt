package dev.hivens.wardrobe.api

import dev.hivens.accounts.api.SkinUploadStatus

enum class LookKind { Skin, Cape }

/** One skin or cape. */
data class LookView(
    val id: String,
    val name: String,
    val kind: LookKind,
    /** The PNG it is. What is at this path never changes while the look has this id, so a picture made of it may be kept. */
    val texture: String,
    /** Whether a skin is drawn for the narrow arms. Read off the picture. */
    val slim: Boolean,
    /** One of the game's own, which can be worn and neither renamed nor removed. */
    val standard: Boolean,
)

/** The wardrobe as it is. */
data class WardrobeView(
    /** The person's own skins, the newest first. */
    val skins: List<LookView>,
    /** The game's own skins, read out of a client the launcher has. Empty until there is one. */
    val standard: List<LookView>,
    /** The person's own capes, the newest first. */
    val capes: List<LookView>,
    /** The ids of the skin and the cape worn now, null where it is not known. */
    val wornSkin: String? = null,
    val wornCape: String? = null,
    /** The name of the player [WardrobeKeys.Wear] dresses, null where no account is signed in that can be dressed. */
    val account: String? = null,
    val capeStanding: CapeStanding = CapeStanding.Unknown,
) {
    /** The look of this id, wherever it stands. */
    fun look(id: String): LookView? = skins.find { it.id == id } ?: standard.find { it.id == id } ?: capes.find { it.id == id }
}

/**
 * Whether the account may wear a cape, which its own service decides. [Unknown] is an answer: a cape offered wrongly
 * costs one refusal, and one hidden wrongly leaves somebody entitled to it with nothing to press.
 */
enum class CapeStanding { Allowed, Refused, Unknown }

/** The look [lookId] to put on. [ticket] is the caller's own, handed back in [WearingView]. */
data class WearLook(val lookId: String, val ticket: String = "")

/** The latest look asked to be put on, and how it goes in the accounts' own words. */
data class WearingView(val lookId: String, val ticket: String, val status: SkinUploadStatus)

/** The PNG [png] to take in as [name]. [ticket] is the caller's own, handed back in [AddedView]. */
class AddLook(val png: ByteArray, val name: String, val kind: LookKind, val ticket: String = "")

/** What came of an [AddLook]: the look it is now, [lookId], or why it is none, one of the words below. */
data class AddedView(val ticket: String, val lookId: String? = null, val refusal: String? = null) {
    companion object {
        /** The bytes are no picture. */
        const val NOT_A_PICTURE: String = "not-a-picture"

        /** A picture of a size no skin has: 64 by 64 or 64 by 32, or a multiple of either. */
        const val WRONG_SIZE: String = "wrong-size"

        /** It could not be written. */
        const val NOT_KEPT: String = "not-kept"
    }
}

data class RenameLook(val lookId: String, val name: String)

/** The player [name] to find the skin of. With [again] the one kept from before is not taken. */
data class AskPlayer(val name: String, val again: Boolean = false)

/** A player's skin. */
data class PlayerSkinView(
    val status: Status,
    /** The PNG it is, null where there is none. */
    val texture: String? = null,
    /** Differs whenever what is at [texture] does, since a player's skin is kept under the same path. */
    val revision: Long = 0L,
) {
    /** [None] is a player with no skin, or nobody to ask about it. */
    enum class Status { Looking, Found, None }
}
