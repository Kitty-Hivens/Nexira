package hivens.widget.api

import hivens.widget.model.ApiVersion
import hivens.widget.model.CommandKey
import hivens.widget.model.ScopeLevel
import hivens.widget.model.SourceKey
import hivens.widget.model.WidgetKind
import kotlinx.coroutines.CoroutineScope
import kotlin.reflect.KClass

/**
 * What a module answers: the source and command keys it brings, the level each lives
 * at, the factories that make them, and the services those factories are built on.
 *
 * The host asks every key contribution of every module the document names to
 * [declare] its keys once, before anything is drawn, and registers them beside its
 * own. A module the document does not name brings none, so its keys are absent and a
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
}

/** Declares a service of type [T]. See [ModuleKeys.service]. */
inline fun <reified T : Any> ModuleKeys.service(level: ScopeLevel, noinline make: (ServiceContext) -> T) =
    service(level, T::class, make)

/** What a level hands a module's service while making it. */
interface ServiceContext {
    /** The kind of level the service is made for. */
    val level: ScopeLevel

    /** Cancelled when that level's services close, so the work the service started stops with it. */
    val coroutineScope: CoroutineScope

    /**
     * The other services as every module sees them at that level: what modules declared
     * and the host types the host offers to every module alike.
     */
    val services: LevelServices
}

/**
 * A module compiled into the application rather than loaded from a jar. The host is
 * handed the ones its build carries and brings each in only when the document names
 * its [id]. It reaches no more of the host than a jar does.
 */
interface CompiledModule {
    /** Stable across versions, since the document names the module by it. */
    val id: String

    /** What a person is shown for it: a key into [strings], shown as written where they have no entry. */
    val name: String

    /** The module's words, per language, for what it shows a person, its [name] among them. */
    val strings: ModuleStrings get() = ModuleStrings.EMPTY

    /**
     * Its own version, with which it offers itself by its [id], so another module can require it
     * without an API of its own. Null where nothing requires it by its id.
     */
    val version: ApiVersion? get() = null

    /** The APIs it publishes for other modules to compile against, by API id. */
    val provides: Map<String, ApiVersion> get() = emptyMap()

    /**
     * What it does not run without, each at the version it is built against: the APIs of other
     * modules, and modules by their id. The host brings each in with it, named by the document or
     * not, and a module whose requirements are not there waits (see [hivens.widget.model.ModuleGraph]).
     */
    val requires: Map<String, ApiVersion> get() = emptyMap()

    /** What it makes use of where it is there and runs without, in the form of [requires]. Nothing is brought in for it. */
    val uses: Map<String, ApiVersion> get() = emptyMap()

    /**
     * The packages each API in [provides] lives in, by the same API id: what of the
     * application a jar that names the API is shown. An API in [provides] with no
     * packages here is one no jar could use, and the loader refuses a jar that requires it.
     */
    val apiPackages: Map<String, Set<String>> get() = emptyMap()

    /**
     * The kinds of contribution this module takes from the other modules, each an interface
     * in one of its APIs, the themes module's theme say. The host has the loader read them
     * beside the kinds the kernel declares ([ModuleContribution.kinds]) and hands what the
     * jars and the compiled modules brought in carry to the module, see [TakenContributions].
     * A jar that brings one names the API in its manifest, without which it cannot see the
     * interface.
     */
    val contributionKinds: List<Class<out ModuleContribution>> get() = emptyList()

    /**
     * What it adds. The host reads its [KeyContribution]s, and hands its contributions of
     * the kinds the compiled modules take to them through [TakenContributions] the way it
     * hands a jar's. Effects and particle fields come from jars only.
     */
    val contributions: List<ModuleContribution>

    /**
     * The widgets it brings. The host draws them after its own widgets and before any jar's, so
     * one of them cannot take a kind the host's own widgets hold, and names them in the module's
     * [strings]. A compiled module cannot be switched off, so its widgets are there whether the
     * document names the module or not: where its keys are not brought in, a widget that needs
     * one stands misplaced, as a jar's does. None by default.
     */
    val widgets: WidgetRegistry get() = NoWidgets

    /**
     * What it answers of its app sources before the host is up, for the window the launcher boots
     * in, or null where it answers nothing then. See [BootAnswers].
     */
    val boot: BootAnswers? get() = null
}

/** The widgets of a compiled module that brings none. */
private object NoWidgets : WidgetRegistry {
    override fun all(): Map<WidgetKind, WidgetDescriptor> = emptyMap()

    override fun get(kind: WidgetKind): WidgetDescriptor? = null
}
