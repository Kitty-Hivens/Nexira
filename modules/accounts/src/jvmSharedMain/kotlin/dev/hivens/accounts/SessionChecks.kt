package dev.hivens.accounts

import dev.hivens.accounts.provider.api.AuthProvider
import dev.hivens.accounts.provider.api.SessionCheck
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.launch.api.LaunchView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import org.slf4j.LoggerFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Whether an account goes on with the session it has or is signed in anew, for the start of the launcher and for a launch.
 *
 * The provider is asked ([AuthProvider.check]), and never while a game is up or on its way: a service may tell by a join,
 * and one that lands between the game's own join and its server's question has the server refuse the player. The session is
 * then gone with unasked, since a sign-in would end the one the game is played with. The launch does not say whose game it
 * is, so any game counts.
 */
class SessionChecks(
    /** How long an answer is waited for, since the person is waiting too. */
    private val patience: Duration = 10.seconds,
    /** What the launch is doing, null where the build has none. */
    private val launch: () -> LaunchView? = { null },
) {
    /**
     * Held while an account is signed in without the person. The start of the launcher goes on trying while a launch may
     * be made, and of two sign-ins of one account the second retires what the first got.
     */
    val turn = Mutex()

    /** Whether [session] of an account of [auth] is gone with. [launching] says that the launch under way is the one asking. */
    suspend fun goesOn(auth: AuthProvider, session: SessionData, launching: Boolean): Boolean = check(auth, session, launching) == SessionCheck.STANDS

    /** What is known of [session], which stands where it is not to be asked about. */
    suspend fun check(auth: AuthProvider, session: SessionData, launching: Boolean): SessionCheck {
        if (session.accessToken.isBlank() || session.playerName.isBlank()) return SessionCheck.IS_OVER
        val playing = try {
            launch().playing(launching)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Whether a game is running could not be had, so {} is not asked about its session", auth.id, e)
            return SessionCheck.IS_OVER
        }
        return if (playing) SessionCheck.STANDS else standing(auth, session)
    }

    private fun LaunchView?.playing(launching: Boolean): Boolean = when (this) {
        LaunchView.Running, LaunchView.Stopping -> true
        is LaunchView.Preparing, is LaunchView.Downloading -> !launching
        LaunchView.Idle, is LaunchView.Failed, null -> false
    }

    /** What [auth] answers. The kind of a failure is logged and never its text, which may quote the answer. */
    private suspend fun standing(auth: AuthProvider, session: SessionData): SessionCheck = try {
        withTimeoutOrNull(patience) { auth.check(session) } ?: SessionCheck.CANNOT_TELL
    } catch (_: TimeoutCancellationException) {
        // A wait of the provider's own that ran out, which would otherwise pass for the launch being stopped.
        currentCoroutineContext().ensureActive()
        SessionCheck.CANNOT_TELL
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.info("{} could not be asked about its session: {}", auth.id, e.javaClass.simpleName)
        SessionCheck.CANNOT_TELL
    }

    private companion object {
        val log = LoggerFactory.getLogger(SessionChecks::class.java)
    }
}
