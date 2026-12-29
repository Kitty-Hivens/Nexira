package dev.hivens.auth.smartycraft

import dev.hivens.manifest.FileManifest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * What the bridge answers, in the shapes it answers them in. One file, because these are one
 * contract: a change to the surface is a change here and nowhere else in the launcher.
 *
 * None of SmartyCraft's own wire format appears below. There is no status string to switch on, no
 * uid, no signature and no launcher hash: the bridge performs all of that and answers what happened.
 * The launcher reads these and knows nothing about how they were obtained.
 */
@Serializable
internal data class SignInAnswer(
    /** `signed-in`, `needs-code` or `refused`. Read through [state], which names the unknown. */
    @SerialName("state") val stateName: String,
    val session: BridgeSession? = null,
    /** Opaque, ours, short-lived. Carried back on the code call and meaningless upstream. */
    val continuation: String? = null,
    /** With `refused`: `login`, `password`, `not-activated`, `virtual`, `server` or `code`. */
    val reason: String? = null,
) {
    val state: SignInState get() = SignInState.of(stateName)
}

/** The three answers a sign-in has, and the fourth that says the bridge answered something new. */
internal enum class SignInState {
    SignedIn,
    NeedsCode,
    Refused,

    /** A state this launcher does not know. Treated as a refusal it cannot explain. */
    Unknown;

    companion object {
        fun of(name: String): SignInState = when (name) {
            "signed-in" -> SignedIn
            "needs-code" -> NeedsCode
            "refused" -> Refused
            else -> Unknown
        }
    }
}

/** Whether a session still stands: `stands`, or `over` for one that was ended or never was. */
@Serializable
internal data class CheckAnswer(@SerialName("state") val stateName: String)

/**
 * A signed-in account, as the launcher needs it. [token] is what the game is handed as its access
 * token, already derived: the salt, the AES session and the digest chain that produce it are the
 * bridge's business and no longer the launcher's.
 */
@Serializable
internal data class BridgeSession(
    val playerName: String,
    val uuid: String,
    val token: String,
    /**
     * What a later call that acts on this account carries, an upload among them. Opaque, the
     * bridge's own, and meaningless anywhere else. It exists so the bridge holds no table of
     * who is signed in: what it needs to act upstream comes back to it from whoever asks.
     */
    val ticket: String,
    val hd: Boolean = false,
    val money: Int = 0,
    val clan: String? = null,
    val cape: String? = null,
    val skinChangedAt: Long = 0,
    val capeChangedAt: Long? = null,
    /** The account's files, which an install reads. The one shape both ends already agreed on. */
    val files: FileManifest? = null,
)

/** A page of the news, as the bridge reads it off whichever of their two sources answers. */
@Serializable
internal data class NewsPageAnswer(
    val entries: List<BridgeNews> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    /** True when these are what could still be answered after the archive could not be read. */
    val fallback: Boolean = false,
)

/**
 * Where a player stands, and where their skin and cape are, with no session involved. [cape] is an
 * address and not a promise that a picture is there, and a bridge from before it answers none.
 */
@Serializable
internal data class PlayerAnswer(
    val clanRole: String = "unknown",
    val skin: String? = null,
    val cape: String? = null,
)

/**
 * One entry of the dashboard's news, which is the only part of that dashboard anything reads: the
 * server list it also carries was read by nothing in the launcher at all.
 *
 * The pictures arrive as addresses rather than as a basename to build one from. Upstream publishes a
 * basename and leaves the extension off about half the time, and which of the two sizes to fetch is
 * the surface's call, so both come resolved and the launcher guesses at neither.
 */
@Serializable
internal data class BridgeNews(
    val id: Int = 0,
    val title: String = "",
    /** Unix seconds, or 0 where upstream sent nothing usable, which reads as no date. */
    val postedAt: Long = 0,
    val image: String? = null,
    val thumbnail: String? = null,
)

/** How an upload ended. `accepted`, or a refusal whose reason is a word and not a sentence. */
@Serializable
internal data class UploadAnswer(
    @SerialName("state") val stateName: String,
    val reason: String? = null,
) {
    val accepted: Boolean get() = stateName == "accepted"
}

/**
 * What the bridge answers when SmartyCraft said something it could not read: `503` and this.
 * [detail] names the call and never a body, because a body carries somebody's own data.
 *
 * It is a shape of its own rather than a refusal reason, because it is not about the account: the
 * person did nothing wrong and nothing they type will help.
 */
@Serializable
internal data class UpstreamUnreadable(
    @SerialName("state") val stateName: String,
    val detail: String? = null,
)
