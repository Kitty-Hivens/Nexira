package dev.hivens.module.api

/**
 * Has a module compiled into the build in for a module that opens another's contribution: its keys, its services and
 * its settings domains, with those of what it requires ([CompiledModule.requires]). A host whose modules are all in
 * from the start only answers whether it is, and one that brings them in as they are asked for does it here.
 *
 * A service the host offers every module alike. Nothing is brought in before the host is up. A module in stays in for
 * as long as the app level lives. Safe to call from any thread, and quick for a module already in.
 */
fun interface BringIn {
    /**
     * True where the compiled module [moduleId] is in afterwards. False where the build carries no compiled module of
     * that id, something it requires is not in, or the host refused its keys, which the log says. A module refused once
     * is not tried again.
     */
    fun bringIn(moduleId: String): Boolean
}
