package dev.hivens.auth

/**
 * Whether an account may do something, where the service holding it decides and may also fail to say.
 *
 * [Unknown] is a first-class answer and not a failure, and whoever reads one fails OPEN: a thing
 * offered wrongly costs one refusal with the words already written for it, while a thing hidden
 * wrongly leaves somebody entitled to it with nothing to read and nothing to try.
 */
enum class Permitted { Yes, No, Unknown }

/** One account by what its service knows it under: the provider, the player's name, and the uuid where there is one. */
data class AccountName(val provider: String, val name: String, val uuid: String = "")

/** A cape an account owns at its service, [id] being the service's own word for it and [url] where its picture is. */
data class OwnedCape(val id: String, val name: String, val url: String, val worn: Boolean)

/**
 * What an account service says about how one of its accounts looks.
 *
 * [skinUrl] is where that account's skin texture is, as an address this machine may actually fetch:
 * whoever answers decides it, because the address the service itself would name can be one the machine
 * asking cannot reach. Null with [bare] is an account known to wear no skin of its own, which the game
 * shows in a default one, and null without it is nothing known.
 *
 * [capePermitted] is whether that account may wear a cape. Why it may is the service's own business and
 * stays there: one of them gates it on leading a clan, another sells it, another has no capes at all.
 * What crosses here is the answer, because that is the whole of what a wardrobe needs in order to offer
 * the thing or not.
 *
 * [capes] are the capes the service itself gave the account, which are chosen between, and null where a
 * person brings a picture of their own instead.
 *
 * [capeUrl] is where the cape that account wears now is, for a service where a person brings their own
 * picture, as an address this machine may fetch. Nothing there is an account wearing none, and null is
 * nothing known. It is apart from [capePermitted]: a service can leave a cape on an account that may no
 * longer set one, and what is worn is shown either way.
 */
data class AccountAppearance(
    val capePermitted: Permitted = Permitted.Unknown,
    val skinUrl: String? = null,
    val bare: Boolean = false,
    val capes: List<OwnedCape>? = null,
    val capeUrl: String? = null,
)

/**
 * Asking an account service how one of its accounts looks.
 *
 * It belongs to the accounts rather than to whatever draws a wardrobe, because the service holding the
 * account is what answers it. A module reads this through the services the host offers. Where no provider
 * answers it, there is nothing to ask and nothing to draw.
 */
interface AccountAppearances {
    /** How [account] looks. With [again] an answer kept from before is not taken, which is what a look just changed asks for. */
    suspend fun of(account: AccountName, again: Boolean = false): AccountAppearance
}

/** Each account asked of its own provider, by the provider's key. One that has nobody to ask answers that nothing is known. */
class AppearancesByProvider(private val providers: Map<String, AccountAppearances>) : AccountAppearances {
    override suspend fun of(account: AccountName, again: Boolean): AccountAppearance = providers[account.provider]?.of(account, again) ?: AccountAppearance()
}
