package dev.hivens.history

import dev.hivens.pages.api.Show
import dev.hivens.recovery.api.InterfaceRestarts
import dev.hivens.widget.model.CompositionName
import dev.hivens.pages.api.ScreenId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** What an interface that starts over finds of where it was. */
class HistoriesTest {

    private val histories = Histories()

    private val main = CompositionName("main")
    private val home = ScreenId("home")
    private val library = ScreenId("library")
    private val pack = ScreenId("pack")
    private val versions = ScreenId("pack.versions")

    private fun main(restarts: InterfaceRestarts? = null) = histories.of(main, home, restarts)

    private fun CompositionHistory.screens() = now.value.entries.map { it.screen }

    @Test
    fun `a composition drawn again goes on from where it stood`() {
        main().show(Show(pack))
        assertSame(main(), main())
        assertEquals(listOf(home, pack), main().screens())
    }

    @Test
    fun `two compositions keep a history each`() {
        val other = histories.of(CompositionName("console"), ScreenId("console"))
        main().show(Show(library))
        assertNotSame(main(), other)
        assertEquals(listOf(ScreenId("console")), other.screens())
    }

    @Test
    fun `a history starts over on the start it follows, and stays where it stands meanwhile`() {
        main().show(Show(pack))
        main().follow(library)
        assertEquals(listOf(home, pack), main().screens())
        main().retain { it.screen != home && it.screen != pack }
        assertEquals(listOf(library), main().screens())
    }

    @Test
    fun `after a crash the page that was shown is one step forward`() {
        main().show(Show(library))
        main().show(Show(pack))
        histories.afterCrash(again = false)
        assertEquals(library, main().now.value.current.screen)
        main().forward()
        assertEquals(pack, main().now.value.current.screen)
    }

    @Test
    fun `a crash again before the interface stayed up goes home, and keeps the way forward`() {
        main().show(Show(library))
        main().show(Show(pack))
        main().show(Show(versions))
        histories.afterCrash(again = false)
        assertEquals(pack, main().now.value.current.screen)
        histories.afterCrash(again = true)
        assertEquals(listOf(home), main().screens())
        main().forward()
        assertEquals(library, main().now.value.current.screen)
    }

    // One crash after another walks to the root instead of restarting on the same page until none is left.
    @Test
    fun `at its root a history stays there, and no back is counted against it`() {
        main().show(Show(library))
        repeat(3) { histories.afterCrash(again = false) }
        assertEquals(listOf(home), main().screens())
        assertEquals(0, main().now.value.backsAtRoot)
        assertTrue(main().now.value.canGoForward)
    }

    @Test
    fun `a start over the host counted steps back once, when the history is next asked for`() {
        main().show(Show(library))
        main().show(Show(pack))
        val once = InterfaceRestarts(count = 1, again = false)
        assertEquals(library, main(once).now.value.current.screen)
        assertEquals(library, main(once).now.value.current.screen, "the same start over is not stepped back from twice")
        assertEquals(listOf(home), main(InterfaceRestarts(count = 2, again = true)).screens())
    }
}
