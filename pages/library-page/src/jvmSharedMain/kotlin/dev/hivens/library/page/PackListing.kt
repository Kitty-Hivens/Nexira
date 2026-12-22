package dev.hivens.library.page

import dev.hivens.packs.api.PackView

/** The sort orders of the packs. [label] is a localization key of this module. */
internal enum class PackOrder(val label: String) {
    Played("libraryOrderPlayed"),
    Name("libraryOrderName"),
    Playtime("libraryOrderPlaytime"),
    Added("libraryOrderAdded"),
}

/** Which of the packs are shown and in what order. Null leaves a question unasked. */
internal data class PackListing(
    val query: String = "",
    val origin: String? = null,
    val loader: String? = null,
    val order: PackOrder = PackOrder.Played,
)

/** The packs [listing] asks for. A query is looked for in a pack's name and at the head of its Minecraft version. */
internal fun List<PackView>.listed(listing: PackListing): List<PackView> {
    val query = listing.query.trim()
    val kept = filter { pack ->
        (listing.origin == null || pack.source.origin == listing.origin) &&
            (listing.loader == null || pack.loaderId == listing.loader) &&
            (query.isEmpty() || pack.name.contains(query, ignoreCase = true) || pack.gameVersion.orEmpty().startsWith(query))
    }
    val byName = compareBy(String.CASE_INSENSITIVE_ORDER, PackView::name)
    return kept.sortedWith(
        when (listing.order) {
            PackOrder.Played -> compareByDescending<PackView> { it.lastPlayedEpochSecond }.thenByDescending { it.createdAtEpochSecond }.then(byName)
            PackOrder.Name -> byName
            PackOrder.Playtime -> compareByDescending<PackView> { it.playtimeSeconds }.then(byName)
            PackOrder.Added -> compareByDescending<PackView> { it.createdAtEpochSecond }.then(byName)
        },
    )
}

/** The loader's id in one spelling, and `vanilla` for a pack that names none. */
internal val PackView.loaderId: String get() = loader?.takeIf { it.isNotBlank() }?.lowercase() ?: VANILLA

internal const val VANILLA = "vanilla"
