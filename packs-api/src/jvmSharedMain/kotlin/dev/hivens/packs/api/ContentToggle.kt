package dev.hivens.packs.api

import kotlinx.serialization.Serializable

/**
 * Whether one piece of a pack's optional content is switched on, for one [PackInstance]: a mod, a shader pack,
 * a resource pack, a config, whatever the pack's own manifest offers as a choice.
 *
 * A list rather than a map keyed by [entryId], so the order a person put them in survives being written and
 * read back. Whoever shows them groups them by the category the manifest gives, and within a category the
 * order is the person's.
 */
@Serializable
data class ContentToggle(
    /**
     * What names the entry across builds: the key its source's manifest gives a mod, an asset's destination,
     * or whatever that manifest files it under. Named this way so a choice survives the pack moving to another
     * build rather than being orphaned when a versioned file name changes. A value written when the name was
     * the file's own is still read.
     */
    val entryId: String,
    val enabled: Boolean,
)
