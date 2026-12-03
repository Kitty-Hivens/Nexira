package dev.hivens.widget.api

import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ModuleWait
import kotlinx.coroutines.flow.StateFlow
import java.nio.file.Path

/**
 * The modules the host loads from its folder, as a module that lets the person manage them shows them: each one loaded,
 * waiting, off, refused or gone, and the switches that change them while the host runs. The host offers it under [API]
 * to the modules that declare they depend on it, and to no other, so a module that manages nothing cannot switch
 * another off.
 *
 * Every change reads the folder again, which opens and copies jars: call [setEnabled], [forget] and [reload] off the
 * event thread.
 */
interface ModuleList {
    /** One line per module, as the folder was read last. */
    val entries: StateFlow<List<ModuleEntry>>

    /** The folder the modules are read from. */
    val folder: Path

    /** Switches the module [id] on or off. One others require may be switched off: they wait until it is back. */
    fun setEnabled(id: String, enabled: Boolean)

    /** Forgets a module whose jar is gone, its line and its settings. Its widgets stay in the document. */
    fun forget(id: String)

    /** Reads the folder again: a jar added since is loaded, a replaced one afresh, one taken away leaves. */
    fun reload()

    companion object {
        /** The API a module depends on to be handed the list. */
        const val API: String = "kernel.modules"

        /** The version of [API] this kernel offers. */
        val VERSION: ApiVersion = ApiVersion(1, 0)
    }
}

/** One line of the module list. */
sealed interface ModuleEntry {
    /** Loaded and running. */
    data class Loaded(
        val id: String,
        val name: String,
        val file: Path,
        /** How many widget kinds it brought. */
        val kinds: Int,
        /** How many contributions of other kinds it brought. */
        val contributions: Int = 0,
        /** The names of the modules that stop when this one is switched off, since they require it. */
        val stops: List<String> = emptyList(),
    ) : ModuleEntry

    /** On, and waiting for what it requires, with every reason. Its widgets are kept, as those of a module that is off are. */
    data class Waiting(val id: String, val name: String, val file: Path, val reasons: List<ModuleWait>) : ModuleEntry

    /** Switched off. [crash] is the failure that switched it off, null when a person did. */
    data class Off(val id: String, val name: String, val file: Path, val crash: String?) : ModuleEntry

    /** A jar in the folder that is not a module the host can load, and why. */
    data class Refused(val file: Path, val reason: String) : ModuleEntry

    /** Remembered, with no jar in the folder any more. Its widgets are kept until it is forgotten. */
    data class Gone(val id: String) : ModuleEntry
}

/** What the person knows the module [id] by in this list, its id where the list has no line naming it. */
fun List<ModuleEntry>.nameOf(id: String): String = firstNotNullOfOrNull { entry ->
    when (entry) {
        is ModuleEntry.Loaded -> entry.name.takeIf { entry.id == id }
        is ModuleEntry.Waiting -> entry.name.takeIf { entry.id == id }
        is ModuleEntry.Off -> entry.name.takeIf { entry.id == id }
        is ModuleEntry.Refused, is ModuleEntry.Gone -> null
    }
} ?: id
