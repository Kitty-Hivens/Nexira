package dev.hivens.ui.screens

import kotlin.reflect.KClass

/**
 * What one family of the launcher's screens is made from, each member resolved by [resolve] the first time a screen
 * takes it: the composition root of those screens, read through a host key rather than the launcher's container.
 */
internal abstract class ScreenRoot(private val resolve: (KClass<*>) -> Any) {
    protected inline fun <reified T : Any> get(): T = take(T::class) as T

    @PublishedApi
    internal fun take(type: KClass<*>): Any = resolve(type)
}

