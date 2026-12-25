package dev.hivens.app.windows

import dev.hivens.draw.api.DrawsWith
import dev.hivens.platform.api.CaretArea
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.WindowHandle
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.api.WindowState
import dev.hivens.window.api.WindowSurface
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AppWindowsTest {

    private val say = Say()
    private val platform = FakePlatform(say)
    private val windows = FakeWindows(say)
    private val targets = FakeTargets(say)
    private val toolkit = FakeToolkit(say)
    private val typing = FakeTyping()

    private fun app(input: FakeTyping? = typing) = AppWindows(platform, windows, targets, toolkit, input)

    private fun handle(id: Long) = WindowHandle(id)

    private val gpu = FakeTargets(say, DrawsWith.OpenGL)

    /** An application that draws with the GPU and has the processor to fall back on, unless [instead] is null. */
    private fun onTheGpu(instead: FakeTargets? = targets) =
        AppWindows(platform, windows, gpu, toolkit, typing) { instead }

    private fun refusesOpenGl(spec: WindowSpec): Throwable? =
        if (spec.surface == WindowSurface.OpenGL) IllegalStateException("no OpenGL here") else null

    @Test
    fun `a window is asked for with the surface it is drawn on`() {
        val app = onTheGpu()
        platform.will(Step.Then { app.quit() })

        app.run { open(WindowSpec(), "shell") }

        assertEquals(listOf(WindowSurface.OpenGL), windows.asked.map { it.surface })
        assertEquals(DrawsWith.OpenGL, app.drawsWith.value)
    }

    @Test
    fun `a window refused with OpenGL is opened once more and drawn with the processor`() {
        val app = onTheGpu()
        windows.refuses = ::refusesOpenGl
        platform.will(Step.Frame, Step.Then { app.quit() })

        app.run {
            open(WindowSpec(), "shell")
            open(WindowSpec(), "console")
        }

        assertEquals(
            listOf(WindowSurface.OpenGL, WindowSurface.None, WindowSurface.None),
            windows.asked.map { it.surface },
            "one retry, and nothing asks for OpenGL after it",
        )
        assertEquals(DrawsWith.Processor, app.drawsWith.value)
        assertEquals(emptyList<FakeTarget>(), gpu.made)
        assertEquals(listOf(1, 1), toolkit.roots.map { it.frames })
    }

    @Test
    fun `a window that opens and gives no context is closed and opened for the processor`() {
        val app = onTheGpu()
        gpu.refuses = { IllegalStateException("no GL context") }
        platform.will(Step.Then { app.quit() })

        app.run {
            open(WindowSpec(), "shell")
            assertEquals(1, windows.all.value.size, "the refused window is not left on the screen")
        }

        assertEquals(listOf(WindowSurface.OpenGL, WindowSurface.None), windows.asked.map { it.surface })
        assertEquals(listOf(2L), targets.made.map { it.handle })
    }

    @Test
    fun `a window already open keeps its target when a later one is refused`() {
        val app = onTheGpu()
        lateinit var first: AppWindow<String>
        platform.will(
            Step.Frame,
            Step.Then { first.reopen("recovered") },
            Step.Frame,
            Step.Then { app.quit() },
        )

        app.run {
            first = open(WindowSpec(), "shell")
            windows.refuses = ::refusesOpenGl
            open(WindowSpec(), "console")
        }

        assertEquals(listOf(1L), gpu.made.map { it.handle })
        assertEquals(listOf(2L), targets.made.map { it.handle })
        assertEquals(listOf("shell" to 1, "console" to 2, "recovered" to 1), toolkit.roots.map { it.content to it.frames })
    }

    @Test
    fun `a system that opens no window at all is asked twice and reported`() {
        val app = onTheGpu()
        windows.refuses = { IllegalStateException("no window for ${it.surface}") }

        val thrown = assertFailsWith<IllegalStateException> { app.run { open(WindowSpec(), "shell") } }

        assertEquals("no window for None", thrown.message)
        assertEquals(listOf<String?>("no window for OpenGL"), thrown.suppressed.map { it.message })
        assertEquals(2, windows.asked.size)
        assertEquals(DrawsWith.OpenGL, app.drawsWith.value)
    }

    @Test
    fun `an assembly with nothing to fall back on reports the refusal itself`() {
        val app = onTheGpu(instead = null)
        windows.refuses = ::refusesOpenGl

        val thrown = assertFailsWith<IllegalStateException> { app.run { open(WindowSpec(), "shell") } }

        assertEquals("no OpenGL here", thrown.message)
        assertEquals(1, windows.asked.size)
    }

    @Test
    fun `the interface opens on the platform's thread and takes the frames the loop draws`() {
        val app = app()
        var openedOn = false
        platform.will(Step.Frame, Step.Frame, Step.Then { app.all.single().close() })

        val ended = app.run {
            openedOn = platform.onMain()
            open(WindowSpec(title = "Nexira"), "shell")
        }

        assertTrue(openedOn, "a window is opened on the thread the windowing system insists on")
        assertEquals(Ended.LastWindowClosed, ended)
        assertEquals(2, toolkit.roots.single().frames)
        // Opening asks for a frame: nothing has happened yet, so nothing else would.
        assertTrue(platform.invalidated >= 1)
    }

    @Test
    fun `an event reaches the window it is about and no other`() {
        val app = app()
        val moved = PlatformEvent.PointerMoved(handle(2), 10f, 20f)
        platform.will(Step.Report(moved), Step.Then { app.quit() })

        app.run {
            open(WindowSpec(), "first")
            open(WindowSpec(), "second")
        }

        val (first, second) = toolkit.roots
        assertEquals(emptyList<PlatformEvent>(), first.took)
        assertEquals(listOf<PlatformEvent>(moved), second.took)
    }

    @Test
    fun `an event about the whole process reaches every window`() {
        val app = app()
        platform.will(Step.Report(PlatformEvent.DisplaysChanged), Step.Then { app.quit() })

        app.run {
            open(WindowSpec(), "first")
            open(WindowSpec(), "second")
        }

        toolkit.roots.forEach { assertEquals(listOf<PlatformEvent>(PlatformEvent.DisplaysChanged), it.took, it.content) }
    }

    @Test
    fun `an event about a window nobody opened is dropped rather than guessed at`() {
        val app = app()
        platform.will(Step.Report(PlatformEvent.PointerMoved(handle(99), 1f, 1f)), Step.Then { app.quit() })

        app.run { open(WindowSpec(), "shell") }

        assertEquals(emptyList<PlatformEvent>(), toolkit.roots.single().took)
    }

    @Test
    fun `closing the last window ends the loop, and closing one of two does not`() {
        val app = app()
        platform.will(
            Step.Then { app.all.first().close() },
            Step.Frame,
            Step.Then { app.all.single().close() },
        )

        val ended = app.run {
            open(WindowSpec(), "first")
            open(WindowSpec(), "second")
        }

        assertEquals(Ended.LastWindowClosed, ended)
        // The second window drew the frame between the two closes, so the first closing left it alone.
        assertEquals(1, toolkit.roots[1].frames)
        assertEquals(0, toolkit.roots[0].frames)
    }

    @Test
    fun `the application answers a close request, and a window nobody closes stays open`() {
        val app = app()
        val asked = ArrayList<String>()
        platform.will(
            Step.Report(PlatformEvent.CloseRequested(handle(1))),
            Step.Frame,
            Step.Then { app.quit() },
        )

        app.run {
            open(WindowSpec(), "shell", onCloseRequest = { asked += "asked" })
        }

        assertEquals(listOf("asked"), asked)
        // Not handed to the interface: a toolkit told about closing would need a word for it.
        assertEquals(emptyList<PlatformEvent>(), toolkit.roots.single().took)
        // Still open, and still drawing, because nothing closed it.
        assertEquals(1, toolkit.roots.single().frames)
    }

    @Test
    fun `a close request with nobody listening closes the window`() {
        val app = app()
        platform.will(Step.Report(PlatformEvent.CloseRequested(handle(1))))

        val ended = app.run { open(WindowSpec(), "shell") }

        assertEquals(Ended.LastWindowClosed, ended)
        assertTrue(toolkit.roots.single().closed)
    }

    @Test
    fun `quitting closes every window and says so`() {
        val app = app()
        platform.will(Step.Then { app.quit() })

        val ended = app.run {
            open(WindowSpec(), "first")
            open(WindowSpec(), "second")
        }

        assertEquals(Ended.Quit, ended)
        assertTrue(toolkit.roots.all { it.closed })
        assertTrue(targets.made.all { it.closed })
        assertEquals(emptyList<AppWindow<String>>(), app.all)
    }

    @Test
    fun `a quit request goes to the application, which may refuse it`() {
        val app = app()
        var asked = 0
        platform.will(
            Step.Report(PlatformEvent.QuitRequested),
            Step.Frame,
            Step.Then { app.quit() },
        )

        val ended = app.run(onQuitRequest = { asked++ }) { open(WindowSpec(), "shell") }

        assertEquals(1, asked)
        assertEquals(Ended.Quit, ended)
        // It refused, so the window went on drawing.
        assertEquals(1, toolkit.roots.single().frames)
    }

    @Test
    fun `a quit request nobody answers quits`() {
        val app = app()
        platform.will(Step.Report(PlatformEvent.QuitRequested))

        assertEquals(Ended.Quit, app.run { open(WindowSpec(), "shell") })
    }

    @Test
    fun `an interface that throws while drawing takes its own window and nothing else`() {
        val app = app()
        val crash = IllegalStateException("the tree fell over")
        val reported = ArrayList<Throwable>()
        platform.will(Step.Frame, Step.Frame, Step.Then { app.all.single().close() })

        val ended = app.run {
            open(WindowSpec(), "doomed", onCrash = { _, it -> reported += it })
            open(WindowSpec(), "fine")
            toolkit.roots.first().crashOnDraw = { crash }
        }

        assertEquals(listOf<Throwable>(crash), reported)
        assertEquals(Ended.LastWindowClosed, ended)
        val (doomed, fine) = toolkit.roots
        assertTrue(doomed.closed, "a tree that threw is one nothing more is asked of")
        assertTrue(targets.made.first().closed, "nothing put an interface back, so the window went")
        // The other window kept drawing both frames: one interface crashing is not the others' fault.
        assertEquals(2, fine.frames)
    }

    @Test
    fun `an interface that throws while taking an event is treated the same`() {
        val app = app()
        val crash = IllegalStateException("a press too far")
        val reported = ArrayList<Throwable>()
        platform.will(Step.Report(PlatformEvent.PointerMoved(handle(1), 1f, 1f)))

        val ended = app.run {
            open(WindowSpec(), "doomed", onCrash = { _, it -> reported += it })
            toolkit.roots.single().crashOnEvent = { crash }
        }

        assertEquals(listOf<Throwable>(crash), reported)
        assertEquals(Ended.LastWindowClosed, ended)
    }

    @Test
    fun `the window is still there when the crash is reported, so a fresh interface can go in it`() {
        val app = app()
        var closedAtReport: Boolean? = null
        lateinit var window: AppWindow<String>
        platform.will(
            Step.Frame,
            Step.Report(PlatformEvent.PointerMoved(handle(1), 1f, 1f)),
            Step.Frame,
            Step.Then { window.close() },
        )

        val ended = app.run {
            window = open(WindowSpec(), "doomed", onCrash = { it, _ ->
                closedAtReport = (it.window as FakeWindow).closed
                it.reopen("recovered")
            })
            toolkit.roots.single().crashOnDraw = { IllegalStateException("over") }
        }

        assertEquals(false, closedAtReport, "the window goes and comes back as a visible flash, so it must not go")
        assertEquals(Ended.LastWindowClosed, ended)
        val (doomed, recovered) = toolkit.roots
        assertTrue(doomed.closed)
        assertEquals(emptyList<PlatformEvent>(), doomed.took, "a tree that threw is one nothing more is asked of")
        assertEquals("recovered", recovered.content)
        assertEquals(1, recovered.frames, "the window drew again with the interface that replaced the dead one")
        assertEquals(1, recovered.took.size, "and takes what happens in the window from then on")
        assertEquals(1, targets.made.size, "the same target, so the next frame does not draw into a new surface")
    }

    @Test
    fun `a crash nobody answers closes the window rather than leaving it taking presses`() {
        val app = app()
        platform.will(Step.Frame)

        val ended = app.run {
            open(WindowSpec(), "doomed")
            toolkit.roots.single().crashOnDraw = { IllegalStateException("over") }
        }

        assertEquals(Ended.LastWindowClosed, ended)
        assertEquals(emptyList<Window>(), windows.all.value, "the window stayed open with nothing in it")
    }

    @Test
    fun `an interface may be replaced in a window that stays as it is`() {
        val app = app()
        lateinit var window: AppWindow<String>
        platform.will(
            Step.Frame,
            Step.Then {
                window.reopen("second")
                // The whole point of replacing rather than reopening: a window taken down and put back is a visible
                // flash and a window manager placing it somewhere else.
                assertFalse((window.window as FakeWindow).closed, "the window itself is not touched")
                assertEquals(1, targets.made.size, "nor is the target, or the next frame would draw into a new surface")
            },
            Step.Frame,
            Step.Then { window.close() },
        )

        app.run { window = open(WindowSpec(), "first") }

        val (first, second) = toolkit.roots
        assertEquals("first", first.content)
        assertEquals("second", second.content)
        assertTrue(first.closed, "the interface that was there is let go of")
        assertEquals(1, first.frames)
        assertEquals(1, second.frames)
    }

    @Test
    fun `the target is made at the size the system gave, not the size asked for`() {
        val app = app()
        windows.gives = { WindowState(width = 2560, height = 1440) }
        platform.will(Step.Then { app.all.single().close() })

        app.run { open(WindowSpec(width = 1280, height = 720), "shell") }

        val target = targets.made.single()
        assertEquals(2560, target.width)
        assertEquals(1440, target.height)
    }

    @Test
    fun `a system that says nothing about the size leaves the size that was asked for`() {
        val app = app()
        windows.gives = { WindowState(width = 0, height = 0) }
        platform.will(Step.Then { app.all.single().close() })

        app.run { open(WindowSpec(width = 800, height = 600), "shell") }

        val target = targets.made.single()
        assertEquals(800, target.width)
        assertEquals(600, target.height)
    }

    @Test
    fun `the system is told where typing is in the focused window, once per move`() {
        val app = app()
        val at = CaretArea(10, 20, 2, 16)
        val moved = CaretArea(12, 20, 2, 16)
        platform.will(
            Step.Frame,
            Step.Then {
                toolkit.roots.single().wantsTypingAt(at)
                windows.all.value.single().let { (it as FakeWindow).became { copy(focused = true) } }
            },
            Step.Frame,
            Step.Frame,
            Step.Then { toolkit.roots.single().wantsTypingAt(moved) },
            Step.Frame,
            Step.Then { toolkit.roots.single().wantsTypingAt(null) },
            Step.Frame,
            Step.Frame,
            Step.Then { app.all.single().close() },
        )

        app.run { open(WindowSpec(), "shell") }

        assertEquals(listOf("start 1 at 10,20", "start 1 at 12,20", "stop 1"), typing.told)
    }

    @Test
    fun `a window without the keyboard is told nothing, however much its interface wants typing`() {
        val app = app()
        platform.will(
            Step.Then { toolkit.roots.single().wantsTypingAt(CaretArea(1, 1, 1, 1)) },
            Step.Frame,
            Step.Frame,
            Step.Then { app.all.single().close() },
        )

        app.run { open(WindowSpec(), "shell") }

        assertEquals(emptyList<String>(), typing.told, "two windows asking for an input method is two sessions fighting")
    }

    @Test
    fun `closing a window that was typing switches typing off`() {
        val app = app()
        platform.will(
            Step.Then {
                toolkit.roots.single().wantsTypingAt(CaretArea(1, 1, 1, 1))
                (windows.all.value.single() as FakeWindow).became { copy(focused = true) }
            },
            Step.Frame,
            Step.Then { app.all.single().close() },
        )

        app.run { open(WindowSpec(), "shell") }

        assertEquals(listOf("start 1 at 1,1", "stop 1"), typing.told)
    }

    @Test
    fun `an assembly with no text input runs, and nothing is told about typing`() {
        val app = app(input = null)
        platform.will(
            Step.Then {
                toolkit.roots.single().wantsTypingAt(CaretArea(1, 1, 1, 1))
                (windows.all.value.single() as FakeWindow).became { copy(focused = true) }
            },
            Step.Frame,
            Step.Then { app.all.single().close() },
        )

        assertEquals(Ended.LastWindowClosed, app.run { open(WindowSpec(), "shell") })
        assertEquals(emptyList<String>(), typing.told)
    }

    @Test
    fun `a throw while the application starts comes back out, with nothing left open`() {
        val app = app()
        val crash = IllegalStateException("no interface to run")

        val thrown = assertFailsWith<IllegalStateException> {
            app.run {
                open(WindowSpec(), "first")
                throw crash
            }
        }

        assertSame(crash, thrown)
        assertEquals(emptyList<AppWindow<String>>(), app.all)
        assertTrue(toolkit.roots.single().closed)
        assertTrue(targets.made.single().closed)
        assertEquals(emptyList<Window>(), windows.all.value)
    }

    @Test
    fun `a toolkit that refuses gives the window and the target back`() {
        val app = app()
        val crash = IllegalStateException("no graphics stack")
        toolkit.refuses = { crash }

        val thrown = assertFailsWith<IllegalStateException> { app.run { open(WindowSpec(), "shell") } }

        assertSame(crash, thrown)
        assertTrue(targets.made.single().closed, "a target nothing will draw through is given back at once")
        assertEquals(emptyList<Window>(), windows.all.value)
    }

    @Test
    fun `closing lets go of the interface, then the target, then the window`() {
        val app = app()
        platform.will(Step.Then { app.all.single().close() })

        app.run { open(WindowSpec(), "shell") }

        assertEquals(
            listOf("interface 'shell' of window 1 closed", "target 1 closed", "window 1 closed"),
            say.said().filter { "closed" in it },
            "the interface goes first: it draws through the target, and the target belongs to the window",
        )
    }

    @Test
    fun `closing a window twice is harmless and ends the loop once`() {
        val app = app()
        platform.will(Step.Then { app.all.single().let { it.close(); it.close() } })

        assertEquals(Ended.LastWindowClosed, app.run { open(WindowSpec(), "shell") })
        assertEquals(1, say.howOften("window 1 closed"))
    }

    @Test
    fun `nothing is drawn or delivered to a window that closed`() {
        val app = app()
        lateinit var window: AppWindow<String>
        platform.will(
            Step.Then { window.close() },
            Step.Report(PlatformEvent.PointerMoved(handle(1), 1f, 1f)),
            Step.Frame,
            Step.Then { app.quit() },
        )

        app.run {
            window = open(WindowSpec(), "closing")
            open(WindowSpec(), "staying")
        }

        val closed = toolkit.roots.first()
        assertEquals(emptyList<PlatformEvent>(), closed.took)
        assertEquals(0, closed.frames)
    }

    @Test
    fun `a window that is not on screen is not drawn, and draws again when it comes back`() {
        val app = app()
        platform.will(
            Step.Frame,
            Step.Then { (windows.all.value.single() as FakeWindow).became { copy(visible = false) } },
            Step.Frame,
            Step.Frame,
            Step.Then { (windows.all.value.single() as FakeWindow).became { copy(visible = true) } },
            Step.Frame,
            Step.Then { app.all.single().close() },
        )

        app.run { open(WindowSpec(), "shell") }

        assertEquals(
            2,
            toolkit.roots.single().frames,
            "one before it went away and one after it came back: what is drawn in a window nobody can see goes nowhere",
        )
    }

    @Test
    fun `a window coming back onto the desktop asks for a frame, or it comes back frozen`() {
        val app = app()
        var askedWhenAway = 0
        platform.will(
            Step.Frame,
            Step.Report(PlatformEvent.VisibleChanged(handle(1), visible = false)),
            Step.Then { askedWhenAway = platform.invalidated },
            Step.Report(PlatformEvent.VisibleChanged(handle(1), visible = true)),
            Step.Frame,
            Step.Then { app.all.single().close() },
        )

        app.run { open(WindowSpec(), "shell") }

        assertTrue(
            platform.invalidated > askedWhenAway,
            "what is drawn asks for the next frame from inside the one before it, so a window that was not drawn " +
                "has nothing left to wake it",
        )
        assertEquals(2, toolkit.roots.single().frames)
    }

    @Test
    fun `a window out of the way in the desktop's bar is not drawn either`() {
        val app = app()
        platform.will(
            Step.Then { (windows.all.value.single() as FakeWindow).became { copy(visibility = WindowVisibility.Minimized) } },
            Step.Frame,
            Step.Frame,
            Step.Then { app.all.single().close() },
        )

        app.run { open(WindowSpec(), "shell") }

        assertEquals(0, toolkit.roots.single().frames)
    }

    @Test
    fun `the interface of a window that is away is left alone, so it comes back showing what it would have shown`() {
        val app = app()
        platform.will(
            Step.Then { (windows.all.value.single() as FakeWindow).became { copy(visible = false) } },
            Step.Report(PlatformEvent.PointerMoved(handle(1), 5f, 5f)),
            Step.Frame,
            Step.Then { app.all.single().close() },
        )

        app.run { open(WindowSpec(), "shell") }

        val root = toolkit.roots.single()
        assertEquals(1, root.took.size, "only the drawing is skipped, the interface goes on living")
        assertEquals(0, root.frames)
    }

    @Test
    fun `an application runs once`() {
        val app = app()
        platform.will(Step.Then { app.quit() })
        app.run { open(WindowSpec(), "shell") }

        assertFailsWith<IllegalStateException> { app.run { } }
    }

    @Test
    fun `a window opened outside the platform's thread is refused`() {
        val app = app()
        assertFalse(platform.onMain())
        assertFailsWith<IllegalStateException> { app.open(WindowSpec(), "shell") }
        assertEquals(emptyList<Window>(), windows.all.value)
    }

    @Test
    fun `the windows are reported in the order they opened`() {
        val app = app()
        platform.will(Step.Then { app.quit() })
        var order = emptyList<String>()

        app.run {
            open(WindowSpec(), "first")
            open(WindowSpec(), "second")
            open(WindowSpec(), "third")
            order = all.map { it.window.handle.id.toString() }
        }

        assertEquals(listOf("1", "2", "3"), order)
    }

    @Test
    fun `the window of an application window is the window itself, for everything a window answers`() {
        val app = app()
        platform.will(Step.Then { app.quit() })

        app.run {
            val window = open(WindowSpec(), "shell")
            window.window.title("Nexira")
            window.window.minimumSize(960, 540)
            assertEquals("Nexira", (window.window as FakeWindow).title)
            assertEquals(960 to 540, (window.window as FakeWindow).minimum)
            assertNull((window.window as FakeWindow).icon)
        }
    }
}
