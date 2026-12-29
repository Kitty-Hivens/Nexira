package dev.hivens.auth.smartycraft

import dev.hivens.accounts.api.AccountAppearance
import dev.hivens.accounts.api.AccountAppearances
import dev.hivens.accounts.api.AccountName
import dev.hivens.accounts.api.Permitted
import dev.hivens.clock.Clock
import dev.hivens.clock.SystemClock
import dev.hivens.http.HttpClientProvider
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentHashMap

/**
 * How a SmartyCraft account looks, as the bridge reads it off that account's public page.
 *
 * SmartyCraft gates a cape on leading a clan, and that is the only place in the launcher where it is
 * known: what leaves here is whether the cape is permitted, because the clans are theirs and a
 * wardrobe has no business in them. The word does not cross into the accounts API at all.
 *
 * The wardrobe used to fetch that page itself and scan its markup for a heading, which meant a player
 * whose provider does not route to SmartyCraft could never be shown as the clan leader they are, and
 * the cape they are entitled to was simply absent.
 *
 * Kept per name for [CACHE_TTL_MS], in memory. Who leads a clan changes when somebody is promoted,
 * which is not a thing that happens while a wardrobe is open. A call that failed is not kept, so the next
 * look asks the bridge again.
 *
 * The bridge is the only route to SmartyCraft. Where it cannot be reached nothing is known, and no
 * address on SmartyCraft's own site stands in for its answer.
 */
class SmartyCraftAppearances internal constructor(
    private val bridge: BridgeClient,
    private val clock: Clock = SystemClock,
) : AccountAppearances {

    constructor(
        clientProvider: HttpClientProvider,
        config: BridgeConfig,
        clock: Clock = SystemClock,
    ) : this(BridgeClient(clientProvider, config), clock)

    private data class Kept(val appearance: AccountAppearance, val at: Long)

    private val kept = ConcurrentHashMap<String, Kept>()
    private val log = LoggerFactory.getLogger("SmartyCraftAppearances")

    override suspend fun of(account: AccountName, again: Boolean): AccountAppearance {
        val nick = account.name
        kept[nick]?.takeIf { !again && clock.nowMillis() - it.at <= CACHE_TTL_MS }?.let { return it.appearance }
        val appearance = try {
            bridge.player(nick).let {
                AccountAppearance(
                    // Their own words, theirs to keep: a leader may wear the clan cape and nobody else
                    // may, and a page that could not be read as a profile proves nothing either way.
                    capePermitted = when (it.clanRole) {
                        "leader" -> Permitted.Yes
                        "member", "none" -> Permitted.No
                        else -> Permitted.Unknown
                    },
                    skinUrl = it.skin,
                    // Whatever the clan standing says: a cape set while leading a clan stays on the account
                    // after the player leaves it, and what they wear is shown.
                    capeUrl = it.cape,
                    // A page that was read and names no skin. One that could not be read says nothing of the kind.
                    bare = it.skin == null && it.clanRole != "unknown",
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Nothing known, which leaves the cape Unknown, so whatever offers it fails open.
            log.debug("How {} looks could not be read: {}", nick, e.message)
            return AccountAppearance()
        }
        kept[nick] = Kept(appearance, clock.nowMillis())
        return appearance
    }

    private companion object {
        const val CACHE_TTL_MS = 30 * 60 * 1000L
    }
}
