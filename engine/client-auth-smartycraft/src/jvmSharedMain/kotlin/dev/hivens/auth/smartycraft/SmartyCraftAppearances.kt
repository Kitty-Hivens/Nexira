package dev.hivens.auth.smartycraft

import dev.hivens.auth.AccountAppearance
import dev.hivens.auth.AccountAppearances
import dev.hivens.auth.AccountName
import dev.hivens.auth.Permitted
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
 * which is not a thing that happens while a wardrobe is open.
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
            // Unknown rather than a refusal, so whatever offers the cape fails open on it.
            //
            // The texture still gets an address, and it is the site's own. This service being
            // unreachable while SmartyCraft is up is the one failure the two paths do not share, and
            // without this the skin would vanish from the wardrobe of somebody who could have fetched
            // it directly all along. For a player who cannot reach the site either, it fails exactly
            // as it did before any of this existed.
            log.debug("How {} looks could not be read: {}", nick, e.message)
            AccountAppearance(
                skinUrl = "${SmartyCraftSite.BASE}/skins/${nick.encodedForPath()}.png",
                capeUrl = "${SmartyCraftSite.BASE}/cloaks/${nick.encodedForPath()}.png",
            )
        }
        kept[nick] = Kept(appearance, clock.nowMillis())
        return appearance
    }

    /** A name in a path, escaped rather than pasted in raw. */
    private fun String.encodedForPath(): String = buildString {
        for (byte in this@encodedForPath.toByteArray(Charsets.UTF_8)) {
            val char = byte.toInt().toChar()
            if (char.isLetterOrDigit() && char.code < 128 || char in "-_.~") append(char)
            else append('%').append("%02X".format(byte))
        }
    }

    private companion object {
        const val CACHE_TTL_MS = 30 * 60 * 1000L
    }
}
