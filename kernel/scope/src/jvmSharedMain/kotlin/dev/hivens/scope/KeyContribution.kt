package dev.hivens.scope


import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.ModuleContribution
import dev.hivens.services.Offer
import dev.hivens.services.ServiceContext
import dev.hivens.services.SettingsDomain
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsStores
import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import kotlin.reflect.KClass

/**
 * What a module answers: the source and command keys it brings, the level each lives
 * at, the factories that make them, and the services those factories are built on.
 *
 * The host asks every key contribution of every module to
 * [declare] its keys once, before anything is drawn, and registers them beside its
 * own. The keys of a module that is not there are absent and a
 * widget that needs one stands misplaced. The keys themselves and the value types they
 * carry live in the module's own API artifact, which other modules compile against.
 *
 * Carried like any other contribution: a jar lists it as a service under this
 * interface's name, and a module compiled into the application hands it over in its
 * [CompiledModule.contributions].
 */
interface KeyContribution : ModuleContribution {
    /** Declares this module's keys and services into [keys]. Called once, and nothing is registered when it throws. */
    fun declare(keys: ModuleKeys)
}

/**
 * Where a [KeyContribution] declares what it answers. Nothing is registered until
 * [KeyContribution.declare] returns, and then all of it is, or none of it when one id
 * is already taken.
 */
interface ModuleKeys {
    /**
     * A source of [key] that each level of [key]'s kind makes with [factory] the first
     * time it is read there and disposes with the level. [sample] is display data for
     * the palette and the editor, never handed to a widget drawn for use.
     */
    fun <T> source(key: SourceKey<T>, sample: (() -> T)? = null, factory: SourceFactory<T>)

    /** A command of [key] that each level of [key]'s kind makes with [factory] the first time it is fired or asked for there. */
    fun <P> command(key: CommandKey<P>, factory: CommandFactory<P>)

    /**
     * A source of [key] that the owner of each level of its kind provides, a widget of
     * this module with [ProvideScoped] for instance. Declared so the editor knows where
     * it lives. Not for the app level, whose sources are made by a factory.
     */
    fun <T> owned(key: SourceKey<T>, sample: (() -> T)? = null)

    /** A command of [key] that the owner of each level of its kind provides. Not for the app level. */
    fun owned(key: CommandKey<*>)

    /**
     * The module's own settings, [domain], kept by the host in a file of its own: read through
     * [source] and changed through [update], both app keys of the module's own API. Every other
     * part of the module reaches the same value through the [SettingsStores] service.
     *
     * A domain id another module already declared refuses this module's keys, all of them, like
     * a key id already taken does.
     */
    fun <T : Any> settings(domain: SettingsDomain<T>, source: SourceKey<T>, update: CommandKey<SettingsChange<T>>)

    /**
     * Claims the entries [names] directly under the launcher's data directory, files or folders, for this module
     * alone, reached through [HostFiles.claimed]. Only an entry the host hands over from before the modules may be
     * claimed, a file an older build still reads say, and only by one module: a name the host keeps for itself, or
     * one another module claimed, refuses this module's keys, all of them, the way a settings domain already taken
     * does. A module keeps everything else in its own folder ([HostFiles.own]), which needs no claim.
     */
    fun files(vararg names: String) {}

    /**
     * A service of [type] made once per level of kind [level] by [make], the first time
     * something at or below such a level asks for it, and closed with that level when
     * it is [AutoCloseable]. At [ScopeLevel.App] it is one for the whole app. Factories
     * read it through [LevelContext.services].
     */
    fun <T : Any> service(level: ScopeLevel, type: KClass<T>, make: (ServiceContext) -> T)

    /**
     * The same, read by whom [offer] names besides this module, where a service declared without one is offered to every
     * module that depends on this one ([Offer.Dependents]). One that holds a secret is [Offer.Owner]'s.
     */
    fun <T : Any> service(level: ScopeLevel, type: KClass<T>, offer: Offer, make: (ServiceContext) -> T) = service(level, type, make)
}

/** Declares a service of type [T]. See [ModuleKeys.service]. */
inline fun <reified T : Any> ModuleKeys.service(level: ScopeLevel, noinline make: (ServiceContext) -> T) =
    service(level, T::class, make)

/** Declares a service of type [T] read by whom [offer] names. See [ModuleKeys.service]. */
inline fun <reified T : Any> ModuleKeys.service(level: ScopeLevel, offer: Offer, noinline make: (ServiceContext) -> T) =
    service(level, T::class, offer, make)

