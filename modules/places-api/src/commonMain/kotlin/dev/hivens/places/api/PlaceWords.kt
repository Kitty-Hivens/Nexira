package dev.hivens.places.api

/**
 * Common place groups, shared by modules that add places and navigations that show them. Open: a module may use its own
 * group, which a navigation shows like any unknown group.
 */
object PlaceGroups {
    /** Packs and the catalogue. */
    const val PLAY: String = "play"

    /** Profile and appearance. */
    const val PLAYER: String = "player"

    /** Settings, console, about. */
    const val LAUNCHER: String = "launcher"

    const val NEWS: String = "news"
}

/** Common hints for how a place is pictured. Open: a navigation treats an unknown hint as none. */
object PlaceHints {
    /** Houses: the packs. */
    const val COTTAGES: String = "cottages"

    /** A market stall: the catalogue. */
    const val MARKET: String = "market"

    /** A notice board: the news. */
    const val NOTICEBOARD: String = "noticeboard"

    /** A house with a flag: the profile. */
    const val FLAG_HOUSE: String = "flag-house"

    /** A mannequin and a chest: the wardrobe. */
    const val MANNEQUIN: String = "mannequin"

    /** A smithy: the settings. */
    const val SMITHY: String = "smithy"

    /** A terminal: the console. */
    const val TERMINAL: String = "terminal"

    /** A lighthouse: about the launcher. */
    const val LIGHTHOUSE: String = "lighthouse"
}
