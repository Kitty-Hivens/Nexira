package dev.hivens.ui.customization

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * What {configDir}/customization.json holds, which builds before the left rail kept
 * its selection in its own props wrote and nothing writes now: how the rail drew its
 * selection. Read once, as the rail's defaults of it ([dev.hivens.ui.widgets.shell.railProps]),
 * so a choice made before stays where the rail's record says nothing of its own.
 *
 * Default state is a no-op: every field is null or its plain value, so a person who
 * never chose sees the rail as declared.
 *
 * Reduce motion is not among them: it is the nx motion provider's own setting, which
 * reads a choice an older build left in this file once and keeps it from then on.
 *
 * An accent override used to live here too, pasting a hex over the theme's colour
 * after the theme was built. Nothing wrote it, and the theme now owns its colours
 * outright, so there is no later step for it to paste into.
 *
 * A glass-intensity multiplier used to live here too. It scaled the tint helper
 * every screen mixed its own planes with -- so it moved thirty places and none of
 * the library's own surfaces -- and no screen ever wrote it: it was reachable only
 * by hand-editing this file. Those thirty places name their colour directly now.
 *
 * A global density multiplier went the same way. It multiplied the density the
 * window already carries, which the compositor sets, so it was a second answer to
 * a question the system had answered, and nothing ever wrote it either. The axis
 * actually in use is per widget: content scales to the footprint the layout gave
 * it, in [dev.hivens.ui.widgets.AdaptiveWidget]. A future per-widget property could
 * hand a widget its own density, which is a different thing from a window-wide
 * zoom. What a global control would want is the font scale, which the shell
 * deliberately passes through untouched.
 */
@Serializable
data class CustomizationSettings(
    /**
     * How the active item in the left navigation rail is highlighted.
     * [NavSelectionStyle.Pill] (default) keeps the original Material capsule
     * behind the icon; the other variants change only the selection
     * decoration, never the rail's geometry or spacing.
     */
    @SerialName("navSelectionStyle")
    val navSelectionStyleWire: String = NavSelectionStyle.Pill.name,
    /**
     * Optional hex color for the nav selection decoration and the active
     * icon. Null keeps the theme's lead colour, so it tracks the theme by default.
     */
    val navSelectionAccent: String? = null,
    /**
     * When true, unselected nav entries render the outlined icon variant and
     * only the active entry stays filled -- a lighter rail. Off keeps every
     * icon filled (the original look).
     */
    val navSelectionOutlineIcons: Boolean = false,
    /**
     * Whether nav entries show the interaction highlight (the hover/press state
     * layer). On (default) keeps the Material feedback; off renders a clean rail
     * where the active item is marked only by [navSelectionStyle] -- a natural
     * fit for the minimal LeftBar / Dot / None selections.
     */
    val navHoverHighlight: Boolean = true,
) {
    /**
     * The selection this build understands, or the default when the file names
     * one it does not.
     *
     * Stored as a string rather than the enum for the reason the layout format
     * already gives about itself: a constant a newer build added has to either
     * throw here or be guessed at, and both cost the user the choice they made.
     * Throwing reset the whole record and the first toggle wrote the reset back;
     * coercing kept the record and replaced the field. A string is carried
     * through verbatim, so the value survives a launch of a build that predates
     * it.
     */
    val navSelectionStyle: NavSelectionStyle get() = parseNavSelectionStyle(navSelectionStyleWire)

    fun withNavSelectionStyle(style: NavSelectionStyle): CustomizationSettings =
        copy(navSelectionStyleWire = style.name)
}

/** Case and surrounding space are forgiven: this file is editable by hand. */
fun parseNavSelectionStyle(value: String): NavSelectionStyle =
    NavSelectionStyle.entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
        ?: NavSelectionStyle.Pill

/**
 * Decoration drawn behind / around the active left-rail icon. Shape-only --
 * the rail geometry and spacing are unchanged; each variant just renders the
 * selection differently. [Square] follows the button corner;
 * [None] shows selection through the icon tint alone.
 */
@Serializable
enum class NavSelectionStyle { Pill, Square, Circle, LeftBar, Dot, None }
