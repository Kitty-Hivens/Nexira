package dev.hivens.look.manager.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The person's choice of look: a pack, the provider family for any axis they want otherwise, and how large all
 * of it is drawn. Every
 * setting of a provider, a dark and a light variant or a blur say, is the provider's own and not here.
 *
 * Each axis is answered by the provider of the first of these that names one which is there: the
 * family in [overrides] for the axis, the family [pack] names for it, the family the default pack
 * names for it, and the axis's base answers where none does. A pack or a family that is not there,
 * a module away say, stays chosen and is passed over until it is back.
 *
 * Made with [build] or changed with the `with` functions, never through a constructor, so a field a
 * later launcher adds leaves a module built against this one working.
 */
@Serializable
class LookChoice private constructor(
    /** The pack, by id. Null where none was chosen, which is the default pack. */
    val pack: String? = null,
    /** The provider family per axis the person chose apart from the pack, by axis id. */
    val overrides: Map<String, String> = emptyMap(),
    @SerialName("scale") private val storedScale: Int = USUAL_SCALE,
) {
    /**
     * How large the interface is drawn, in percent of its own size, on top of the scale the system gives the window.
     * Never under the first of [SCALES] nor over the last, whatever the file holds.
     */
    val scale: Int get() = storedScale.coerceIn(SCALES.first(), SCALES.last())

    /** This choice with [pack], null for the default pack. */
    fun withPack(pack: String?): LookChoice = LookChoice(pack, overrides, scale)

    /** This choice with [family] for [axis], or without a family of the person's own for it where [family] is null. */
    fun withOverride(axis: String, family: String?): LookChoice =
        LookChoice(pack, if (family == null) overrides - axis else overrides + (axis to family), scale)

    /** This choice drawn at [percent] of its size, see [scale]. */
    fun withScale(percent: Int): LookChoice = LookChoice(pack, overrides, percent)

    /**
     * What choosing [other] on top of this one gives: its pack where it names one, and its families over
     * these axis by axis. A subtree's look is the person's choice with the subtree's laid over it this way.
     * The [scale] stays this one's, since it is the window's and not a subtree's.
     */
    fun overlaidWith(other: LookChoice): LookChoice = LookChoice(other.pack ?: pack, overrides + other.overrides, scale)

    override fun equals(other: Any?): Boolean =
        other is LookChoice && other.pack == pack && other.overrides == overrides && other.scale == scale

    override fun hashCode(): Int = listOf(pack, overrides, scale).hashCode()

    override fun toString(): String = "LookChoice(pack=$pack, overrides=$overrides, scale=$scale)"

    /** Where [build] gathers a choice. */
    class Builder internal constructor() {
        /** See [LookChoice.pack]. */
        var pack: String? = null

        /** See [LookChoice.scale]. */
        var scale: Int = USUAL_SCALE

        private val overrides = LinkedHashMap<String, String>()

        /** [family] for [axis], apart from the pack. */
        fun override(axis: String, family: String) {
            overrides[axis] = family
        }

        internal fun choice() = LookChoice(pack, overrides.toMap(), scale)
    }

    companion object {
        /** The size the interface is designed at, in percent. */
        const val USUAL_SCALE: Int = 100

        /** The sizes a person is offered, in percent, the smallest first. */
        val SCALES: List<Int> = listOf(80, 90, USUAL_SCALE, 110, 125, 150)

        /** Nothing chosen: the default pack, no axis apart. */
        val DEFAULT: LookChoice = LookChoice()

        /** The choice [block] makes. */
        fun build(block: Builder.() -> Unit): LookChoice = Builder().apply(block).choice()
    }
}
