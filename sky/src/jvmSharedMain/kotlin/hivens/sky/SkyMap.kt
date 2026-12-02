package hivens.sky

import kotlin.math.min

/**
 * A place the sky leads to: [id] what opens it, [label] its name as shown, [group] the places it is gathered with into
 * one constellation (see [SkyGroups]), [hint] what its island's landmark pictures (see [SkyLandmarks]).
 */
data class SkyPlace(val id: String, val label: String, val group: String = "", val hint: String? = null)

/** The groups the sky gathers places by, each drawn as a constellation of its own. A place of another group stands as a lone star. */
object SkyGroups {
    /** Playing: the packs and where new ones come from. The Ark. */
    const val PLAY: String = "play"

    /** The player: who they are and how they look. The Mirror. */
    const val PLAYER: String = "player"

    /** The launcher itself: its settings, its console, about it. The Anvil. */
    const val LAUNCHER: String = "launcher"

    /** What is new. The Herald. */
    const val NEWS: String = "news"
}

/** The landmarks the sky's islands can carry, by the hint a place gives. A place with another hint, or none, gets a cairn. */
object SkyLandmarks {
    const val COTTAGES: String = "cottages"
    const val MARKET: String = "market"
    const val NOTICEBOARD: String = "noticeboard"
    const val FLAG_HOUSE: String = "flag-house"
    const val MANNEQUIN: String = "mannequin"
    const val SMITHY: String = "smithy"
    const val TERMINAL: String = "terminal"
    const val LIGHTHOUSE: String = "lighthouse"
}

/** A star of a constellation, at [x], [y] as shares of the sky's zone, standing for the [slot]th place of its group if it has a slot. */
internal class Star(val x: Float, val y: Float, val slot: Int? = null)

/**
 * A constellation: the [group] whose places it holds, the key of its [name] among the sky's words and its Latin [latin]
 * name, its stars, the places' stars first, and the lines of its figure between them by index.
 */
internal class Constellation(
    val group: String,
    val name: String,
    val latin: String,
    val stars: List<Star>,
    val lines: List<Pair<Int, Int>>,
)

/** Where a floating island stands: at [x], [y] as shares of the sky's zone, [half] art pixels to either side of its middle. */
internal class Island(val x: Float, val y: Float, val half: Int)

/**
 * The sky's map: the figures of the constellations and where islands stand. Laid out in a zone of 16 by 9 in the middle
 * of the window, so a wide window keeps the figures together and the scene fills the sides.
 */
internal object SkyMap {
    val constellations: List<Constellation> = listOf(
        Constellation(
            SkyGroups.PLAY, SkyWords.ARCA, "Arca",
            listOf(
                Star(0.12f, 0.30f, 0), Star(0.27f, 0.30f, 1),
                Star(0.08f, 0.24f), Star(0.31f, 0.23f), Star(0.19f, 0.11f), Star(0.255f, 0.22f), Star(0.19f, 0.30f),
            ),
            listOf(2 to 0, 0 to 1, 1 to 3, 6 to 4, 4 to 5, 5 to 6),
        ),
        Constellation(
            SkyGroups.PLAYER, SkyWords.SPECULUM, "Speculum",
            listOf(
                Star(0.45f, 0.13f, 0), Star(0.53f, 0.22f, 1),
                Star(0.41f, 0.21f), Star(0.47f, 0.28f), Star(0.52f, 0.12f), Star(0.55f, 0.35f), Star(0.57f, 0.41f),
            ),
            listOf(0 to 4, 4 to 1, 1 to 3, 3 to 2, 2 to 0, 3 to 5, 5 to 6),
        ),
        Constellation(
            SkyGroups.LAUNCHER, SkyWords.INCUS, "Incus",
            listOf(
                Star(0.72f, 0.16f, 0), Star(0.88f, 0.16f, 1), Star(0.80f, 0.34f, 2),
                Star(0.66f, 0.20f), Star(0.77f, 0.24f), Star(0.83f, 0.24f), Star(0.75f, 0.34f), Star(0.85f, 0.34f),
            ),
            listOf(3 to 0, 0 to 1, 1 to 5, 5 to 4, 4 to 3, 4 to 6, 5 to 7, 6 to 2, 2 to 7),
        ),
        Constellation(
            SkyGroups.NEWS, SkyWords.PRAECO, "Praeco",
            listOf(Star(0.36f, 0.42f, 0), Star(0.31f, 0.45f), Star(0.40f, 0.38f), Star(0.43f, 0.33f), Star(0.41f, 0.47f)),
            listOf(1 to 0, 0 to 2, 2 to 3, 0 to 4),
        ),
    )

    /** Where the stars of places no constellation holds stand, alone, as shares of the zone. */
    val lone: List<Pair<Float, Float>> = listOf(0.62f to 0.44f, 0.96f to 0.40f, 0.04f to 0.44f, 0.64f to 0.06f, 0.24f to 0.48f, 0.96f to 0.06f)

    /** Where islands stand, taken by the places in their order. */
    val islands: List<Island> = listOf(
        Island(0.13f, 0.27f, 22), Island(0.30f, 0.36f, 18), Island(0.45f, 0.18f, 14),
        Island(0.58f, 0.33f, 20), Island(0.69f, 0.14f, 15), Island(0.79f, 0.31f, 21),
        Island(0.92f, 0.17f, 14), Island(0.90f, 0.44f, 13),
    )

    /**
     * The islands on a narrow screen, 4 by 3 and the like: three staggered rows, so the names under one row fall
     * between the landmarks of the next and not on them. Same order as [islands], each the same size.
     */
    val islandsNarrow: List<Island> = listOf(
        Island(0.32f, 0.30f, 22), Island(0.14f, 0.47f, 18), Island(0.14f, 0.12f, 14),
        Island(0.68f, 0.30f, 20), Island(0.50f, 0.12f, 15), Island(0.50f, 0.47f, 21),
        Island(0.86f, 0.12f, 14), Island(0.86f, 0.47f, 13),
    )

    /**
     * Where each constellation's figure starts on a narrow screen, as shares of the zone: two above, two below, each
     * keeping its shape and its size in art pixels. Same order as [constellations].
     */
    val anchorsNarrow: List<Pair<Float, Float>> = listOf(0.06f to 0.07f, 0.62f to 0.05f, 0.52f to 0.45f, 0.10f to 0.42f)
}

/**
 * Which place stands where: the places of a constellation's group take its place stars in their order, a place left
 * over or of a group no constellation holds stands as a lone star, and the places take the islands in their order.
 */
internal class SkyChart(places: List<SkyPlace>) {
    private val placed: List<List<SkyPlace?>>
    val lone: List<SkyPlace>
    val islands: List<SkyPlace> = places.take(SkyMap.islands.size)

    init {
        val left = places.toMutableList()
        placed = SkyMap.constellations.map { c ->
            val group = places.filter { it.group == c.group }.toMutableList()
            c.stars.map { star ->
                star.slot?.let { group.removeFirstOrNull() }?.also { left.remove(it) }
            }
        }
        lone = left.take(SkyMap.lone.size)
    }

    /** The place standing at star [k] of constellation [i], if one does. */
    fun place(i: Int, k: Int): SkyPlace? = placed[i][k]

    /** The places constellation [i] holds, in its stars' order. */
    fun placesOf(i: Int): List<SkyPlace> = placed[i].filterNotNull()

    /** Whether constellation [i] holds any place at all, and so is drawn. */
    fun shows(i: Int): Boolean = placed[i].any { it != null }
}

/**
 * The sky's zone in a window [width] by [height] in any unit: its left edge and its width, as tall as the window. A
 * window narrower than 16 by 10 is [narrow], and the sky lays itself out for it instead of squeezing the wide layout.
 */
internal class Zone(width: Float, val height: Float) {
    val width: Float = min(width, height * 16f / 9f)
    val left: Float = (width - this.width) / 2f
    val narrow: Boolean = width < height * 1.6f

    /** How wide a 16 by 9 zone of this height would be, the width the wide layout's shapes are measured against. */
    val wide: Float = height * 16f / 9f

    fun x(share: Float): Float = left + share * width
    fun y(share: Float): Float = share * height

    /** Where islands stand in this zone. */
    val islands: List<Island> get() = if (narrow) SkyMap.islandsNarrow else SkyMap.islands
}
