package dev.hivens.packs.api

import kotlinx.serialization.Serializable

/**
 * Whether one optional mod of a pack is switched on, for one [PackInstance]. Nothing else of a build is switched, see
 * [BuildEntry.switchable].
 *
 * A list rather than a map keyed by [entryId], so the order a person put them in survives being written and
 * read back. Whoever shows them groups them by the category the manifest gives, and within a category the
 * order is the person's.
 */
@Serializable
data class ContentToggle(
    /**
     * What names the mod across builds: the key its source's manifest gives it, see [BuildEntry.key]. Named this
     * way so a choice survives the pack moving to another build rather than being orphaned when a versioned file
     * name changes. A value written when the name was the file's own is still read.
     */
    val entryId: String,
    val enabled: Boolean,
)
