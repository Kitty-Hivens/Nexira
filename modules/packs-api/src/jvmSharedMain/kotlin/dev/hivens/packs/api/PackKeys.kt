package dev.hivens.packs.api

import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.SettingsChange

/**
 * Every key the packs module answers: the id as a constant, for `needs` and for the
 * document, and the typed key a widget reads or fires.
 *
 * All of them live at the app level, because the packs are the app's: two windows
 * show one library. They exist only where the build carries the packs module, and a
 * widget that needs one stands misplaced anywhere else.
 *
 * Commands are fire-and-forget. What came of one is read from a source: a launch
 * from [Launches] and, in more detail, from the launch module's own key, an install
 * from [Installs], and anything else done to a pack from [Operations].
 */
object PackKeys {
    const val LIBRARY_ID: String = "packs.library"
    const val LAUNCHES_ID: String = "packs.launches"
    const val INSTALLS_ID: String = "packs.installs"
    const val UPDATES_ID: String = "packs.updates"
    const val OPERATIONS_ID: String = "packs.operations"
    const val REATTACH_PREVIEWS_ID: String = "packs.reattach.previews"
    const val WORK_ID: String = "packs.work"
    const val SIZES_ID: String = "packs.sizes"
    const val ABILITIES_ID: String = "packs.abilities"
    const val LAUNCH_TARGETS_ID: String = "packs.launch.targets"
    const val SETTINGS_ID: String = "packs.settings"
    const val FILE_ENDINGS_ID: String = "packs.file.endings"

    const val LAUNCH_PACK_ID: String = "pack.launch"
    const val LAUNCH_INTO_ID: String = "pack.launch.into"
    const val PLAY_OFFLINE_ID: String = "pack.play.offline"
    const val STOP_PACK_ID: String = "pack.stop"
    const val INSTALL_PACK_ID: String = "pack.install"
    const val CREATE_PACK_ID: String = "pack.create"
    const val IMPORT_PACK_ID: String = "pack.import"
    const val DISMISS_INSTALL_ID: String = "pack.install.dismiss"
    const val CANCEL_INSTALL_ID: String = "pack.install.cancel"
    const val UPDATE_PACK_ID: String = "pack.update"
    const val CHECK_PACK_ID: String = "pack.check"
    const val LOOK_AT_BUILDS_ID: String = "pack.builds.look"
    const val SWITCH_PACK_ID: String = "pack.switch"
    const val ROLLBACK_PACK_ID: String = "pack.rollback"
    const val REPAIR_PACK_ID: String = "pack.repair"
    const val DETACH_PACK_ID: String = "pack.detach"
    const val DISMISS_OPERATION_ID: String = "pack.operation.dismiss"
    const val MEASURE_PACK_ID: String = "pack.measure"
    const val DELETE_PACK_ID: String = "pack.delete"
    const val PREVIEW_REATTACH_ID: String = "pack.reattach.preview"
    const val FORGET_REATTACH_PREVIEW_ID: String = "pack.reattach.preview.forget"
    const val REATTACH_PACK_ID: String = "pack.reattach"
    const val OPEN_FOLDER_ID: String = "pack.folder.open"
    const val UPDATE_SETTINGS_ID: String = "packs.settings.update"

    /** Every pack installed, in the order the store keeps them. */
    val Library: SourceKey<List<PackView>> = SourceKey(LIBRARY_ID)

    /**
     * Every pack with a launch in flight and where it stands, by pack id. A launch
     * that failed stays as [PackLaunch.Failed] until that pack is launched again.
     * Moved by [LaunchPack], [LaunchInto] and [StopPack].
     */
    val Launches: SourceKey<Map<String, PackLaunch>> = SourceKey(LAUNCHES_ID)

    /**
     * Every pack being added, running or finished and not yet dismissed, by its key. Started by [InstallPack],
     * [CreatePack] and [ImportPack].
     */
    val Installs: SourceKey<Map<String, InstallView>> = SourceKey(INSTALLS_ID)

    /**
     * What the launcher last learned about a newer build of each pack, by pack id. A
     * pack it has not looked at is absent. [PackUpdateView.Pending] is an update that
     * is waiting for the player.
     */
    val Updates: SourceKey<Map<String, PackUpdateView>> = SourceKey(UPDATES_ID)

    /**
     * The last operation on each pack, by pack id, while it runs and how it ended. A pack nothing was done to this run is
     * absent, and an ended one goes with [DismissOperation]. The outcome of every command that does something to a pack.
     */
    val Operations: SourceKey<Map<String, PackOperationView>> = SourceKey(OPERATIONS_ID)

    /**
     * The latest reattach preview of each detached pack that asked for one, by pack
     * id, asked for with [PreviewReattach]. When an operation on the pack starts or
     * ends its preview is measured again, and reads as comparing while that
     * operation runs. A preview goes a while after it answered if nobody asks again.
     * A reattach is refused unless the pack still measures as the confirmed preview
     * said, so a preview older than the files can at worst be refused, never applied.
     */
    val ReattachPreviews: SourceKey<Map<String, ReattachPreviewView>> = SourceKey(REATTACH_PREVIEWS_ID)

    /** What holds each pack now, by pack id, whoever started it. A free pack is absent. */
    val Work: SourceKey<Map<String, InstanceWork>> = SourceKey(WORK_ID)

    /** What each pack takes on the disk, in bytes, by pack id. Measured when [MeasurePack] asks and after work on a pack. */
    val Sizes: SourceKey<Map<String, Long>> = SourceKey(SIZES_ID)

    /** What the sources of each pack let be done to it now, by pack id. Follows the sources as they come and go. */
    val Abilities: SourceKey<Map<String, PackAbilities>> = SourceKey(ABILITIES_ID)

    /**
     * What the game of each pack can be started into with [LaunchInto], by pack id, as the file Mojang publishes for its
     * version has it. Follows the packs. A pack whose file is not on the disk yet has a server alone, which all but the
     * oldest versions take.
     */
    val LaunchTargets: SourceKey<Map<String, LaunchTargets>> = SourceKey(LAUNCH_TARGETS_ID)

    /**
     * What the names of the files [ImportPack] takes end in, without the dot, by the formats the modules bring
     * ([PackFormatContribution]). Empty where none is brought, and then no file is worth asking for.
     */
    val FileEndings: SourceKey<List<String>> = SourceKey(FILE_ENDINGS_ID)

    /** What the person chose about packs updating by themselves. Changed through [UpdateSettings]. */
    val Settings: SourceKey<PackUpdateSettings> = SourceKey(SETTINGS_ID)

    /**
     * Starts the game of the pack with this id as the account it needs. Refused with
     * nobody signed in, and while the startup sign-in is still finding out who the
     * launcher is. A pack that is not installed fails out
     * loud. Paired with [Launches]. The game goes to [InstanceRuntime.server] where its pack has one and the account can
     * join by it, and opens in its menu otherwise.
     */
    val LaunchPack: CommandKey<String> = CommandKey(LAUNCH_PACK_ID)

    /**
     * [LaunchPack] with a place for the game to go to, whatever the pack has of its own. A version that has no way there,
     * see [LaunchTargets], opens in its menu, and so does one whose server did not let the player in: either way the
     * launch is an ordinary one.
     */
    val LaunchInto: CommandKey<LaunchIntoRequest> = CommandKey(LAUNCH_INTO_ID)

    /**
     * Starts the game of the pack with this id with no sign-in for it, as the account it needs. It plays alone this way
     * and joins no server that checks accounts, so it is not sent to the pack's own. The launch fails where nobody ever
     * signed in with the provider of that account.
     */
    val PlayOffline: CommandKey<String> = CommandKey(PLAY_OFFLINE_ID)

    /** Asks the game of the pack with this id to end. */
    val StopPack: CommandKey<String> = CommandKey(STOP_PACK_ID)

    /**
     * Installs one build of a catalogue pack, looked up in its source by
     * [InstallRequest]. Its progress is in [Installs]. A request the source cannot
     * answer installs nothing and is logged.
     */
    val InstallPack: CommandKey<InstallRequest> = CommandKey(INSTALL_PACK_ID)

    /** Makes a pack from nothing. Its progress and its outcome are in [Installs] under the key of the request. */
    val CreatePack: CommandKey<CreatePackRequest> = CommandKey(CREATE_PACK_ID)

    /**
     * Installs a pack out of a file. Its progress and its outcome are in [Installs] under the key of the request. A file
     * without a path is copied first, on the app's level, so closing the page that asked does not stop it.
     */
    val ImportPack: CommandKey<ImportPackRequest> = CommandKey(IMPORT_PACK_ID)

    /** Forgets the finished install with this key. */
    val DismissInstall: CommandKey<String> = CommandKey(DISMISS_INSTALL_ID)

    /** Stops the running install with this key and removes what it wrote. */
    val CancelInstall: CommandKey<String> = CommandKey(CANCEL_INSTALL_ID)

    /** Moves the pack with this id to its latest build. The outcome is in [Operations]. */
    val UpdatePack: CommandKey<String> = CommandKey(UPDATE_PACK_ID)

    /** Asks the source of the pack with this id for another build. What it learns is in [Updates], a failure in [Operations]. */
    val CheckPack: CommandKey<String> = CommandKey(CHECK_PACK_ID)

    /**
     * A page that shows a newer build of a pack, the pack's own or the one with its builds, is on screen or left it. While
     * one is, the build is no news to the person, so none is announced and one announced before is taken back.
     */
    val LookAtBuilds: CommandKey<BuildsLook> = CommandKey(LOOK_AT_BUILDS_ID)

    /** Moves a pack to the build asked for, forward or back. The outcome is in [Operations]. */
    val SwitchPack: CommandKey<SwitchRequest> = CommandKey(SWITCH_PACK_ID)

    /** Puts a pack back as a snapshot has it. The pack stops following the latest build. The outcome is in [Operations]. */
    val RollbackPack: CommandKey<RollbackRequest> = CommandKey(ROLLBACK_PACK_ID)

    /** Measures the files of the pack with this id against its build and puts right what does not match. The outcome is in [Operations]. */
    val RepairPack: CommandKey<String> = CommandKey(REPAIR_PACK_ID)

    /** Makes the pack with this id the player's own: it keeps its files and leaves its source. The outcome is in [Operations]. */
    val DetachPack: CommandKey<String> = CommandKey(DETACH_PACK_ID)

    /** Forgets the ended operation on the pack with this id. One still running stays. */
    val DismissOperation: CommandKey<String> = CommandKey(DISMISS_OPERATION_ID)

    /** Measures what the pack with this id takes on the disk, unless [Sizes] has a fresh answer. */
    val MeasurePack: CommandKey<String> = CommandKey(MEASURE_PACK_ID)

    /**
     * Deletes the pack with this id and its files. Refused while its game runs or
     * other work holds it. The outcome is in [Operations].
     */
    val DeletePack: CommandKey<String> = CommandKey(DELETE_PACK_ID)

    /**
     * Measures the detached pack with this id against its source's build: what a
     * reattach would remove and bring back. The answer lands in [ReattachPreviews].
     */
    val PreviewReattach: CommandKey<String> = CommandKey(PREVIEW_REATTACH_ID)

    /**
     * Drops the reattach preview of the pack with this id, stopping one still being
     * measured and letting go of what it kept for the reattach. For whoever asked for
     * it with [PreviewReattach] and no longer shows it.
     */
    val ForgetReattachPreview: CommandKey<String> = CommandKey(FORGET_REATTACH_PREVIEW_ID)

    /**
     * Puts a detached pack back on the source it was detached from and moves it to
     * the source's build the way an update does. Carries the confirmation of the
     * preview the player was shown, from [ReattachPreviews], and is refused,
     * touching nothing, when the pack no longer measures as that preview said.
     * Does nothing for a pack that was never detached, and is refused while its
     * game runs or other work holds it. The outcome is in [Operations].
     *
     * What the confirmation proves is that a preview was measured and that the pack
     * still measures the same, not that a person read it. A widget could hand on a
     * preview it never showed. That is accepted: the launcher's own surfaces show
     * the list before they ask, and a widget is the player's own choice to install.
     */
    val ReattachPack: CommandKey<ReattachRequest> = CommandKey(REATTACH_PACK_ID)

    /** Opens the folder of the pack with this id in the system's file manager. Does nothing for a pack not installed. */
    val OpenFolder: CommandKey<String> = CommandKey(OPEN_FOLDER_ID)

    /** Changes [Settings]: `update { it.copy(auto = false) }`. The next pass reads the change. */
    val UpdateSettings: CommandKey<SettingsChange<PackUpdateSettings>> = CommandKey(UPDATE_SETTINGS_ID)
}

/** Whether a page that shows a newer build of the pack [packId] is on screen, see [PackKeys.LookAtBuilds]. */
data class BuildsLook(val packId: String, val looking: Boolean)
