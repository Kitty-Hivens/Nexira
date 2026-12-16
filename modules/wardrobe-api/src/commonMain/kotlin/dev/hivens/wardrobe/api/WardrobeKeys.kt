package dev.hivens.wardrobe.api

import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey

/**
 * Every key the wardrobe answers: the id as a constant, for `needs` and for the document, and the typed key.
 *
 * All of them live at the app level, since the skins are the person's and not a window's. Commands are fire and forget,
 * and what came of one is read from a source: [Wear] from [Wearing], [Add] from [Added], the rest from [Wardrobe].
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

    /** The skins and capes there are and which are worn, or null until they were first read off the disk. */
    val Wardrobe: SourceKey<WardrobeView?> = SourceKey(WARDROBE_ID)

    /** The latest [Wear] and where it stands, or null where none was asked for since the start. */
    val Wearing: SourceKey<WearingView?> = SourceKey(WEARING_ID)

    /** The latest [Add] and what came of it, or null where none was asked for since the start. */
    val Added: SourceKey<AddedView?> = SourceKey(ADDED_ID)

    /** The skins of players asked about by [AskPlayer], by their [PlayerRef.key]. */
    val Players: SourceKey<Map<String, PlayerSkinView>> = SourceKey(PLAYERS_ID)

    /** Puts a look on the account [WardrobeView.account] names. This is what reaches a server, and nothing before it does. */
    val Wear: CommandKey<WearLook> = CommandKey(WEAR_ID)

    /** Takes the worn cape off, where the service gives its capes itself ([CapeStanding.Given]). Read from [Wearing], with no look in it. */
    val TakeOffCape: CommandKey<Unit> = CommandKey(TAKE_OFF_CAPE_ID)

    /** Takes a picture into the wardrobe. One with the same pixels as a look already there is that look. */
    val Add: CommandKey<AddLook> = CommandKey(ADD_ID)

    /** Gives a look of the person's own another name. */
    val Rename: CommandKey<RenameLook> = CommandKey(RENAME_ID)

    /** Removes the person's own look of this id with its file. At once, so whatever offers it asks the person first. */
    val Remove: CommandKey<String> = CommandKey(REMOVE_ID)

    /** Finds the skin of a player, for [Players]. */
    val AskPlayer: CommandKey<AskPlayer> = CommandKey(ASK_PLAYER_ID)
}
