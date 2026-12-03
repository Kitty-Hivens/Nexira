package dev.hivens.services

import dev.hivens.widget.model.ScopeLevel
import kotlinx.coroutines.CoroutineScope
import kotlin.reflect.KClass

/**
 * Declares the services of [owner] into [services], each made by a maker that reads the others by type: how the host
 * writes down what it is made of, part by part, the engine's and the interface's, each a function over this.
 *
 * A service is offered to [Offer.Owner] unless it says otherwise, since what the host declares is its own until it
 * offers it. Nothing is made here: a service is made the first time something asks for it, or at start where it is
 * eager (see [ContributedServices.start]).
 */
@HostApi
class Declarations(
    @PublishedApi internal val services: ContributedServices,
    @PublishedApi internal val owner: String,
) {
    /** One [T] for the whole app, made by [make]. See [ContributedServices.declare] for the rest. */
    inline fun <reified T : Any> single(
        offer: Offer = Offer.Owner,
        eager: Boolean = false,
        noinline close: ((T) -> Unit)? = null,
        noinline make: Maker.() -> T,
    ) = at(ScopeLevel.App, offer, eager, close, make)

    /** One [T] per level of kind [level], made by [make] and closed with that level. */
    inline fun <reified T : Any> at(
        level: ScopeLevel,
        offer: Offer = Offer.Owner,
        eager: Boolean = false,
        noinline close: ((T) -> Unit)? = null,
        noinline make: Maker.() -> T,
    ) = declare(T::class, level, offer, eager, close, make)

    /** [at] for a [type] named at run time. */
    fun <T : Any> declare(
        type: KClass<T>,
        level: ScopeLevel,
        offer: Offer,
        eager: Boolean,
        close: ((T) -> Unit)?,
        make: Maker.() -> T,
    ) = services.declare(level, type, owner, offer, eager, close) { context -> Maker(context).make() }
}

/** What a maker reads while it makes its service: the others by type, the level it makes it for and that level's scope. */
class Maker(
    /** The level the service is made for, as its maker sees it. */
    val context: ServiceContext,
) {
    /** The service of [T]. Throws [NoSuchElementException] where there is none to be had. */
    inline fun <reified T : Any> get(): T = context.services.get(T::class)

    /** The service of [T], or null where there is none to be had. */
    inline fun <reified T : Any> find(): T? = context.services.find(T::class)

    /** The service of [type], for a type named at run time. Throws [NoSuchElementException] where there is none. */
    fun <T : Any> get(type: KClass<T>): T = context.services.get(type)

    /** The service of [type], or null where there is none to be had. */
    fun <T : Any> find(type: KClass<T>): T? = context.services.find(type)

    /** Cancelled when the level's services close, so the work the service starts stops with it. */
    val scope: CoroutineScope get() = context.coroutineScope
}

/** Declares the services [block] writes down into this, on behalf of [owner]. */
@HostApi
fun ContributedServices.declare(owner: String, block: Declarations.() -> Unit) = Declarations(this, owner).block()
