package dev.hivens.packs.api

/** Work that rewrites a pack's files. While it goes on the pack is not launched and other work on it is refused. */
enum class InstanceWork {
    /** Moving to another build, forward or back, including a rollback to a snapshot. */
    Update,

    /** Putting the installed build's files back as the pack describes them. */
    Repair,

    /** Undoing an update a crash interrupted, at startup. */
    Recovery,

    /** Replacing individual mods or resource packs with newer builds. */
    ContentUpdate,

    /** Putting a project from the catalogue into the pack, with what it requires. */
    ContentInstall,

    /** Removing the pack and its files. */
    Delete,
}
