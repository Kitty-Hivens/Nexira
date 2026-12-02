package hivens.sky

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import hivens.background.api.BackgroundKeys
import hivens.look.motion.api.Motion
import hivens.places.api.PlacesKeys
import hivens.widget.api.WidgetRegistry
import hivens.widget.api.rememberScopedCommand
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.api.widgetLabel
import hivens.widget.model.Widget
import hivens.widget.model.WidgetKind
import hivens.pixel.ui.Wordmark

/** The widgets of this module, as the processor wrote them for the target built. */
internal expect val skyWidgets: WidgetRegistry

/** The navigation's own kind, whose module's words the sky reads its own names in. */
private val NAVIGATION = WidgetKind("sky.navigation")

/**
 * The sky over the scene as the composition's navigation: every place the modules brought, as stars by night and
 * islands by day, a press on one opening it. Its panels are ledges on the composition's board for the background's
 * snow. It holds still while the look holds ambient movement still. Stood over the background, filling the composition.
 */
@Widget(id = "sky.navigation", displayName = "widget.sky.navigation", enter = "none", needs = ["places.all", "places.open"])
@Composable
fun SkyNavigationWidget() {
    val views = rememberScopedSource(PlacesKeys.Places).valueOrNull().orEmpty()
    val open = rememberScopedCommand(PlacesKeys.Open) ?: return
    val board = rememberScopedSource(BackgroundKeys.Ledges).valueOrNull()
    val places = views.map { SkyPlace(it.id, widgetLabel(it.kind, it.label), it.group, it.hint) }
    val words = OWN_WORDS.associateWith { widgetLabel(NAVIGATION, it) }
    SkyNavigation(
        places,
        onOpen = { open(it) },
        words = { key -> words[key] ?: key },
        modifier = Modifier.fillMaxSize(),
        ledges = board,
        still = Motion.drift == null,
    )
}

/** The launcher's name in the pixel face, in the composition's top left corner. */
@Widget(id = "sky.wordmark", displayName = "widget.sky.wordmark", enter = "none")
@Composable
fun SkyWordmarkWidget() {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = constraints.maxHeight
        val margin = with(LocalDensity.current) { (height / 40).toDp() }
        Wordmark(height, Modifier.align(Alignment.TopStart).padding(margin))
    }
}

/** The sky's own words its navigation shows. */
private val OWN_WORDS = listOf(SkyWords.ARCA, SkyWords.SPECULUM, SkyWords.INCUS, SkyWords.PRAECO)
