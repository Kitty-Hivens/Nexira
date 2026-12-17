package dev.hivens.smartycraft.api

import dev.hivens.scope.SourceKey

/** Every key SmartyCraft answers: the id as a constant, for `needs` and for the document, and the typed key. */
object SmartyCraftKeys {
    const val STANDINGS_ID: String = "smartycraft.standings"

    /**
     * What each account stood at when it was last signed in since the start, by the player's uuid without dashes. An
     * account that was not signed in yet is absent, and nothing is known of it: that is no balance of zero.
     */
    val Standings: SourceKey<Map<String, SmartyCraftStanding>> = SourceKey(STANDINGS_ID)
}

/** The [balance] of an account, and the tag of its [clan], null for a player in none. */
data class SmartyCraftStanding(val balance: Int, val clan: String? = null)
