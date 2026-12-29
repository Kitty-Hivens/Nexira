package dev.hivens.accounts.provider.api

import dev.hivens.accounts.api.AccountAppearances
import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.module.api.ModuleContribution
import dev.hivens.services.LevelServices
import java.io.InputStream

// ── what a module brings ────────────────────────────────────────────────────

/**
 * A service people have accounts with, brought by the module that speaks to it. One per service.
 *
 * A jar lists it in `META-INF/services/dev.hivens.accounts.provider.api.AccountProviderContribution` and names
 * [AccountProviderApi.ID] in its manifest's `Nexira-Module-Requires`. A module compiled into the launcher lists it among
 * its contributions. The accounts module takes every one there is, and nothing else signs anybody in.
 */
interface AccountProviderContribution : ModuleContribution {
    /**
     * The id stored accounts and packs name the service by, lowercase. It never changes. An id a compiled-in module
     * brings is refused to every other, and of two modules bringing the same id the first wins.
     */
    val provider: String

    /**
     * Where it is offered among the others, the lowest first. Whose account fronts the launcher is another question: one
     * that is a licence of the game does ([AuthProvider.licensed]), and only among equals the one offered first.
     */
    val rank: Int get() = Int.MAX_VALUE

    /**
     * What answers for the service, made once for the app, or null where this build or its configuration has nothing to
     * sign in with. [services] are the app's services as the module sees them, and [kept] are the stored sessions of this
     * service's own accounts and no other's.
     */
    fun open(services: LevelServices, kept: KeptSessions): AccountProvider?
}

/** What an [AccountProviderContribution] opens. */
class AccountProvider(
    /** Signing in. Its [AuthProvider.id] is the [AccountProviderContribution.provider] it was brought under. */
    val auth: AuthProvider,
    /** How its accounts look, or null where the service does not say. */
    val appearances: AccountAppearances? = null,
    /** What puts a skin or a cape on them, or null where nothing does. */
    val skins: SkinUploader? = null,
)

/** The stored sessions of one provider's accounts. */
fun interface KeptSessions {
    /** The session of the account with this id, its uuid or its name where it has none, tokens and all, or null. */
    fun of(accountId: String): SessionData?
}

// ── signing in ──────────────────────────────────────────────────────────────

/**
 * Signing in to one service with a name and a password. One that does it another way is a [DeviceCodeAuthProvider] or a
 * [NameAuthProvider] as well, and one that renews its sessions a [RefreshableAuthProvider]. Whoever asks finds it by its
 * [id] or by what it can do, never by a class.
 */
interface AuthProvider {
    val id: String

    /** The service's own name, the same in every language. */
    val displayName: String

    val capabilities: AuthCapabilities

    /** The page a person makes an account on, or null where there is none. */
    val registerUrl: String? get() = null

    /** Whether an account here is a licence of the game: a pack that names no provider is played with one, and it fronts the launcher where the person named nobody. */
    val licensed: Boolean get() = false

    /** What the game is told an account is, its `--userType`. The default is also right for a service that stands in for Mojang's. */
    val gameUserType: String get() = SessionData.MOJANG_USER

    /** What a game played as an account of this provider is started with, asked at each launch. */
    fun gameTerms(): GameTerms = GameTerms()

    /**
     * Whether [session], stored since an earlier sign-in, still stands. Asked before an account with a password is signed in
     * anew, at the start and for a launch: one that stands is gone with, and the sign-in, which may end it and ask the
     * person for a code, is not made.
     *
     * Asks and changes nothing, answers within seconds, and says [SessionCheck.CANNOT_TELL] wherever the answer is not
     * certain, the service being out of reach among it. Never called while a game is running or starting, so it may take the
     * way a game takes.
     */
    suspend fun check(session: SessionData): SessionCheck = SessionCheck.CANNOT_TELL

    /**
     * Signs in.
     *
     * @throws TwoFactorRequiredException where the account has a second factor, which [completeTwoFactor] then answers.
     * @throws AuthException for a refusal, and for a service that was not reached.
     */
    suspend fun login(username: String, password: String): SessionData

    /**
     * Ends the sign-in [login] stopped for a code. [continuation] is what [TwoFactorRequiredException] carried, untouched.
     * Never called where [AuthCapabilities.supports2FA] is false.
     */
    suspend fun completeTwoFactor(username: String, password: String, continuation: String, code: String): SessionData =
        throw UnsupportedOperationException("$id asks for no second factor")
}

/** What [AuthProvider.check] came to. */
enum class SessionCheck {
    /** A game would join a server with it. */
    STANDS,

    /** The service has ended it or never had it. */
    IS_OVER,

    /** Nothing is known of it, so it is as good as any stored one: the account is signed in anew. */
    CANNOT_TELL,
}

/** What an [AuthProvider] can do. */
data class AuthCapabilities(
    /** Whether an account may have a second factor, see [AuthProvider.completeTwoFactor]. */
    val supports2FA: Boolean,
    /** Whether it signs in with a code entered on a page, and is a [DeviceCodeAuthProvider]. [AuthProvider.login] is then never called. */
    val supportsDeviceCode: Boolean = false,
)

/** Signs in with a code the person enters on the service's page, the OAuth 2.0 device authorization grant. */
interface DeviceCodeAuthProvider {
    /** Starts a sign-in. */
    suspend fun requestDeviceCode(): DeviceCodeChallenge

    /** Waits until the person has entered the code. Cancelling it gives the sign-in up. */
    suspend fun awaitToken(challenge: DeviceCodeChallenge): SessionData
}

/** A sign-in that waits for its code. */
data class DeviceCodeChallenge(
    /** The code the person enters at [verificationUri]. */
    val userCode: String,
    val verificationUri: String,
    /** What the provider asks after the sign-in by. Shown to nobody. */
    val deviceCode: String,
    val intervalSeconds: Int,
    val expiresInSeconds: Int,
)

/**
 * Signs in with a name alone. It proves nothing about who the person is and no service stands behind it, so its sessions
 * are [SessionData.offline]. A build may carry none, and then nobody plays under a name alone.
 */
interface NameAuthProvider : AuthProvider {
    /** The session of somebody who calls themselves [name]. Asks nobody, so it answers at once. */
    fun named(name: String): SessionData

    override suspend fun login(username: String, password: String): SessionData = named(username)
}

/** Renews a session without asking the person. The start of the launcher asks it, and a launch of a game the token would not outlast. */
interface RefreshableAuthProvider {
    /**
     * A fresh session for [refreshToken]. Where the service changes the refresh token, [rotated] is told the new one as
     * soon as it is known, before any step that can still fail: the old one may be worth nothing from then on.
     *
     * @throws AuthException with [AuthStatus.RENEWAL_REFUSED] where the person has to sign in again.
     */
    suspend fun refresh(refreshToken: String, rotated: (String) -> Unit): SessionData

    /** When the access token of [session] runs out, in milliseconds since the epoch, or null where nothing says. */
    fun expiresAt(session: SessionData): Long?
}

// ── what a sign-in ends with ────────────────────────────────────────────────

/**
 * An account that is signed in, with its secrets. Nothing serializes it: what a service answers and what is kept between
 * runs have shapes of their own.
 */
data class SessionData(
    val playerName: String = "",
    /** The player's uuid without dashes. */
    val uuid: String = "",
    /** What a game joins a server by. Blank in an [offline] session. */
    val accessToken: String = "",
    /** What the provider signs its own calls for the account with, where that is not [accessToken]. It means nothing to anybody else. */
    val uid: String = "",
    /** The password, where the provider signs in with one. Kept only where the person asked for it. */
    val cachedPassword: String? = null,
    /** What a [RefreshableAuthProvider] renews the session by. */
    val refreshToken: String? = null,
    /** Whether nobody vouched for the name. A game is then started with the uuid it derives from the name and no token. */
    val offline: Boolean = false,
    /** Whether the account has a second factor. It is then never signed in without the person, since they would be asked for a code. */
    val twoFactor: Boolean = false,
    /** [AuthProvider.gameUserType], put in as the session is opened for a game. */
    val gameUserType: String = MOJANG_USER,
) {
    /** Without the secrets, so no log line and no failure that carries a session prints them. */
    override fun toString(): String =
        "SessionData(playerName='$playerName', uuid='$uuid', accessToken=${accessToken.hidden()}, uid=${uid.hidden()}, " +
            "cachedPassword=${cachedPassword.hidden()}, refreshToken=${refreshToken.hidden()}, offline=$offline, twoFactor=$twoFactor)"

    companion object {
        /** The game's name for an account of Mojang's own service. */
        const val MOJANG_USER: String = "mojang"
    }
}

/** What a log needs of a secret: whether it is there and how long it is. */
private fun String?.hidden(): String = when {
    this == null -> "null"
    isEmpty() -> "\"\""
    else -> "<redacted:$length>"
}

/**
 * A sign-in that did not work. What the person is told goes by [status], in the launcher's words and their language.
 *
 * [message] is for the log, and stands on the screen beside [AuthStatus.OTHER] alone. It quotes no answer of the service,
 * which may hold a token.
 */
open class AuthException(
    val status: AuthStatus,
    message: String,
    /** Whether the service was not reached, so nothing was judged and trying again later is right. */
    val isNetworkError: Boolean = false,
    /** The address of the page the person puts it right on, where there is one. */
    val page: String? = null,
) : Exception(message)

/** The account has a second factor. [continuation] is the provider's own, and comes back to it with the code, see [AuthProvider.completeTwoFactor]. */
class TwoFactorRequiredException(val continuation: String?) : AuthException(AuthStatus.SECOND_FACTOR, "a second factor is asked for")

/** Why a sign-in did not work. A provider maps what its service answers onto these. */
enum class AuthStatus {
    /** The service has no account of that name. */
    UNKNOWN_LOGIN,
    WRONG_PASSWORD,

    /** The account was made and never confirmed. */
    NOT_ACTIVATED,

    /** A code is asked for, see [TwoFactorRequiredException]. */
    SECOND_FACTOR,

    /** The code was not taken, and the person is asked again. */
    WRONG_CODE,

    /** The sign-in ended before the code came, so it starts over. */
    TWO_FACTOR_EXPIRED,

    /** The person declined on the service's page. */
    DECLINED,

    /** The code to enter on the service's page ran out. */
    DEVICE_CODE_EXPIRED,

    /** The session is not renewed any more, so the person signs in again. */
    RENEWAL_REFUSED,

    /** The account does not own the game. */
    NO_GAME,

    /** The account lacks a profile the game asks for, which the person makes with the service. */
    NO_PROFILE,

    /** The service is not offered in the account's region. */
    REGION,

    /** A child's account that a guardian has not let play. */
    CHILD_ACCOUNT,

    /** Anything else, a failure of the service itself among it. */
    OTHER,
}

// ── what a game is started with ─────────────────────────────────────────────

/** What a game played as an account of a provider needs beside the session, for servers to accept it. The launch applies it whoever it is from. */
data class GameTerms(
    /** Options of the game's JVM, each a word of its own. */
    val jvmArgs: List<String> = emptyList(),
    /** Java agents the game starts with where the session has a token. */
    val agents: List<GameAgent> = emptyList(),
    /** What the game is told its launcher is called, or null for the launcher's own name. */
    val launcherName: String? = null,
)

/** A Java agent the provider's module carries: the [name] it is unpacked under, the [options] it starts with, and its jar, null where the build has none. */
class GameAgent(val name: String, val options: String, val open: () -> InputStream?)

// ── skins ───────────────────────────────────────────────────────────────────

/** Puts a skin or a cape on an account. */
interface SkinUploader {
    /**
     * Puts the PNG at [path] on the account of [session], as a cape where [cape] is set. [slim] says that a skin is drawn
     * for narrow arms: a provider sends the picture and never looks into it.
     */
    suspend fun upload(path: String, cape: Boolean, slim: Boolean, session: SessionData): SkinUploadStatus

    /** Wears the cape [id] the service gave the account, or none. */
    suspend fun chooseCape(id: String?, session: SessionData): SkinUploadStatus = SkinUploadStatus.Failed()
}
