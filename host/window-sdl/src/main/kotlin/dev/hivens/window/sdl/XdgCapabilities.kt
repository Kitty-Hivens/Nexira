package dev.hivens.window.sdl

import org.slf4j.LoggerFactory
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.lang.invoke.MethodHandle
import java.lang.invoke.MethodHandles

/**
 * The window actions a Wayland compositor declares in `xdg_toplevel.wm_capabilities`. A button for an action that is
 * not declared is not shown, as the xdg-shell protocol asks.
 */
internal data class XdgCapabilities(
    val windowMenu: Boolean,
    val maximize: Boolean,
    val fullscreen: Boolean,
    val minimize: Boolean,
) {
    companion object {
        /** A compositor with `xdg_wm_base` below version 5 has no event to declare them. SDL assumes all of them then. */
        val Undeclared = XdgCapabilities(windowMenu = true, maximize = true, fullscreen = true, minimize = true)

        /** From the values of the event's array, the `xdg_toplevel.wm_capabilities` enum. */
        fun of(values: IntArray) = XdgCapabilities(
            windowMenu = WINDOW_MENU in values,
            maximize = MAXIMIZE in values,
            fullscreen = FULLSCREEN in values,
            minimize = MINIMIZE in values,
        )

        /**
         * Asks the compositor behind [display], a `wl_display*`, on the calling thread. Null where it could not be
         * asked. Call it on the thread that dispatches the display's default queue, so the two never read at once.
         */
        fun read(display: MemorySegment): XdgCapabilities? = runCatching { XdgProbe(display).run() }
            .onFailure { LoggerFactory.getLogger(XdgCapabilities::class.java).warn("The compositor's window capabilities could not be read", it) }
            .getOrNull()

        private const val WINDOW_MENU = 1
        private const val MAXIMIZE = 2
        private const val FULLSCREEN = 3
        private const val MINIMIZE = 4
    }
}

/**
 * One reading of `wm_capabilities`.
 *
 * SDL reads the event for its own toplevel and does not expose it. So this binds `xdg_wm_base` again on SDL's
 * `wl_display` with an event queue of its own, makes a `wl_surface` with an `xdg_toplevel` role, commits it once
 * without a buffer and reads the event, which the protocol sends before the first configure. Then it destroys
 * everything, toplevel first. A surface without a buffer is never mapped, so nothing is shown.
 *
 * libwayland exports the core interfaces, not the xdg-shell ones, so those are built here from the protocol XML,
 * version 5. A protocol error here would end SDL's connection too, so every request follows the protocol's order.
 */
private class XdgProbe(private val display: MemorySegment) {

    private val linker = Linker.nativeLinker()
    private val lib = SymbolLookup.libraryLookup("libwayland-client.so.0", Arena.global())

    private fun fn(name: String, descriptor: FunctionDescriptor, vararg options: Linker.Option): MethodHandle =
        linker.downcallHandle(lib.find(name).orElseThrow(), descriptor, *options)

    private val createQueue = fn("wl_display_create_queue", FunctionDescriptor.of(ADDRESS, ADDRESS))
    private val createWrapper = fn("wl_proxy_create_wrapper", FunctionDescriptor.of(ADDRESS, ADDRESS))
    private val wrapperDestroy = fn("wl_proxy_wrapper_destroy", FunctionDescriptor.ofVoid(ADDRESS))
    private val setQueue = fn("wl_proxy_set_queue", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS))
    private val addListener = fn("wl_proxy_add_listener", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS))
    private val roundtripQueue = fn("wl_display_roundtrip_queue", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS))
    private val proxyDestroy = fn("wl_proxy_destroy", FunctionDescriptor.ofVoid(ADDRESS))
    private val queueDestroy = fn("wl_event_queue_destroy", FunctionDescriptor.ofVoid(ADDRESS))

    // wl_proxy_marshal_flags(proxy, opcode, interface, version, flags, ...), one handle per shape of the variadic
    // part. A request with no arguments is passed one null pointer, which the callee does not read.
    private val variadic = Linker.Option.firstVariadicArg(5)
    private val head = arrayOf(ADDRESS, JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT)
    private val marshalPointer = fn("wl_proxy_marshal_flags", FunctionDescriptor.of(ADDRESS, *head, ADDRESS), variadic)
    private val marshalInt = fn("wl_proxy_marshal_flags", FunctionDescriptor.of(ADDRESS, *head, JAVA_INT), variadic)
    private val marshalTwoPointers = fn("wl_proxy_marshal_flags", FunctionDescriptor.of(ADDRESS, *head, ADDRESS, ADDRESS), variadic)
    private val marshalBind = fn(
        "wl_proxy_marshal_flags",
        FunctionDescriptor.of(ADDRESS, *head, JAVA_INT, ADDRESS, JAVA_INT, ADDRESS),
        variadic,
    )

    private var compositorName = -1
    private var wmBaseName = -1
    private var wmBaseVersion = 0
    private var capabilities: XdgCapabilities? = null
    private var configured = false
    private var wmBase: MemorySegment = MemorySegment.NULL

    fun run(): XdgCapabilities? = Arena.ofConfined().use { arena ->
        val queue = createQueue.invokeExact(display) as MemorySegment
        check(queue.address() != 0L) { "wl_display_create_queue failed" }
        val wrapper = createWrapper.invokeExact(display) as MemorySegment
        try {
            setQueue.invokeExact(wrapper, queue) as Unit
            read(arena, queue, wrapper)
        } finally {
            wrapperDestroy.invokeExact(wrapper) as Unit
            queueDestroy.invokeExact(queue) as Unit
        }
    }

    private fun read(arena: Arena, queue: MemorySegment, wrapper: MemorySegment): XdgCapabilities? {
        val registry = marshalPointer.invokeExact(wrapper, DISPLAY_GET_REGISTRY, core("wl_registry_interface"), 1, 0, MemorySegment.NULL) as MemorySegment
        try {
            listen(registry, arena, listOf(
                "onGlobal" to FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT),
                "onGlobalRemove" to FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT),
            ))
            roundtrip(queue)
            if (compositorName < 0 || wmBaseName < 0) return null
            if (wmBaseVersion < CAPABILITIES_SINCE) return XdgCapabilities.Undeclared

            val xdg = XdgInterfaces(arena, core("wl_surface_interface"))
            val compositor = bind(arena, registry, compositorName, core("wl_compositor_interface"), "wl_compositor", 1)
            wmBase = bind(arena, registry, wmBaseName, xdg.wmBase, "xdg_wm_base", CAPABILITIES_SINCE)
            listen(wmBase, arena, listOf("onPing" to FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT)))
            val surface = marshalPointer.invokeExact(compositor, COMPOSITOR_CREATE_SURFACE, core("wl_surface_interface"), 1, 0, MemorySegment.NULL) as MemorySegment
            val xdgSurface = marshalTwoPointers.invokeExact(wmBase, WM_BASE_GET_XDG_SURFACE, xdg.surface, CAPABILITIES_SINCE, 0, MemorySegment.NULL, surface) as MemorySegment
            listen(xdgSurface, arena, listOf("onConfigure" to FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT)))
            val toplevel = marshalPointer.invokeExact(xdgSurface, XDG_SURFACE_GET_TOPLEVEL, xdg.toplevel, CAPABILITIES_SINCE, 0, MemorySegment.NULL) as MemorySegment
            listen(toplevel, arena, listOf(
                "onToplevelConfigure" to FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS),
                "onClose" to FunctionDescriptor.ofVoid(ADDRESS, ADDRESS),
                "onConfigureBounds" to FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT, JAVA_INT),
                "onCapabilities" to FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, ADDRESS),
            ))
            request(surface, SURFACE_COMMIT)
            repeat(ROUNDTRIPS) { if (!configured) roundtrip(queue) }

            // The role object before the xdg_surface, the xdg_surface before the wl_surface, all of them before
            // xdg_wm_base: any other order is a protocol error, and that ends the whole connection.
            request(toplevel, DESTROY, MARSHAL_FLAG_DESTROY)
            request(xdgSurface, DESTROY, MARSHAL_FLAG_DESTROY)
            request(surface, DESTROY, MARSHAL_FLAG_DESTROY)
            request(wmBase, DESTROY, MARSHAL_FLAG_DESTROY)
            proxyDestroy.invokeExact(compositor) as Unit
            roundtrip(queue)
            return capabilities ?: XdgCapabilities.Undeclared
        } finally {
            proxyDestroy.invokeExact(registry) as Unit
        }
    }

    private fun core(name: String): MemorySegment = lib.find(name).orElseThrow()

    private fun roundtrip(queue: MemorySegment) {
        val sent = roundtripQueue.invokeExact(display, queue) as Int
        check(sent >= 0) { "wl_display_roundtrip_queue failed" }
    }

    private fun request(proxy: MemorySegment, opcode: Int, flags: Int = 0) {
        val _ = marshalPointer.invokeExact(proxy, opcode, MemorySegment.NULL, 0, flags, MemorySegment.NULL) as MemorySegment
    }

    private fun bind(arena: Arena, registry: MemorySegment, name: Int, iface: MemorySegment, ifaceName: String, version: Int): MemorySegment =
        marshalBind.invokeExact(registry, REGISTRY_BIND, iface, version, 0, name, arena.allocateFrom(ifaceName), version, MemorySegment.NULL) as MemorySegment

    /** Sets a listener of upcalls to the methods named in [events], in the order of the interface's events. */
    private fun listen(proxy: MemorySegment, arena: Arena, events: List<Pair<String, FunctionDescriptor>>) {
        val table = arena.allocate(ADDRESS, events.size.toLong())
        events.forEachIndexed { i, (method, descriptor) ->
            val handle = MethodHandles.lookup().findVirtual(XdgProbe::class.java, method, descriptor.toMethodType()).bindTo(this)
            table.setAtIndex(ADDRESS, i.toLong(), linker.upcallStub(handle, descriptor, arena))
        }
        val added = addListener.invokeExact(proxy, table, MemorySegment.NULL) as Int
        check(added == 0) { "wl_proxy_add_listener failed" }
    }

    // The upcalls. An exception thrown out of one ends the process, so each keeps its own.

    fun onGlobal(data: MemorySegment, registry: MemorySegment, name: Int, iface: MemorySegment, version: Int) {
        safely {
            when (iface.reinterpret(Long.MAX_VALUE).getString(0)) {
                "wl_compositor" -> compositorName = name
                "xdg_wm_base" -> {
                    wmBaseName = name
                    wmBaseVersion = version
                }
            }
        }
    }

    fun onGlobalRemove(data: MemorySegment, registry: MemorySegment, name: Int) {}

    fun onPing(data: MemorySegment, base: MemorySegment, serial: Int) {
        safely { val _ = marshalInt.invokeExact(base, WM_BASE_PONG, MemorySegment.NULL, 0, 0, serial) as MemorySegment }
    }

    fun onConfigure(data: MemorySegment, surface: MemorySegment, serial: Int) {
        configured = true
    }

    fun onToplevelConfigure(data: MemorySegment, toplevel: MemorySegment, width: Int, height: Int, states: MemorySegment) {}

    fun onClose(data: MemorySegment, toplevel: MemorySegment) {}

    fun onConfigureBounds(data: MemorySegment, toplevel: MemorySegment, width: Int, height: Int) {}

    fun onCapabilities(data: MemorySegment, toplevel: MemorySegment, array: MemorySegment) {
        safely {
            // struct wl_array { size_t size; size_t alloc; void *data; }
            val header = array.reinterpret(WL_ARRAY_SIZE)
            val bytes = header.get(JAVA_LONG, 0)
            val values = header.get(ADDRESS, 16).reinterpret(bytes)
            capabilities = XdgCapabilities.of(IntArray((bytes / Int.SIZE_BYTES).toInt()) { values.getAtIndex(JAVA_INT, it.toLong()) })
        }
    }

    private inline fun safely(block: () -> Unit) {
        try {
            block()
        } catch (failure: Throwable) {
            LoggerFactory.getLogger(XdgCapabilities::class.java).warn("A Wayland event could not be read", failure)
        }
    }

    private companion object {
        const val CAPABILITIES_SINCE = 5
        const val ROUNDTRIPS = 3
        const val MARSHAL_FLAG_DESTROY = 1
        const val WL_ARRAY_SIZE = 24L

        const val DESTROY = 0
        const val DISPLAY_GET_REGISTRY = 1
        const val REGISTRY_BIND = 0
        const val COMPOSITOR_CREATE_SURFACE = 0
        const val SURFACE_COMMIT = 6
        const val WM_BASE_GET_XDG_SURFACE = 2
        const val WM_BASE_PONG = 3
        const val XDG_SURFACE_GET_TOPLEVEL = 1
    }
}

/**
 * `xdg_wm_base`, `xdg_surface` and `xdg_toplevel` as libwayland's `struct wl_interface`, version 5, built in [arena].
 *
 * `struct wl_interface { const char *name; int version; int method_count; const struct wl_message *methods;
 * int event_count; const struct wl_message *events; }` and `struct wl_message { const char *name;
 * const char *signature; const struct wl_interface **types; }`.
 */
private class XdgInterfaces(private val arena: Arena, wlSurface: MemorySegment) {
    val wmBase: MemorySegment = arena.allocate(INTERFACE_SIZE, 8)
    val surface: MemorySegment = arena.allocate(INTERFACE_SIZE, 8)
    val toplevel: MemorySegment = arena.allocate(INTERFACE_SIZE, 8)

    init {
        fill(
            wmBase, "xdg_wm_base",
            requests = listOf(
                Message("destroy", ""),
                Message("create_positioner", "n"),
                Message("get_xdg_surface", "no", surface, wlSurface),
                Message("pong", "u"),
            ),
            events = listOf(Message("ping", "u")),
        )
        fill(
            surface, "xdg_surface",
            requests = listOf(
                Message("destroy", ""),
                Message("get_toplevel", "n", toplevel),
                Message("get_popup", "n?oo"),
                Message("set_window_geometry", "iiii"),
                Message("ack_configure", "u"),
            ),
            events = listOf(Message("configure", "u")),
        )
        fill(
            toplevel, "xdg_toplevel",
            requests = listOf(
                Message("destroy", ""),
                Message("set_parent", "?o", toplevel),
                Message("set_title", "s"),
                Message("set_app_id", "s"),
                Message("show_window_menu", "ouii"),
                Message("move", "ou"),
                Message("resize", "ouu"),
                Message("set_max_size", "ii"),
                Message("set_min_size", "ii"),
                Message("set_maximized", ""),
                Message("unset_maximized", ""),
                Message("set_fullscreen", "?o"),
                Message("unset_fullscreen", ""),
                Message("set_minimized", ""),
            ),
            events = listOf(
                Message("configure", "iia"),
                Message("close", ""),
                Message("configure_bounds", "4ii"),
                Message("wm_capabilities", "5a"),
            ),
        )
    }

    /** One message. [types] are the interfaces of its object and new_id arguments, in order, the rest null. */
    class Message(val name: String, val signature: String, vararg val types: MemorySegment)

    private fun fill(target: MemorySegment, name: String, requests: List<Message>, events: List<Message>) {
        target.set(ADDRESS, 0, arena.allocateFrom(name))
        target.set(JAVA_INT, 8, VERSION)
        target.set(JAVA_INT, 12, requests.size)
        target.set(ADDRESS, 16, messages(requests))
        target.set(JAVA_INT, 24, events.size)
        target.set(ADDRESS, 32, messages(events))
    }

    private fun messages(list: List<Message>): MemorySegment {
        val table = arena.allocate(MESSAGE_SIZE * list.size, 8)
        list.forEachIndexed { i, message ->
            val at = MESSAGE_SIZE * i
            val arguments = message.signature.count { it.isLetter() }
            val types = arena.allocate(ADDRESS, maxOf(arguments, 1).toLong())
            var next = 0
            for ((index, argument) in message.signature.filter { it.isLetter() }.withIndex()) {
                if (argument == 'o' || argument == 'n') {
                    message.types.getOrNull(next++)?.let { types.setAtIndex(ADDRESS, index.toLong(), it) }
                }
            }
            table.set(ADDRESS, at, arena.allocateFrom(message.name))
            table.set(ADDRESS, at + 8, arena.allocateFrom(message.signature))
            table.set(ADDRESS, at + 16, types)
        }
        return table
    }

    private companion object {
        const val VERSION = 5
        const val INTERFACE_SIZE = 40L
        const val MESSAGE_SIZE = 24L
    }
}
