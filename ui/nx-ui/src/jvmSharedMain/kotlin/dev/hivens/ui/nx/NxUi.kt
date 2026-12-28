package dev.hivens.ui.nx

import dev.hivens.module.ApiVersion

/**
 * The nx component library: the ready implementation of the nx look's components, for a module that
 * wants to draw with the same ones the launcher draws with.
 *
 * It owns no subject. It answers no key, keeps no setting and brings no widget, which is an ordinary
 * shape for a module and the reason this has a version at all. Eleven thousand lines of components
 * carry behaviour, and before this there was no id to name and no number to compare, so a change to
 * any of them broke whatever had been built on it with nothing in a manifest to have asked.
 *
 * What it draws with is the look's axes and nothing else: colour by role, motion by what is moving,
 * shape by what the corner belongs to, and the rest. It knows no theme and no provider, so a
 * component drawn from here is drawn under whatever look is around it, and under none it falls back
 * to each axis's base answers.
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the
 * loader refuses it where this launcher carries a version that does not serve that one.
 */
object NxUi {
    /**
     * What a manifest names this library by, and what a requirement names the module by.
     *
     * The module system calls every such name an API, meaning a name something can be required at a
     * version by. This library is not an API in the other sense this tree uses the word, the one an
     * `*-api` project carries: there is no contract here and nothing to implement, only components to
     * call. Hence the plain name.
     */
    const val ID: String = "nexira.nx.ui"

    /**
     * The version of this library. A minor step only adds a component or a parameter with a default.
     * A major step removes one or changes what it takes.
     *
     * A module build stamps its manifest from the `nexira.nxUiApi` Gradle property, which a test holds
     * equal to this.
     *
     * 2.0: [NxStandIn] stands for a wait, an emptiness and a failure alike, and the blocks that drew two of them apart are gone.
     * [ConfirmDialog] takes no colour for its action: what cannot be undone is asked about by [DestructiveConfirmDialog].
     *
     * 2.1: [NxField] takes the room inside it.
     *
     * 2.2: [NxRailItem] and [NxRailGlyph], an item of a rail, and [rememberWindowEdges], what the system keeps of the window.
     * `onKeyDown` reads a key for a jar of both platforms.
     *
     * 2.3: [NxModuleSetting], the control of a setting a module declares, and [NxPlayMark], the sign on a tile that starts
     * something. [FloatingRoom], what a list leaves under its last row for what floats over the window. [NxButton] keeps the
     * width of what its label turns into. [rememberMarkPainter], an application's mark.
     */
    val VERSION: ApiVersion = ApiVersion(2, 3)
}
