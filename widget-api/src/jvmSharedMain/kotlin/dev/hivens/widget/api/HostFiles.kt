package dev.hivens.widget.api

import java.nio.file.Path

/**
 * The files a module keeps under the launcher's data directory, as the host hands each module its own: a folder of
 * its own, the entries directly under the data directory it claimed ([ModuleKeys.files]), a file a build from before
 * the modules still reads say, and the host's files from before the modules that a module reads what it carries over
 * from. A module reaches no other module's files and none of the host's through it.
 *
 * A service the host offers every module alike, each its own.
 */
interface HostFiles {
    /** This module's own folder, for what it keeps that no build before it read. Made the first time something is written into it. */
    val own: Path

    /**
     * The entry [name] directly under the data directory, a file or a folder, which this module claimed. Throws for a
     * name it did not claim.
     */
    fun claimed(name: String): Path

    /**
     * The host's file [name] from before the modules, to read what a module carries over from it, or null where the
     * host keeps no such file to hand over. Read only: nothing is written through it.
     */
    fun carried(name: String): Path?

    /**
     * Writes [content] to [file] whole or leaves the file as it was, and makes the folders it lacks. Throws where it
     * could not, and for a [file] outside [own] and the entries this module claimed, a link that leads out of them
     * included.
     */
    fun publish(file: Path, content: String)

    /** Runs [block], a save, where the host runs its own: off the event thread and one after another. [what] names it in the log. */
    fun write(what: String, block: () -> Unit)

    /**
     * Tells the host that [file] was written by a newer build and is read and never written this session, so the
     * person can be told that what they change in it is not kept. [name] is what the person is told the file as: a key
     * into this module's words.
     */
    fun newerBuild(file: Path, name: String)
}
