package dev.hivens.worlds.nx

import androidx.compose.runtime.Composable
import dev.hivens.i18n.api.strings
import dev.hivens.packs.api.InstanceWork
import dev.hivens.packs.api.LaunchIntoRequest
import dev.hivens.packs.api.LaunchTarget
import dev.hivens.packs.api.LaunchTargets
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackLaunch
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.nx.PlayMark
import dev.hivens.worlds.api.Server
import dev.hivens.worlds.api.World

/** What a press on a tile of a pack comes to, with the [mark] that stands on it then and the word for it, [label]. */
internal enum class Press(val mark: PlayMark, val label: String) {
    Starts(PlayMark.Ready, "worldsPlay"),
    OnItsWay(PlayMark.Waiting, "worldsStarting"),
    Runs(PlayMark.Running, "worldsRunning"),
    Closes(PlayMark.Waiting, "worldsClosing"),

    /** The launcher runs one game at a time, and another pack's is up or on its way. */
    OtherGame(PlayMark.Off, "worldsOtherRunning"),

    /** Work on the files of the pack is under way. */
    Work(PlayMark.Off, "worldsBusy"),
}

/** What a press on a tile of the pack [packId] comes to, as the [launches] and the [work] on the packs stand. */
internal fun pressOn(packId: String, launches: Map<String, PackLaunch>, work: Map<String, InstanceWork>): Press = when (launches[packId]) {
    PackLaunch.Preparing, is PackLaunch.Downloading -> Press.OnItsWay
    PackLaunch.Running -> Press.Runs
    PackLaunch.Stopping -> Press.Closes
    PackLaunch.Failed, null -> when {
        launches.any { (id, launch) -> id != packId && launch != PackLaunch.Failed } -> Press.OtherGame
        packId in work -> Press.Work
        else -> Press.Starts
    }
}

/** How the tiles of a pack start its game: into which places its version can be, what a press comes to now, and the start. */
internal class PackPlay(private val into: LaunchTargets, val press: Press, private val start: (LaunchTarget) -> Unit) {
    /** What a press on the tile of [world] does, null where the tile starts nothing. The game does not open a damaged one. */
    fun into(world: World): (() -> Unit)? = LaunchTarget.World(world.folder).takeIf { into.world && world.readable }?.let { { start(it) } }

    /** The same for [server]. */
    fun into(server: Server): (() -> Unit)? = LaunchTarget.Server(server.address).takeIf { into.server && server.address.isNotBlank() }?.let { { start(it) } }
}

/** How the tiles of the pack [packId] start its game, null in a build where nothing starts games. */
@Composable
internal fun rememberPackPlay(packId: String): PackPlay? {
    val launch = rememberScopedCommand(PackKeys.LaunchInto)
    val into = rememberScopedSource(PackKeys.LaunchTargets).valueOrNull()?.get(packId)
    val launches = rememberScopedSource(PackKeys.Launches).valueOrNull().orEmpty()
    val work = rememberScopedSource(PackKeys.Work).valueOrNull().orEmpty()
    if (launch == null || into == null) return null
    return PackPlay(into, pressOn(packId, launches, work)) { launch(LaunchIntoRequest(packId, it)) }
}

/** The word for [press] in the interface's language. */
@Composable
internal fun wordFor(press: Press): String = strings(WorldsNxModule.ID).text(press.label)
