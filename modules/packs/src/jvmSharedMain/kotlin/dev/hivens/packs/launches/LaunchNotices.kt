package dev.hivens.packs.launches

import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.sessions.api.SignInFailure
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.i18n.api.Strings
import dev.hivens.launch.LaunchError
import dev.hivens.launch.LaunchLogEvent
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NoticeCall
import dev.hivens.notices.api.NotifAction
import dev.hivens.notices.api.Notices
import dev.hivens.notices.api.Severity
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackKeys
import dev.hivens.profile.page.api.ProfilePage
import java.util.concurrent.ConcurrentHashMap

/**
 * What is said of a launch: that the game runs, ended or failed, what the launch went ahead without, and that a pack is
 * not installed. Nothing is said until [postOn] hands over a board.
 */
internal class LaunchNotices(
    private val iconOf: (PackInstance) -> String?,
    /** The module's own strings, asked for at each notice, so it is in the language of that moment. */
    private val strings: () -> Strings,
    /** How a loader writes its name, by the id a refusal carries. */
    private val loaderName: (String) -> String,
) {
    @Volatile private var board: Notices? = null

    private val missing = ConcurrentHashMap.newKeySet<String>()

    /** The notices that say how the last launch of a pack went ahead, by their source key. */
    private val ofLastLaunch = ConcurrentHashMap.newKeySet<String>()

    fun postOn(board: Notices) {
        this.board = board
    }

    /** A launch of [pack] was taken: what the one before went ahead without is no longer so. */
    fun began(pack: PackInstance) {
        for (key in listOf(contentOf(pack), sessionOf(pack))) if (ofLastLaunch.remove(key)) board?.dismiss(key)
    }

    fun running(pack: PackInstance) = pack.say(launchOf(pack), Severity.Success, Kind.OneShot, strings().text("notifPackRunning", pack.displayName))

    fun ended(pack: PackInstance) = pack.say(launchOf(pack), Severity.Success, Kind.OneShot, strings().text("notifPackSessionEnded", pack.displayName))

    fun failed(pack: PackInstance, reason: LaunchError) {
        val s = strings()
        val actions = buildList {
            if (reason is LaunchError.MissingAuthProvider) add(s.signIn(reason.providerKey))
            add(NotifAction(s.text("notifActionShowConsole"), NoticeCall(ConsoleKeys.Show.id)))
            if (reason is LaunchError.MissingAuthProvider && reason.signedInBefore) add(NotifAction(s.text("notifActionPlayOffline"), NoticeCall(PackKeys.PLAY_OFFLINE_ID, pack.id)))
        }
        pack.say(launchOf(pack), Severity.Critical, Kind.Sticky, s.text("notifPackFailed", pack.displayName), s.reasonOf(reason), actions)
    }

    /**
     * What the launch went ahead without. Each stays until it is read, since the game takes the focus as it is posted, and
     * apart from how the launch ended, or whichever landed last would speak for both.
     */
    fun warned(pack: PackInstance, event: LaunchLogEvent) {
        val s = strings()
        when (event) {
            is LaunchLogEvent.ForeignContentRemoved -> {
                ofLastLaunch -= contentOf(pack)
                pack.say(contentOf(pack), Severity.Warn, Kind.Sticky, s.text("notifForeignContentRemovedTitle", event.paths.size), event.paths.joinToString(", "))
            }
            is LaunchLogEvent.InstanceUnverified -> {
                ofLastLaunch += contentOf(pack)
                pack.say(contentOf(pack), Severity.Critical, Kind.Sticky, s.text("notifInstanceUnverifiedTitle"), s.text("notifInstanceUnverifiedBody"))
            }
            is LaunchLogEvent.AuthFailed -> {
                // The game starts with no token whatever the cause. A refusal lasts until the person signs in again,
                // and an unreached server only until it answers.
                val (severity, body) = when (event.cause) {
                    SignInFailure.Rejected -> Severity.Critical to "notifSessionStaleRejected"
                    SignInFailure.Unreachable -> Severity.Warn to "notifSessionStaleUnreachable"
                    SignInFailure.Unknown -> Severity.Warn to "notifSessionStaleUnknown"
                }
                ofLastLaunch += sessionOf(pack)
                pack.say(sessionOf(pack), severity, Kind.Sticky, s.text("notifSessionStaleTitle"), s.text(body))
            }
            else -> Unit
        }
    }

    /** [pack], which is played with [provider], was asked for with nobody signed in. Null is one that is not known. */
    fun nobody(pack: PackInstance, provider: ProviderView?) {
        val s = strings()
        val reason = provider?.let { s.text("notifReasonMissingAuthProvider", it.name, it.licensed) } ?: s.text("notifReasonNobody")
        pack.say(launchOf(pack), Severity.Warn, Kind.Sticky, s.text("notifPackFailed", pack.displayName), reason, listOf(s.signIn(provider?.key)))
    }

    /** Leads to the sign-in with [provider], or to the accounts. The part of the window that draws them shows both, and a layout may have none. */
    private fun Strings.signIn(provider: String?): NotifAction {
        val accounts = NoticeCall(AccountKeys.SHOW_ACCOUNTS_ID, otherwise = NoticeCall(ProfilePage.OPEN_ID))
        return NotifAction(text("notifActionSignIn"), provider?.let { NoticeCall(AccountKeys.SHOW_SIGN_IN_ID, it, otherwise = accounts) } ?: accounts)
    }

    /** The pack [packId] was asked for and is not installed. Said at each press, since the last may be put away by then. */
    fun missing(packId: String) {
        val s = strings()
        missing += packId
        val _ = board?.push(
            sourceKey = missingOf(packId),
            sender = s.text("packs.name"),
            iconUrl = null,
            severity = Severity.Critical,
            kind = Kind.Sticky,
            title = s.text("notifLaunchNotInstalledTitle"),
            body = s.text("notifReasonNotInstalled"),
        )
    }

    /** Takes back that [packId] is not installed. */
    fun found(packId: String) {
        if (missing.remove(packId)) board?.dismiss(missingOf(packId))
    }

    private fun PackInstance.say(sourceKey: String, severity: Severity, kind: Kind, title: String, body: String? = null, actions: List<NotifAction> = emptyList()) {
        val _ = board?.push(
            sourceKey = sourceKey,
            sender = displayName,
            iconUrl = iconOf(this),
            severity = severity,
            kind = kind,
            title = title,
            body = body,
            actions = actions,
        )
    }

    private fun launchOf(pack: PackInstance): String = "pack:${pack.id}:launch"

    private fun contentOf(pack: PackInstance): String = "content:${pack.id}"

    private fun sessionOf(pack: PackInstance): String = "auth:${pack.id}"

    private fun missingOf(packId: String): String = "pack:$packId:missing"

    private fun Strings.reasonOf(reason: LaunchError): String = when (reason) {
        is LaunchError.ExitCode -> text("notifReasonExitCode", reason.code)
        is LaunchError.Internal -> reason.message.ifBlank { null }?.let { text("notifReasonInternalDetail", it) } ?: text("notifReasonInternal")
        is LaunchError.MissingAuthProvider -> text("notifReasonMissingAuthProvider", reason.providerName, reason.licence)
        is LaunchError.NoSuchProvider -> reason.provider?.let { text("notifReasonNoSuchProvider", it) } ?: text("notifReasonNoLicenceProvider")
        is LaunchError.InstanceBusy -> text("notifReasonInstanceBusy")
        LaunchError.ContentChangedDuringLaunch -> text("stateContentChanged")
        LaunchError.OfflineNoClient -> text("notifReasonOfflineNoClient")
        is LaunchError.NoNatives ->
            if (reason.loaders.isEmpty()) text("notifReasonNoNativesNoLoader") else text("notifReasonNoNatives", reason.loaders.joinToString(", ", transform = loaderName))
        LaunchError.NoWindow -> text("notifReasonNoWindow")
    }
}
