package dev.hivens.worlds.nx

import dev.hivens.packs.api.InstanceWork
import dev.hivens.packs.api.LaunchTarget
import dev.hivens.packs.api.LaunchTargets
import dev.hivens.packs.api.PackLaunch
import dev.hivens.worlds.api.Server
import dev.hivens.worlds.api.World
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** What a press on a tile comes to, and which tiles start anything. */
class PackPlayTest {

    @Test
    fun `a tile starts its pack while nothing is in the way, and otherwise names what is`() {
        fun press(launch: PackLaunch?, other: PackLaunch? = null, work: InstanceWork? = null) =
            pressOn("a", listOfNotNull(launch?.let { "a" to it }, other?.let { "b" to it }).toMap(), listOfNotNull(work?.let { "a" to it }).toMap())

        assertEquals(Press.Starts, press(null))
        assertEquals(Press.Starts, press(PackLaunch.Failed, other = PackLaunch.Failed), "a launch that failed is over")
        assertEquals(Press.OnItsWay, press(PackLaunch.Preparing))
        assertEquals(Press.OnItsWay, press(PackLaunch.Downloading(0.4f)))
        assertEquals(Press.Runs, press(PackLaunch.Running))
        assertEquals(Press.Closes, press(PackLaunch.Stopping))
        assertEquals(Press.OtherGame, press(null, other = PackLaunch.Running))
        assertEquals(Press.Work, press(null, work = InstanceWork.Update))
        assertEquals(Press.Starts, pressOn("a", emptyMap(), mapOf("b" to InstanceWork.Update)), "work on another pack is no matter")
    }

    @Test
    fun `a tile starts into its own place, and one the version has no way to starts nothing`() {
        val asked = mutableListOf<LaunchTarget>()
        fun play(into: LaunchTargets) = PackPlay(into, Press.Starts, asked::add)
        val world = World("New World (1)", "Base")
        val server = Server("Mine", "play.example.org:25570")

        assertNotNull(play(LaunchTargets(server = true, world = true)).into(world))()
        assertNotNull(play(LaunchTargets(server = true)).into(server))()
        assertEquals(listOf(LaunchTarget.World("New World (1)"), LaunchTarget.Server("play.example.org:25570")), asked)

        assertNull(play(LaunchTargets(server = true)).into(world))
        assertNull(play(LaunchTargets(world = true)).into(server))
        val all = play(LaunchTargets(server = true, world = true))
        assertNull(all.into(world.copy(readable = false)), "the game does not open a damaged world")
        assertNull(all.into(Server("Nowhere", "")))
    }
}
