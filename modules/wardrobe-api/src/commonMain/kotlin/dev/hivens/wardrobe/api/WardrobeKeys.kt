package dev.hivens.wardrobe.api

import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey

/**
 * The wardrobe keys, at app level, each with its id as a constant. Commands return nothing: read the result of [Wear]
 * from [Wearing], of [Add] from [Added], of the rest from [Wardrobe].
 */
object WardrobeKeys {
    const val WARDROBE_ID: String = "wardrobe.looks"
    const val WEARING_ID: String = "wardrobe.wearing"
    const val ADDED_ID: String = "wardrobe.added"
    const val PLAYERS_ID: String = "wardrobe.players"

    const val WEAR_ID: String = "wardrobe.wear"
    const val ADD_ID: String = "wardrobe.add"
    const val RENAME_ID: String = "wardrobe.rename"
    const val REMOVE_ID: String = "wardrobe.remove"
    const val ASK_PLAYER_ID: String = "wardrobe.players.ask"
    const val TAKE_OFF_CAPE_ID: String = "wardrobe.cape.takeOff"

    /** The skins and capes and which are worn, or null until first read from disk. */
    val Wardrobe: SourceKey<WardrobeView?> = SourceKey(WARDROBE_ID)

    /** The latest [Wear] and its status, or null before the first. */
    val Wearing: SourceKey<WearingView?> = SourceKey(WEARING_ID)

    /** The latest [Add] and its result, or null before the first. */
    val Added: SourceKey<AddedView?> = SourceKey(ADDED_ID)

    /** Skins of players requested with [AskPlayer], by [PlayerRef.key]. */
    val Players: SourceKey<Map<String, PlayerSkinView>> = SourceKey(PLAYERS_ID)

    /** Applies a look to [WardrobeView.account]. The only command that contacts a server. */
    val Wear: CommandKey<WearLook> = CommandKey(WEAR_ID)

    /** Removes the worn cape where [CapeStanding.Given]. The result is in [Wearing], with no look id. */
    val TakeOffCape: CommandKey<Unit> = CommandKey(TAKE_OFF_CAPE_ID)

    /** Adds a picture. A picture with the same pixels as an existing look returns that look. */
    val Add: CommandKey<AddLook> = CommandKey(ADD_ID)

    val Rename: CommandKey<RenameLook> = CommandKey(RENAME_ID)

    /** Removes the user's look with this id, with its file, at once. Confirm with the user before. */
    val Remove: CommandKey<String> = CommandKey(REMOVE_ID)

    /** Looks up a player's skin, reported in [Players]. */
    val AskPlayer: CommandKey<AskPlayer> = CommandKey(ASK_PLAYER_ID)
}
