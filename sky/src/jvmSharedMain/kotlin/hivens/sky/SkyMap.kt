package hivens.sky

import kotlin.math.min

/** A place the sky leads to: [id] the screen it opens, [label] its name as shown. */
data class SkyPlace(val id: String, val label: String)

/** A star of a constellation, at [x], [y] as shares of the sky's zone, standing for the place [place] if it names one. */
internal class Star(val x: Float, val y: Float, val place: String? = null)

/**
 * A constellation: the key of its [name] among the sky's words and its Latin [latin] name, the places it holds in the
 * order they are listed, its stars, the places' stars first, and the lines of its figure between them by index.
 */
internal class Constellation(
    val name: String,
    val latin: String,
    val stars: List<Star>,
    val lines: List<Pair<Int, Int>>,
) {
    val places: List<String> get() = stars.mapNotNull { it.place }
}

/** A floating island standing for [place], at [x], [y] as shares of the sky's zone, [half] art pixels to either side of its middle. */
internal class Island(val place: String, val x: Float, val y: Float, val half: Int)

/**
 * The sky's map: where every place stands by night and by day. Laid out in a zone of 16 by 9 in the middle of the
 * window, so a wide window keeps the figures together and the scene fills the sides.
 */
internal object SkyMap {
    val constellations: List<Constellation> = listOf(
        Constellation(
            SkyWords.ARCA, "Arca",
            listOf(
                Star(0.12f, 0.30f, "packs"), Star(0.27f, 0.30f, "catalogue"),
                Star(0.08f, 0.24f), Star(0.31f, 0.23f), Star(0.19f, 0.11f), Star(0.255f, 0.22f), Star(0.19f, 0.30f),
            ),
            listOf(2 to 0, 0 to 1, 1 to 3, 6 to 4, 4 to 5, 5 to 6),
        ),
        Constellation(
            SkyWords.SPECULUM, "Speculum",
            listOf(
                Star(0.45f, 0.13f, "profile"), Star(0.53f, 0.22f, "wardrobe"),
                Star(0.41f, 0.21f), Star(0.47f, 0.28f), Star(0.52f, 0.12f), Star(0.55f, 0.35f), Star(0.57f, 0.41f),
            ),
            listOf(0 to 4, 4 to 1, 1 to 3, 3 to 2, 2 to 0, 3 to 5, 5 to 6),
        ),
        Constellation(
            SkyWords.INCUS, "Incus",
            listOf(
                Star(0.72f, 0.16f, "settings"), Star(0.88f, 0.16f, "console"), Star(0.80f, 0.34f, "about"),
                Star(0.66f, 0.20f), Star(0.77f, 0.24f), Star(0.83f, 0.24f), Star(0.75f, 0.34f), Star(0.85f, 0.34f),
            ),
            listOf(3 to 0, 0 to 1, 1 to 5, 5 to 4, 4 to 3, 4 to 6, 5 to 7, 6 to 2, 2 to 7),
        ),
        Constellation(
            SkyWords.PRAECO, "Praeco",
            listOf(Star(0.36f, 0.42f, "news"), Star(0.31f, 0.45f), Star(0.40f, 0.38f), Star(0.43f, 0.33f), Star(0.41f, 0.47f)),
            listOf(1 to 0, 0 to 2, 2 to 3, 0 to 4),
        ),
    )

    val islands: List<Island> = listOf(
        Island("packs", 0.13f, 0.27f, 22), Island("catalogue", 0.30f, 0.36f, 18), Island("news", 0.45f, 0.18f, 14),
        Island("profile", 0.58f, 0.33f, 20), Island("wardrobe", 0.69f, 0.14f, 15), Island("settings", 0.79f, 0.31f, 21),
        Island("console", 0.92f, 0.17f, 14), Island("about", 0.90f, 0.44f, 13),
    )

    /**
     * The islands on a narrow screen, 4 by 3 and the like: three staggered rows, so the names under one row fall
     * between the landmarks of the next and not on them. Same order as [islands], each the same size.
     */
    val islandsNarrow: List<Island> = listOf(
        Island("packs", 0.32f, 0.30f, 22), Island("catalogue", 0.14f, 0.47f, 18), Island("news", 0.14f, 0.12f, 14),
        Island("profile", 0.68f, 0.30f, 20), Island("wardrobe", 0.50f, 0.12f, 15), Island("settings", 0.50f, 0.47f, 21),
        Island("console", 0.86f, 0.12f, 14), Island("about", 0.86f, 0.47f, 13),
    )

    /**
     * Where each constellation's figure starts on a narrow screen, as shares of the zone: two above, two below, each
     * keeping its shape and its size in art pixels. Same order as [constellations].
     */
    val anchorsNarrow: List<Pair<Float, Float>> = listOf(0.06f to 0.07f, 0.62f to 0.05f, 0.52f to 0.45f, 0.10f to 0.42f)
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

    /** The islands as laid out for this zone. */
    val islands: List<Island> get() = if (narrow) SkyMap.islandsNarrow else SkyMap.islands
}
