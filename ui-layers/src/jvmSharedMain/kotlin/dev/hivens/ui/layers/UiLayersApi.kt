package dev.hivens.ui.layers

import dev.hivens.module.ApiVersion

/**
 * The layers API: what a module compiles against to draw something above a window.
 *
 * A module carries nothing but this library. It owns no key, keeps no setting and answers no contract
 * of its own, which is an ordinary shape for a module and the reason this has a version at all: the
 * eight names below carry behaviour, and a change to them breaks whatever was built on the old one.
 * Without an id and a version that break is silent, which is what a manifest exists to prevent.
 *
 * What it offers: [Layer] draws content above the window's own in the order the window keeps,
 * [AnchoredLayer] places such content against a control, [Modifier.layerBody] says which part of the
 * content is the layer itself rather than the window behind it, [Modifier.layerTrigger] marks the
 * control a layer was opened from so the keyboard goes back to it, [Modifier.persistentInput] keeps a
 * field's input session across a layer appearing, [WindowLayers] is the order of one window with
 * [DismissStack] for what Escape and back close, and [LayerHost] is the window root that draws it all.
 *
 * Where no [LayerHost] is mounted there is no order to stand in, and a modal [Layer] falls back to a
 * Compose popup over the whole window, which still blocks what is under it and hears Escape and back.
 * So a window assembled without the host still works, which is the behaviour a module that may be
 * absent has to have.
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the
 * loader refuses it where this launcher carries a version that does not serve that one.
 */
object UiLayersApi {
    /** What a manifest names this API by, and what a document names the module by to bring it in. */
    const val ID: String = "nexira.ui.layers"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a type.
     *
     * A module build stamps its manifest from the `nexira.uiLayersApi` Gradle property, which a test
     * holds equal to this.
     */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}
