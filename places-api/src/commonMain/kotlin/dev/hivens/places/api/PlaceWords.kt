package dev.hivens.places.api

/**
 * Groups places are commonly gathered by, so modules that bring places and navigations that show them agree without
 * knowing each other. An open list: a module may name a group of its own, which a navigation shows however it shows a
 * group it has no special place for.
 */
object PlaceGroups {
    /** Playing: the packs and where new ones come from. */
    const val PLAY: String = "play"

    /** The player: who they are and how they look. */
    const val PLAYER: String = "player"

    /** The launcher itself: its settings, its console, about it. */
    const val LAUNCHER: String = "launcher"

    /** What is new. */
    const val NEWS: String = "news"
}

/**
 * Hints at how a place may be pictured, commonly understood the same way, as [PlaceGroups] are. An open list: a
 * navigation pictures a hint it does not know as it pictures a place with none.
 */
object PlaceHints {
    /** A few houses: where one's own things live, the packs. */
    const val COTTAGES: String = "cottages"

    /** A market stall: where new things are found, the catalogue. */
    const val MARKET: String = "market"

    /** A board of notices: the news. */
    const val NOTICEBOARD: String = "noticeboard"

    /** A house with a flag: one's own place, the profile. */
    const val FLAG_HOUSE: String = "flag-house"

    /** A mannequin and a chest: what one wears, the wardrobe. */
    const val MANNEQUIN: String = "mannequin"

    /** A smithy: where things are adjusted, the settings. */
    const val SMITHY: String = "smithy"

    /** A terminal: the console. */
    const val TERMINAL: String = "terminal"

    /** A lighthouse: about the launcher. */
    const val LIGHTHOUSE: String = "lighthouse"
}
