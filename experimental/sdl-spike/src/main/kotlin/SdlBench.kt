import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.FrameRecomposer
import androidx.compose.ui.platform.PlatformContext
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.CommitTextCommand
import androidx.compose.ui.text.input.SetComposingTextCommand
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import org.jetbrains.skia.BackendRenderTarget
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.FramebufferFormat
import org.jetbrains.skia.GLAssembledInterface
import org.jetbrains.skia.Surface
import org.jetbrains.skia.SurfaceColorFormat
import org.jetbrains.skia.SurfaceOrigin
import org.jetbrains.skia.makeGLWithInterface
import org.lwjgl.sdl.SDLClipboard.SDL_GetClipboardText
import org.lwjgl.sdl.SDLClipboard.SDL_SetClipboardText
import org.lwjgl.sdl.SDLDialog.SDL_ShowOpenFileDialog
import org.lwjgl.sdl.SDLError.SDL_GetError
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_KEY_DOWN
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_MOUSE_BUTTON_UP
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_MOUSE_MOTION
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_QUIT
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_TEXT_EDITING
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_TEXT_INPUT
import org.lwjgl.sdl.SDLEvents.SDL_PollEvent
import org.lwjgl.sdl.SDLHints.SDL_SetHint
import org.lwjgl.sdl.SDLInit.SDL_INIT_VIDEO
import org.lwjgl.sdl.SDLInit.SDL_Init
import org.lwjgl.sdl.SDLInit.SDL_Quit
import org.lwjgl.sdl.SDLKeyboard.SDL_SetTextInputArea
import org.lwjgl.sdl.SDLKeyboard.SDL_StartTextInput
import org.lwjgl.sdl.SDLKeyboard.SDL_StopTextInput
import org.lwjgl.sdl.SDLKeycode.SDLK_BACKSPACE
import org.lwjgl.sdl.SDLKeycode.SDLK_DELETE
import org.lwjgl.sdl.SDLKeycode.SDLK_END
import org.lwjgl.sdl.SDLKeycode.SDLK_HOME
import org.lwjgl.sdl.SDLKeycode.SDLK_LEFT
import org.lwjgl.sdl.SDLKeycode.SDLK_RETURN
import org.lwjgl.sdl.SDLKeycode.SDLK_RIGHT
import org.lwjgl.sdl.SDLKeycode.SDL_KMOD_ALT
import org.lwjgl.sdl.SDLKeycode.SDL_KMOD_CTRL
import org.lwjgl.sdl.SDLKeycode.SDL_KMOD_SHIFT
import org.lwjgl.sdl.SDLTray.SDL_CreateTray
import org.lwjgl.sdl.SDLTray.SDL_CreateTrayMenu
import org.lwjgl.sdl.SDLTray.SDL_InsertTrayEntryAt
import org.lwjgl.sdl.SDLTray.SDL_SetTrayEntryCallback
import org.lwjgl.sdl.SDLTray.SDL_TRAYENTRY_BUTTON
import org.lwjgl.sdl.SDLVideo.SDL_CreateWindow
import org.lwjgl.sdl.SDLVideo.SDL_GL_CreateContext
import org.lwjgl.sdl.SDLVideo.SDL_GL_GetProcAddress
import org.lwjgl.sdl.SDLVideo.SDL_GL_MakeCurrent
import org.lwjgl.sdl.SDLVideo.SDL_GL_STENCIL_SIZE
import org.lwjgl.sdl.SDLVideo.SDL_GL_SetAttribute
import org.lwjgl.sdl.SDLVideo.SDL_GL_SetSwapInterval
import org.lwjgl.sdl.SDLVideo.SDL_GL_SwapWindow
import org.lwjgl.sdl.SDLVideo.SDL_GetCurrentVideoDriver
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowSizeInPixels
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_OPENGL
import org.lwjgl.sdl.SDLVideo.SDL_WINDOW_RESIZABLE
import org.lwjgl.sdl.SDL_Event
import org.lwjgl.sdl.SDL_Rect
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil.memGetAddress
import org.lwjgl.system.MemoryUtil.memUTF8
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType

/** The text field's input method, as Compose hands it over, and the window SDL shows the IME's candidates against. */
class SdlPlatform(private val window: Long) : PlatformContext.Empty() {
    var request: PlatformTextInputMethodRequest? = null
        private set

    override val windowInfo: WindowInfo = object : WindowInfo {
        override val isWindowFocused: Boolean get() = true
    }

    override suspend fun startInputMethod(request: PlatformTextInputMethodRequest): Nothing {
        this.request = request
        SDL_StartTextInput(window)
        placeCandidates()
        println("input method started")
        try {
            awaitCancellation()
        } finally {
            this.request = null
            SDL_StopTextInput(window)
            println("input method stopped")
        }
    }

    /** Tells SDL where the caret is, so an IME puts its candidate window beside it. */
    fun placeCandidates() {
        val at = request?.focusedRectInRoot?.invoke() ?: return
        MemoryStack.stackPush().use { stack ->
            val rect = SDL_Rect.calloc(1, stack)
            rect.x(at.left.toInt()).y(at.top.toInt()).w(at.width.toInt().coerceAtLeast(1)).h(at.height.toInt().coerceAtLeast(1))
            SDL_SetTextInputArea(window, rect, 0)
        }
    }

    /** Typed text, from a keyboard layout or an IME's commit, goes in as a commit. */
    fun commit(text: String) {
        request?.onEditCommand?.invoke(listOf(CommitTextCommand(text, 1)))
    }

    /** An IME's text still being composed shows in the field as composing text. */
    fun compose(text: String) {
        request?.onEditCommand?.invoke(listOf(SetComposingTextCommand(text, 1)))
    }
}

object GlProc {
    @JvmStatic
    fun address(ctx: MemorySegment, name: MemorySegment): MemorySegment =
        MemorySegment.ofAddress(SDL_GL_GetProcAddress(name.reinterpret(256).getString(0)))
}

private fun composeKey(sdl: Int): Key? = when (sdl) {
    SDLK_BACKSPACE -> Key.Backspace
    SDLK_DELETE -> Key.Delete
    SDLK_RETURN -> Key.Enter
    SDLK_LEFT -> Key.DirectionLeft
    SDLK_RIGHT -> Key.DirectionRight
    SDLK_HOME -> Key.MoveHome
    SDLK_END -> Key.MoveEnd
    else -> null
}

/** The candidate host: an SDL3 window on native Wayland, Skia in its GL context, Compose with our own input bridge. */
fun main() {
    if (System.getenv("WAYLAND_DISPLAY") != null) SDL_SetHint("SDL_VIDEO_DRIVER", "wayland")
    check(SDL_Init(SDL_INIT_VIDEO)) { "SDL did not start: " + SDL_GetError() }
    println("SDL video driver: " + SDL_GetCurrentVideoDriver())
    SDL_GL_SetAttribute(SDL_GL_STENCIL_SIZE, 8)
    val window = SDL_CreateWindow("bench-sdl", W, H, SDL_WINDOW_OPENGL or SDL_WINDOW_RESIZABLE)
    check(window != 0L) { "no window: " + SDL_GetError() }
    val gl = SDL_GL_CreateContext(window)
    SDL_GL_MakeCurrent(window, gl)
    SDL_GL_SetSwapInterval(1)

    val lookup = MethodHandles.lookup().findStatic(GlProc::class.java, "address", MethodType.methodType(MemorySegment::class.java, MemorySegment::class.java, MemorySegment::class.java))
    val stub = Linker.nativeLinker().upcallStub(lookup, FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS), Arena.global())
    val context = DirectContext.makeGLWithInterface(GLAssembledInterface.createFromNativePointers(0L, stub.address()))
    val (pw, ph) = MemoryStack.stackPush().use { stack ->
        val w = stack.mallocInt(1)
        val h = stack.mallocInt(1)
        SDL_GetWindowSizeInPixels(window, w, h)
        w[0] to h[0]
    }
    val target = BackendRenderTarget.makeGL(pw, ph, 0, 8, 0, FramebufferFormat.GR_GL_RGBA8)
    val surface = Surface.makeFromBackendRenderTarget(context, target, SurfaceOrigin.BOTTOM_LEFT, SurfaceColorFormat.RGBA_8888, ColorSpace.sRGB)!!

    // The clipboard: written and read back through SDL, on Wayland's data device.
    SDL_SetClipboardText("nexira sdl clipboard: проверка")
    println("clipboard reads back: " + SDL_GetClipboardText())

    // The tray: an icon with one entry that opens a file dialog through the desktop portal.
    val tray = SDL_CreateTray(null, "bench-sdl")
    println("tray: " + (if (tray != 0L) "created" else "failed: " + SDL_GetError()))
    if (tray != 0L) {
        val menu = SDL_CreateTrayMenu(tray)
        val entry = SDL_InsertTrayEntryAt(menu, -1, "Open a file", SDL_TRAYENTRY_BUTTON)
        SDL_SetTrayEntryCallback(entry, { _, _ -> openDialog(window) }, 0L)
    }

    registerSkikoComposeImplementation()
    val platform = SdlPlatform(window)
    var time by mutableFloatStateOf(0f)
    val recomposer = FrameRecomposer(Dispatchers.Unconfined) {}
    val scene = CanvasLayersComposeScene(frameRecomposer = recomposer, density = Density(1f), size = IntSize(pw, ph), platformContext = platform)
    scene.setContent {
        Box(Modifier.fillMaxSize()) {
            BenchScene { time }
            var value by remember { mutableStateOf(TextFieldValue("")) }
            val focus = remember { FocusRequester() }
            Column(Modifier.align(Alignment.Center).background(Color(0xCC101020)).padding(24.dp)) {
                BasicText("Поле ввода на SDL3, Wayland:", style = TextStyle(color = Color.White, fontSize = 22.sp))
                BasicTextField(
                    value = value,
                    onValueChange = { value = it; println("field: ${it.text} caret ${it.selection}") },
                    textStyle = TextStyle(color = Color.White, fontSize = 28.sp),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.width(700.dp).padding(top = 12.dp).border(2.dp, Color.White).padding(12.dp).focusRequester(focus),
                )
            }
            androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
        }
    }

    val event = SDL_Event.malloc()
    val start = System.nanoTime()
    var running = true
    var pressed = false
    var composing = false
    val canvas = surface.canvas.asComposeCanvas()
    while (running) {
        val frame = System.nanoTime()
        while (SDL_PollEvent(event)) {
            when (event.type()) {
                SDL_EVENT_QUIT -> running = false
                SDL_EVENT_MOUSE_MOTION -> scene.sendPointerEvent(
                    eventType = PointerEventType.Move,
                    position = Offset(event.motion().x(), event.motion().y()),
                    buttons = PointerButtons(isPrimaryPressed = pressed),
                )
                SDL_EVENT_MOUSE_BUTTON_DOWN, SDL_EVENT_MOUSE_BUTTON_UP -> {
                    pressed = event.button().down()
                    scene.sendPointerEvent(
                        eventType = if (pressed) PointerEventType.Press else PointerEventType.Release,
                        position = Offset(event.button().x(), event.button().y()),
                        buttons = PointerButtons(isPrimaryPressed = pressed),
                        button = PointerButton.Primary,
                    )
                }
                SDL_EVENT_KEY_DOWN -> {
                    val key = composeKey(event.key().key())
                    println("key down ${event.key().key()} repeat ${event.key().repeat()} -> $key")
                    val mod = event.key().mod().toInt()
                    if (key != null) scene.sendKeyEvent(
                        KeyEvent(
                            key = key,
                            type = KeyEventType.KeyDown,
                            isCtrlPressed = mod and SDL_KMOD_CTRL != 0,
                            isShiftPressed = mod and SDL_KMOD_SHIFT != 0,
                            isAltPressed = mod and SDL_KMOD_ALT != 0,
                        ),
                    )
                }
                SDL_EVENT_TEXT_INPUT -> {
                    val text = event.text().textString() ?: ""
                    println("text input: $text")
                    // What an IME was composing is committed through the input method. Plain typing goes in as typed
                    // key events, the way the AWT host delivers it, so it lands at the caret wherever the caret is.
                    if (composing) {
                        platform.commit(text)
                        composing = false
                    } else {
                        text.forEach { ch -> scene.sendKeyEvent(typed(ch)) }
                    }
                }
                SDL_EVENT_TEXT_EDITING -> {
                    val text = event.edit().textString() ?: ""
                    composing = text.isNotEmpty()
                    platform.compose(text)
                }
            }
        }
        time = (frame - start) / 1e9f
        Snapshot.sendApplyNotifications()
        surface.canvas.clear(0)
        recomposer.performFrame(frame)
        scene.measureAndLayout()
        scene.draw(canvas)
        context.flush()
        SDL_GL_SwapWindow(window)
        platform.placeCandidates()
        val wait = 33_333_333L - (System.nanoTime() - frame)
        if (wait > 0) Thread.sleep(wait / 1_000_000, (wait % 1_000_000).toInt())
    }
    scene.close()
    SDL_Quit()
}

/** A source for the AWT key events Compose's text field reads typed characters from. No window is ever made of it. */
private val eventSource = java.awt.Canvas()

/** One typed character, as Compose on the desktop expects it: a key event of no particular key carrying a typed AWT event. */
private fun typed(ch: Char): KeyEvent {
    val awt = java.awt.event.KeyEvent(eventSource, java.awt.event.KeyEvent.KEY_TYPED, System.currentTimeMillis(), 0, java.awt.event.KeyEvent.VK_UNDEFINED, ch)
    return KeyEvent(key = Key.Unknown, type = KeyEventType.Unknown, codePoint = ch.code, nativeEvent = awt)
}

/** Opens the desktop's own file chooser and prints what came back. */
private fun openDialog(window: Long) {
    SDL_ShowOpenFileDialog({ _, files, _ ->
        if (files == 0L) {
            println("dialog failed: " + SDL_GetError())
        } else {
            val first = memGetAddress(files)
            println("dialog picked: " + (if (first == 0L) "nothing" else memUTF8(first)))
        }
    }, 0L, window, null, null as CharSequence?, false)
}
