package dev.hivens.modules.declared

import dev.hivens.module.api.CompiledModule

/** The modules a build was made of: each names its [CompiledModule] object in [FILE], and whatever is on the class path is in. */
object DeclaredModules {
    /** The file a module compiled in names its object in, one to a line. Not a service of a `ServiceLoader`, which makes no object. */
    const val FILE: String = "META-INF/nexira/compiled-module"

    /**
     * Every module [loader] sees the declaration of, by their ids, since a class path promises no order. One that is
     * declared and cannot be made stops the start by its name.
     */
    fun of(loader: ClassLoader = checkNotNull(CompiledModule::class.java.classLoader)): List<CompiledModule> =
        loader.getResources(FILE).asSequence()
            .flatMap { file -> file.openStream().bufferedReader().use { it.readLines() } }
            .map(String::trim).filter(String::isNotEmpty).distinct()
            .map { name -> Class.forName(name, true, loader).getField("INSTANCE").get(null) as CompiledModule }
            .sortedBy { it.id }
            .toList()
}
