package dev.hivens.smartycraft.api

import dev.hivens.scope.SourceKey

/** The keys SmartyCraft answers, each with its id as a constant for `needs` and documents. */
object SmartyCraftKeys {
    const val STANDINGS_ID: String = "smartycraft.standings"

    /**
     * Each account's standing from its last sign-in, one of an earlier start among them, by player uuid without dashes. An
     * account not signed in yet is absent, which is not a balance of zero.
     */
    val Standings: SourceKey<Map<String, SmartyCraftStanding>> = SourceKey(STANDINGS_ID)
}

/** An account's [balance] and its [clan] tag, null without a clan. */
data class SmartyCraftStanding(val balance: Int, val clan: String? = null)
