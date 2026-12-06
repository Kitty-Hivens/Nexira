package dev.hivens.module.api

import dev.hivens.module.ApiVersion

/**
 * A module compiled into the application rather than loaded from a jar. The host is
 * handed the ones its build carries and brings each in only when the document names
 * its [id]. It reaches no more of the host than a jar does.
 *
 * Nothing here says what a module is for. What it brings, it brings as contributions of kinds, and
 * a kind is read by whoever takes it: the widget kernel takes the widgets a module brings and the
 * keys it answers, the look manager takes an axis, a provider and a pack. So a launcher assembled
 * out of other parts than this one has modules all the same, and the contract does not grow a member
 * every time something new can be contributed.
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
     * not, and a module whose requirements are not there waits (see [dev.hivens.module.ModuleGraph]).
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
     * in one of its APIs, the themes module's theme say. The host has the loader read them beside
     * the kinds the parts of the launcher itself take, the widget kernel's among them, and hands
     * what the jars and the compiled modules brought in carry to the module, see
     * [TakenContributions]. A jar that brings one names the API in its manifest, without which it
     * cannot see the interface.
     */
    val contributionKinds: List<Class<out ModuleContribution>> get() = emptyList()

    /**
     * What it adds, every kind of contribution together: the keys it answers, the widgets it
     * brings, what it answers before the host is up, and the kinds another module's API declares.
     * The host reads the kinds it answers itself, and hands the rest to whichever module takes that
     * kind through [TakenContributions], the way it hands a jar's. A kind nothing takes is carried
     * for nobody and read by nobody.
     */
    val contributions: List<ModuleContribution>
}
