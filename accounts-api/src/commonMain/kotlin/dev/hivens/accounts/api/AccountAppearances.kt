package dev.hivens.accounts.api

/**
 * Whether an account may do something, where the service holding it decides and may also fail to say.
 *
 * [Unknown] is a first-class answer and not a failure, and whoever reads one fails OPEN: a thing
 * offered wrongly costs one refusal with the words already written for it, while a thing hidden
 * wrongly leaves somebody entitled to it with nothing to read and nothing to try.
 */
enum class Permitted { Yes, No, Unknown }

/**
 * What an account service says about how one of its accounts looks, asked by name and with no session
 * involved.
 *
 * [skinUrl] is where that account's skin texture is, as an address this machine may actually fetch:
 * whoever answers decides it, because the address the service itself would name can be one the machine
 * asking cannot reach.
 *
 * [capePermitted] is whether that account may wear a cape. Why it may is the service's own business and
 * stays there: one of them gates it on leading a clan, another sells it, another has no capes at all.
 * What crosses here is the answer, because that is the whole of what a wardrobe needs in order to offer
 * the thing or not.
 */
data class AccountAppearance(
    val capePermitted: Permitted = Permitted.Unknown,
    val skinUrl: String? = null,
)

/**
 * Asking an account service how one of its accounts looks.
 *
 * It belongs to the accounts rather than to whatever draws a wardrobe, because the service holding the
 * account is what answers it. What the launcher did instead was fetch a page of that service's site and
 * scan its markup for a heading, from a module whose business is drawing, with the address written into
 * it, which also meant it answered nothing at all for somebody whose provider does not route there.
 *
 * A module reads this through the services the host offers. Where no provider answers it, there is
 * nothing to ask and nothing to draw.
 */
interface AccountAppearances {
    suspend fun of(nick: String): AccountAppearance
}
