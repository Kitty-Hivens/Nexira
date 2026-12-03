import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.platform.FrameRecomposer
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.BackendRenderTarget
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.GLAssembledInterface
import org.jetbrains.skia.makeGLWithInterface
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType
import org.jetbrains.skia.FramebufferFormat
import org.jetbrains.skia.Surface
import org.jetbrains.skia.SurfaceColorFormat
import org.jetbrains.skia.SurfaceOrigin
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL30
import org.lwjgl.system.MemoryUtil.NULL

/** The other path: a GLFW window on native Wayland, Skia drawing into its GL framebuffer, Compose hosted by hand. */
fun main() {
    if (System.getenv("WAYLAND_DISPLAY") != null) glfwInitHint(GLFW_PLATFORM, GLFW_PLATFORM_WAYLAND)
    check(glfwInit()) { "GLFW did not start" }
    println("GLFW platform: " + when (glfwGetPlatform()) { GLFW_PLATFORM_WAYLAND -> "wayland"; GLFW_PLATFORM_X11 -> "x11"; else -> "other" })
    glfwWindowHint(GLFW_DECORATED, GLFW_FALSE)
    val window = glfwCreateWindow(W, H, "bench-glfw", NULL, NULL)
    check(window != NULL) { "no window" }
    glfwMakeContextCurrent(window)
    glfwSwapInterval(1)
    GL.createCapabilities()
    // Skiko's own GL lookup on Linux goes through GLX, which a Wayland EGL context does not answer. Skia takes an
    // assembled interface instead: a lookup of the shape (ctx, name) -> address, built here over glfwGetProcAddress.
    val lookup = MethodHandles.lookup().findStatic(Proc::class.java, "address", MethodType.methodType(MemorySegment::class.java, MemorySegment::class.java, MemorySegment::class.java))
    val stub = Linker.nativeLinker().upcallStub(lookup, FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS), Arena.global())
    val context = DirectContext.makeGLWithInterface(GLAssembledInterface.createFromNativePointers(0L, stub.address()))
    val fbw = IntArray(1)
    val fbh = IntArray(1)
    glfwGetFramebufferSize(window, fbw, fbh)
    val target = BackendRenderTarget.makeGL(fbw[0], fbh[0], 0, 8, GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING), FramebufferFormat.GR_GL_RGBA8)
    val surface = Surface.makeFromBackendRenderTarget(context, target, SurfaceOrigin.BOTTOM_LEFT, SurfaceColorFormat.RGBA_8888, ColorSpace.sRGB)!!

    var time by mutableFloatStateOf(0f)
    registerSkikoComposeImplementation()
    val recomposer = FrameRecomposer(Dispatchers.Unconfined) {}
    val scene = CanvasLayersComposeScene(frameRecomposer = recomposer, density = Density(1f), size = IntSize(fbw[0], fbh[0]))
    scene.setContent { BenchScene { time } }

    val start = System.nanoTime()
    val canvas = surface.canvas.asComposeCanvas()
    while (!glfwWindowShouldClose(window)) {
        val frame = System.nanoTime()
        time = (frame - start) / 1e9f
        Snapshot.sendApplyNotifications()
        surface.canvas.clear(0)
        recomposer.performFrame(frame)
        scene.measureAndLayout()
        scene.draw(canvas)
        context.flush()
        glfwSwapBuffers(window)
        glfwPollEvents()
        val wait = 33_333_333L - (System.nanoTime() - frame)
        if (wait > 0) Thread.sleep(wait / 1_000_000, (wait % 1_000_000).toInt())
    }
    scene.close()
    glfwTerminate()
}

object Proc {
    @JvmStatic
    fun address(ctx: MemorySegment, name: MemorySegment): MemorySegment =
        MemorySegment.ofAddress(glfwGetProcAddress(name.reinterpret(256).getString(0)))
}
