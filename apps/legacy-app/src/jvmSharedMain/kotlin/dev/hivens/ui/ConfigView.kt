package dev.hivens.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import dev.hivens.widget.api.LocalDocument
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.NodePath
import dev.hivens.widget.model.NodeRoot

/**
 * The config [config] of the composition [name] in [document], in the layout that fits the area it is drawn in.
 * Nothing where the composition or the config is not in the document.
 *
 * A widget the composition has once stands as the same node wherever the config holds it. Which page shows is the
 * pages host's, a widget of the config like any other. The composition's residents stand over the config, whichever is
 * shown.
 */
@Composable
internal fun ConfigView(name: CompositionName, document: Document, config: ConfigId, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val composition = document.compositions[name] ?: return@BoxWithConstraints
        val layout = composition.configs[config]?.layoutFor(maxWidth.value, maxHeight.value)?.id ?: return@BoxWithConstraints
        CompositionLocalProvider(LocalDocument provides document) {
            SlotRenderer(NodePath(name, NodeRoot.Layout(config, layout)), Modifier.fillMaxSize())
            // Only where there are any: an empty slot over the whole window would be an empty place to drop into while
            // the editor arranges.
            if (composition.residents.widgets.isNotEmpty()) SlotRenderer(NodePath(name, NodeRoot.Residents), Modifier.fillMaxSize())
        }
    }
}
