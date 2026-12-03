package dev.hivens.widget.api

import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.Composition
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey

/**
 * What every composition answers for the widgets drawn in it, whoever made it: the config it draws and the windows it
 * owns. The kernel's own keys rather than a module's, since every composition draws a config and can own a window, and
 * they name configs and compositions by id, so no widget needs a type of the host's to reach one.
 */
object CompositionKeys {
    /** The composition's name in the document. Provided to the composition's level by whoever draws it. */
    val Name = SourceKey<CompositionName>("composition.name", ScopeLevel.Composition)

    /** The config the document starts the composition on. Provided with [Name]. */
    val Start = SourceKey<ConfigId>("composition.start", ScopeLevel.Composition)

    /** The configs the document gives the composition, as the document changes. Provided with [Name]. */
    val Configs = SourceKey<Set<ConfigId>>("composition.configs", ScopeLevel.Composition)

    /** The composition's own record in the document, as the document changes. Provided with [Name]. */
    val Record = SourceKey<Composition>("composition.record", ScopeLevel.Composition)

    /** The config the composition draws now. */
    val Config = SourceKey<ConfigId>("composition.config", ScopeLevel.Composition)

    /**
     * Where the composition stands now, by id: the config it draws and the screen its pages show. A widget's condition
     * of where it is shown is read against it ([dev.hivens.widget.model.WidgetInstance.shownOn]). Provided by whoever draws
     * the composition, from what the module that shows its pages publishes.
     */
    val Where = SourceKey<Set<String>>("composition.where", ScopeLevel.Composition)

    /**
     * How the composition's slots are drawn while somebody arranges it, published by whoever does, an editor drawn in
     * it. Missing while nobody arranges. See [Arrangement].
     */
    val Arrangement = SourceKey<Arrangement>("composition.arrangement", ScopeLevel.Composition)

    /**
     * Where the composition's content stands, published by whatever draws it, the centre between a shell's rails say,
     * for what draws over the composition and keeps to it. Missing where nothing says, and then the whole window is
     * the content's.
     */
    val ContentPane = SourceKey<ContentPane>("composition.content.pane", ScopeLevel.Composition)

    /** The compositions shown in a window this composition opened, which go when it goes. */
    val Windows = SourceKey<Set<CompositionName>>("nav.windows", ScopeLevel.Composition)

    /**
     * Shows a composition of the document in a window this composition owns, a picker say, or brings the one it is
     * shown in to the front. The window goes when this composition goes, so nothing it opened is left behind with
     * nowhere to answer. One the document does not have opens nothing. A host with one window shows it over that
     * window instead. A window apart from any composition is [AppWindowKeys.Show]'s.
     */
    val ShowWindow = CommandKey<CompositionName>("nav.window.show", ScopeLevel.Composition)

    /** Closes a window this composition opened. */
    val CloseWindow = CommandKey<CompositionName>("nav.window.close", ScopeLevel.Composition)
}
