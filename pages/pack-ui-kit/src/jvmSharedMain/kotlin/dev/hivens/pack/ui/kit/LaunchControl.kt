package dev.hivens.pack.ui.kit

import dev.hivens.packs.api.InstanceFolders
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SessionState
import dev.hivens.launch.LaunchBlock
import dev.hivens.launch.LaunchControlMode
import dev.hivens.launch.LaunchState
import dev.hivens.launch.PrepareStage
import dev.hivens.launch.launchBlockFor
import dev.hivens.i18n.api.Strings
import dev.hivens.packs.api.InstanceWork
import dev.hivens.packs.api.OperationStatus
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackLaunch
import dev.hivens.packs.api.PackView
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.profile.page.api.ProfilePage
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.PlayTone
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import java.nio.file.Files
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * What one pack's launch control shows and does right now.
 *
 * Every surface that offers Play reads this rather than deciding for itself. They
 * used to decide for themselves, and each drifted in its own direction: the pack
 * page went grey without a word when nobody was signed in, the home tile said
 * "can't play yet" for every reason at once, and none of them knew that an update
 * was rewriting the files underneath.
 *
 * [label] and [icon] are the control's own words for the state. A surface with a
 * label of its own (a widget prop, a shorter home wording) passes it in, and it is
 * used only for the plain Play state, since every other state is a fact the
 * surface has no business renaming.
 */
@Immutable
data class LaunchControl(
    val mode: LaunchControlMode,
    /** Why Play is not offered, when it is not. Null in every other state. */
    val block: LaunchBlock?,
    val label: String,
    val icon: IconKey,
    /**
     * How the control is drawn: offering its verb, waiting on something in progress,
     * or refusing. A block the player can act on, signing in, offers a verb.
     */
    val tone: PlayTone,
    /** The share of the work being waited on, or null when its size is not known. */
    val progress: Float?,
    val onClick: () -> Unit,
) {
    /** Whether a press does anything. */
    val actionable: Boolean get() = tone == PlayTone.Ready
}

/**
 * What [pack]'s launch control shows and does now, as [appState] has the launcher
 * signed in. Play and Stop fire the packs module's commands, so a control drawn where
 * that module is not brought in offers a press that does nothing.
 *
 * A null [appState] is a launcher with no accounts module, where nobody is ever
 * signed in. Play is then refused, with no sign-in to send the person to. With the
 * accounts there and nobody signed in it runs as the offline name, where one is kept
 * and a provider of the build plays under a name.
 */
@Composable
fun rememberLaunchControl(
    pack: PackView,
    appState: SessionState?,
    playLabel: String? = null,
): LaunchControl = rememberLaunchControl(pack.id, pack.folder, appState, playLabel)

/**
 * The launch control of the pack [packId], whose folder under the instances folder is
 * [folder], for a surface that holds the pack's record rather than the packs module's
 * view of it, the pack page.
 */
@Composable
fun rememberLaunchControl(
    packId: String,
    folder: String,
    appState: SessionState?,
    playLabel: String? = null,
): LaunchControl {
    val session = (appState as? SessionState.SignedIn)?.session
    val s = strings(PackUiKitModule.ID)
    val kit = packKit()
    val controller = kit.controller
    val settingsService = kit.settings
    val show = rememberScopedCommand(PagesKeys.Show)
    val accounts = rememberScopedCommand(AccountKeys.ShowAccounts)
    val paths = kit.paths
    val contentUpdater = kit.contentUpdater
    // Play and Stop are the pack commands, so a press does here what it does from
    // any other widget: Play runs as the composition's session, or offline.
    val launchPack = rememberScopedCommand(PackKeys.LaunchPack)
    val stopPack = rememberScopedCommand(PackKeys.StopPack)

    // Where this pack's launch stands, as the packs module tells it: none where nothing is in flight.
    val indication = rememberScopedSource(PackKeys.Launches).valueOrNull()?.get(packId)
    val work = rememberScopedSource(PackKeys.Work).valueOrNull()?.get(packId)
    // Collapsed to the one question asked of it: Downloading republishes per
    // progress callback, and no control here repaints at frame rate for another
    // pack's download.
    val launcherIdle by remember(controller) {
        controller.state
            .map { it is LaunchState.Idle || it is LaunchState.Error }
            .distinctUntilChanged()
    }.collectAsState(initial = true)

    // A sign-in waits for the person or for a slow provider, so a launch that stands at one can be stopped. Offered only
    // once it has lasted, or the second press of a double click would stop a launch that was about to go on.
    val atSignIn by remember(controller) {
        controller.state
            .map { (it as? LaunchState.Prepare)?.stage == PrepareStage.AUTH }
            .distinctUntilChanged()
    }.collectAsState(initial = false)
    val heldAtSignIn by produceState(false, atSignIn) {
        value = false
        if (atSignIn) {
            delay(SIGN_IN_TAKES)
            value = true
        }
    }

    // Only consulted while signed out: the name an offline launch would run as, where a provider plays under one.
    val byName = rememberScopedSource(AccountKeys.Providers).valueOrNull().orEmpty().any { it.kind == ProviderView.OFFLINE }
    val offlineName by produceState<String?>(null, session == null, byName) {
        if (session == null && byName) value = withContext(Dispatchers.IO) { settingsService.getSettings().offlinePlayerName }
    }
    // Re-asked when the record changes and when work on it ends, which are the two
    // moments the folder can have appeared or gone.
    val present by produceState(true, folder, work) {
        value = withContext(Dispatchers.IO) {
            Files.isDirectory(InstanceFolders.of(paths.dataDir, folder))
        }
    }

    val operation = rememberScopedSource(PackKeys.Operations).valueOrNull()?.get(packId)
    val contentRuns by contentUpdater.runs.collectAsState()

    val mode = indication.controlMode(heldAtSignIn)
    val block = if (mode != LaunchControlMode.Play) {
        null
    } else {
        launchBlockFor(
            hasIdentity = session != null || !offlineName.isNullOrBlank(),
            work = work,
            instancePresent = present,
            otherLaunchActive = !launcherIdle,
            identityResolving = appState is SessionState.Resolving,
        )
    }

    val launch: () -> Unit = { launchPack?.invoke(packId) }

    // The share of whatever the control is waiting on, where its source counts. An
    // update or repair started from the pack reports files done; a content batch
    // reports its own; the auto-updater and crash recovery report nothing, and draw
    // as work of unknown size.
    val workProgress: Float? = when (work) {
        InstanceWork.Update, InstanceWork.Repair ->
            (operation?.status as? OperationStatus.Running)
                ?.takeIf { it.total > 0 }?.let { it.done.toFloat() / it.total }
        InstanceWork.ContentUpdate ->
            contentRuns[contentUpdater.keyOf(InstanceFolders.of(paths.dataDir, folder))]
                ?.takeIf { it.total > 0 }?.let { it.done.toFloat() / it.total }
        else -> null
    }

    return when {
        mode == LaunchControlMode.Stop -> LaunchControl(
            mode, null, s.text(if (indication == PackLaunch.Running) "packPlayExit" else "packPlayCancel"), NxIcon.Stop, PlayTone.Ready, null, onClick = { stopPack?.invoke(packId) },
        )
        mode == LaunchControlMode.Wait -> LaunchControl(
            mode, null,
            if (indication == PackLaunch.Stopping) s.text("launchStopping") else s.text("packPlayWait"),
            if (indication == PackLaunch.Stopping) NxIcon.Stop else NxIcon.PlayArrow,
            PlayTone.Waiting,
            progress = (indication as? PackLaunch.Downloading)?.progress,
            onClick = {},
        )
        block != null -> LaunchControl(
            mode = mode,
            block = block,
            label = block.label(s),
            icon = block.icon(),
            tone = when (block) {
                // Signing in is the way out, where there is a way to sign in.
                LaunchBlock.NoIdentity -> if (appState == null) PlayTone.Unavailable else PlayTone.Ready
                is LaunchBlock.Busy, LaunchBlock.ResolvingIdentity -> PlayTone.Waiting
                LaunchBlock.Missing -> PlayTone.Problem
                LaunchBlock.OtherGameRunning -> PlayTone.Unavailable
            },
            progress = if (block is LaunchBlock.Busy) workProgress else null,
            onClick = if (block == LaunchBlock.NoIdentity && appState != null) {
                { if (accounts != null) accounts(Unit) else show?.invoke(Show(ProfilePage.Screen)) }
            } else {
                {}
            },
        )
        else -> LaunchControl(
            mode = mode,
            block = null,
            label = if (session == null) s.text("loginPlayOffline") else playLabel ?: s.text("packDetailPlay"),
            icon = NxIcon.PlayArrow,
            tone = PlayTone.Ready,
            progress = null,
            onClick = launch,
        )
    }
}

private fun LaunchBlock.label(s: Strings): String = when (this) {
    is LaunchBlock.Busy -> work.label(s)
    LaunchBlock.Missing -> s.text("launchBlockMissing")
    LaunchBlock.OtherGameRunning -> s.text("launchBlockOtherRunning")
    LaunchBlock.ResolvingIdentity -> s.text("launchBlockSigningIn")
    LaunchBlock.NoIdentity -> s.text("packDetailPlayLoginRequired")
}

/**
 * What the work in progress on a pack is called, wherever it is the reason for waiting, in the words of [s], which
 * carry the keys this reads.
 */
fun InstanceWork.label(s: Strings): String = when (this) {
    InstanceWork.Update -> s.text("launchBlockUpdating")
    InstanceWork.Repair -> s.text("launchBlockRepairing")
    InstanceWork.Recovery -> s.text("launchBlockRecovering")
    InstanceWork.ContentUpdate -> s.text("launchBlockUpdatingContent")
    InstanceWork.ContentInstall -> s.text("launchBlockInstallingContent")
    InstanceWork.Delete -> s.text("launchBlockDeleting")
}

private fun LaunchBlock.icon(): IconKey = when (this) {
    is LaunchBlock.Busy -> when (work) {
        InstanceWork.Update -> NxIcon.Update
        InstanceWork.Repair -> NxIcon.Build
        InstanceWork.Recovery -> NxIcon.History
        InstanceWork.ContentUpdate -> NxIcon.Sync
        InstanceWork.ContentInstall -> NxIcon.Download
        InstanceWork.Delete -> NxIcon.Delete
    }
    LaunchBlock.Missing -> NxIcon.Warning
    LaunchBlock.OtherGameRunning -> NxIcon.HourglassEmpty
    LaunchBlock.ResolvingIdentity, LaunchBlock.NoIdentity -> NxIcon.Person
}

/** How long a sign-in is waited for before the launch that stands at it can be stopped. */
private val SIGN_IN_TAKES = 1.seconds

/**
 * A pack's launch read as the same control mode the whole app uses: null, nothing in flight, and a failed launch are a
 * plain Play, one on its way or ending is waited on, and a running game is stopped, as is a launch [heldAtSignIn].
 */
internal fun PackLaunch?.controlMode(heldAtSignIn: Boolean): LaunchControlMode = when (this) {
    null, PackLaunch.Failed -> LaunchControlMode.Play
    PackLaunch.Preparing -> if (heldAtSignIn) LaunchControlMode.Stop else LaunchControlMode.Wait
    PackLaunch.Stopping, is PackLaunch.Downloading -> LaunchControlMode.Wait
    PackLaunch.Running -> LaunchControlMode.Stop
}
