package dev.hivens.module

/**
 * What a module says about itself, which is what makes it a module rather than a directory.
 *
 * A Gradle subproject that happens to be on the classpath declares nothing: whoever assembles it has to know what it
 * is for, what it answers and what it needs, and that knowledge lives nowhere. A module carries it, so a loader can
 * read a jar it has never seen and work out whether it can run and what it would answer.
 *
 * The vocabulary is a Linux distribution's, because the problem is the same one: [provides] is `provides=`, a name
 * somebody else can ask for, and [requires] is `depends=`. A contract is a name, a provider is a module that
 * provides it, and the loader binds one to the other. [uses] is the soft form: taken where it is there, done without
 * where it is not, which is what keeps an optional integration from dictating what must load.
 *
 * One field for a dependency and not two. Experimental had `requires` beside `extends`, where the second meant "I die
 * with my host". Everything that bought falls out of the first: what is not there does not load, so the cascade is
 * free, and a cycle is refused anyway. What is left of the difference is how a module is PRESENTED in a list, and
 * that belongs to whatever draws the list.
 */
data class ModuleManifest(
    /** Stable across versions, since everything that names this module names it by this. */
    val id: String,
    /** This module's own version, which has nothing to do with the versions in [provides]. */
    val version: ApiVersion,
    /** What a person is shown, or blank to be shown the id. Words, so a module brings its own translations. */
    val name: String = "",
    /**
     * The names this module answers to, each at the version it answers them at.
     *
     * A contract's name, for a provider. Its own id, for a module others depend on directly. A module that provides
     * nothing is one nothing can require, which is right for an assembly and wrong for anything else.
     */
    val provides: Map<String, ApiVersion> = emptyMap(),
    /** What it does not run without, at the version it was built against. */
    val requires: Map<String, ApiVersion> = emptyMap(),
    /** What it takes where it is there and does without where it is not. */
    val uses: Map<String, ApiVersion> = emptyMap(),
    /** The class a loader calls to start it, or blank for a module that only provides types to compile against. */
    val entry: String = "",
) {
    init {
        require(ID.matches(id)) { "a module id is lower case letters, digits, dots and dashes: '$id'" }
        requires.keys.intersect(uses.keys).let {
            require(it.isEmpty()) { "'$id' both requires and uses $it, and the two cannot both be true of one name" }
        }
    }

    /** This module as the graph reads it. The graph resolves names; the manifest only states them. */
    fun node(off: Boolean = false): ModuleNode = ModuleNode(
        id = id,
        offers = provides + (id to version),
        requires = requires,
        uses = uses,
        off = off,
    )

    private companion object {
        val ID = Regex("[a-z0-9][a-z0-9.-]*")
    }
}
