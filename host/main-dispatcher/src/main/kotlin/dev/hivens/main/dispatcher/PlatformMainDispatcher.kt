package dev.hivens.main.dispatcher

import dev.hivens.platform.api.Platform
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.internal.MainDispatcherFactory
import kotlin.coroutines.CoroutineContext

/**
 * Makes [Platform.main] the `Dispatchers.Main` of kotlinx. Registered as a `MainDispatcherFactory` service.
 *
 * [Platform.found] is read at the first dispatch, not when kotlinx creates the dispatcher, because the first read
 * starts the windowing system and belongs on the process's main thread.
 */
@OptIn(InternalCoroutinesApi::class)
class PlatformMainDispatcherFactory : MainDispatcherFactory {
    override val loadPriority: Int = LOAD_PRIORITY

    override fun createDispatcher(allFactories: List<MainDispatcherFactory>): MainCoroutineDispatcher =
        PlatformMainDispatcher({ Platform.found })

    override fun hintOnError(): String = "Dispatchers.Main runs on Platform.main, so the assembly needs a platform provider"

    private companion object {
        /** Above kotlinx-coroutines-swing (0) and JavaFX (1), should either be on the class path. */
        const val LOAD_PRIORITY = 100
    }
}

/** Dispatches to [Platform.main]. The [immediate] variant runs in place when the caller is already on that thread. */
internal class PlatformMainDispatcher(
    platform: () -> Platform,
    private val runsInPlace: Boolean = false,
) : MainCoroutineDispatcher() {

    private val platform by lazy(platform)

    override val immediate: MainCoroutineDispatcher by lazy {
        if (runsInPlace) this else PlatformMainDispatcher({ this.platform }, runsInPlace = true)
    }

    override fun isDispatchNeeded(context: CoroutineContext): Boolean = !runsInPlace || !platform.onMain()

    override fun dispatch(context: CoroutineContext, block: Runnable) = platform.main.dispatch(context, block)

    override fun toString(): String = if (runsInPlace) "Dispatchers.Main.immediate (Platform.main)" else "Dispatchers.Main (Platform.main)"
}
