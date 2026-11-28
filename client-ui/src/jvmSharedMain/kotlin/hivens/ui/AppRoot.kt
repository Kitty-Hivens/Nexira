package hivens.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import coil3.ComponentRegistry
import coil3.SingletonImageLoader
import hivens.ui.background.BackgroundSettings
import hivens.ui.customization.CustomizationSettings
import hivens.ui.host.CompositionWindows
import hivens.ui.layout.DocumentStore
import hivens.ui.navigation.NavRequests
import hivens.config.Branding
import hivens.ui.i18n.nexiraStrings
import hivens.ui.notifications.Kind
import hivens.ui.notifications.NotificationCenter
import hivens.ui.notifications.Severity
import hivens.ui.pictures.PictureRechecks
import hivens.ui.pictures.WarmLibrary
import hivens.ui.pictures.pictureLoader
import hivens.themes.api.WallpaperTone
import hivens.ui.widgets.ChildLevel
import hivens.widget.model.Document
import hivens.widget.model.ScopeLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.Json
import okhttp3.Call
import hivens.ui.widgets.modules.LocalWidgetLabels
import hivens.ui.widgets.modules.ScreenEffectHost
import hivens.ui.widgets.modules.WidgetLabels
import hivens.ui.widgets.modules.WidgetModules
import org.koin.compose.getKoin
import org.koin.compose.koinInject
import java.nio.file.Path

/** The wallpaper behind the layout, which reports its tone upward. A host with no wallpaper draws nothing and reports none. */
@Composable
internal expect fun WallpaperLayer(
    settings: BackgroundSettings,
    mousePosProvider: () -> Offset,
    onTone: (WallpaperTone) -> Unit,
    onAudioVolume: (Float) -> Unit,
)

/**
 * The windows a composition owns, which [windows] has open: each a window of its own on a host that shows several,
 * or over the one window a phone has. Drawn inside the composition, so they go when it goes.
 */
@Composable
internal expect fun OwnedWindows(document: Document, windows: CompositionWindows)

/** The image decoders the host adds on top of the common ones. */
internal expect fun ComponentRegistry.Builder.addPlatformDecoders()

/**
 * The launcher's interface inside one window: its composition level, the wallpaper
 * and the layout.
 *
 * The composition's level is made here, around everything it draws. How it looks is
 * read through the sources like any widget reads it, and what the wallpaper shows is
 * told to the themes module through the inputs it keeps for the host, which decides the
 * dark scheme and the wallpaper theme from it.
 */
@Composable
fun AppRoot(
    customization: CustomizationSettings,
    onCustomizationChanged: (CustomizationSettings) -> Unit,
) {
    val dataDirectory: Path                    = koinInject()
    val json: Json                             = koinInject()
    // Smartycraft-routed Call.Factory for Coil's image fetcher. The
    // bypass / direct routing rule lives in Modules.kt alongside the
    // same rule for the Ktor HttpClientProvider; both must agree or
    // news / skin images would diverge from auth and protocol traffic
    // on the same host.
    val routingCallFactory: Call.Factory       = koinInject()
    val appScope: CoroutineScope               = koinInject()

    // Register the routing-aware Coil loader exactly once. setSafe is
    // idempotent (it no-ops once a loader exists), but allocating the factory
    // on every AppRoot recompose is wasted work and brushes against coil's
    // "called after the first get()" guard, so gate it behind remember. The
    // calculation runs synchronously in the composition pass -- before any
    // child image composable triggers a get(), which an effect would run after.
    @Suppress("RememberReturnType")
    remember(routingCallFactory) {
        SingletonImageLoader.setSafe { context ->
            pictureLoader(
                context   = context,
                directory = dataDirectory.resolve("cache").resolve("images"),
                calls     = routingCallFactory,
                rechecks  = PictureRechecks(appScope),
                // Pack descriptions carry rows of shields.io badges, and shields.io answers with SVG.
                decoders  = { addPlatformDecoders() },
            )
        }
    }

    WarmLibrary()

    val store: DocumentStore = koinInject()
    val document by store.document.collectAsState()
    val navRequests: NavRequests = koinInject()

    // An interface of a shape this build no longer reads was deleted on the way in, and the standard one is drawn.
    val notifications: NotificationCenter = koinInject()
    val s = nexiraStrings()
    LaunchedEffect(store) {
        if (!store.takeOutdatedNotice()) return@LaunchedEffect
        notifications.push(
            sourceKey = "interface-outdated",
            sender    = Branding.TITLE,
            iconUrl   = null,
            severity  = Severity.Info,
            kind      = Kind.Sticky,
            title     = s.text("interfaceOutdatedReplaced"),
        )
    }

    // What the person switched on to look through, if a module brought it. Read where the shell does,
    // so an effect switched on or a module switched off takes hold on the next frame.
    val modules = getKoin().getOrNull<WidgetModules>()
    val effects = modules?.state?.collectAsState()?.value?.effects.orEmpty()
    val effectSettings = modules?.settings?.collectAsState()?.value.orEmpty()
    // Names of a module's widgets in the person's language, which the editor panels read.
    val widgetModules = modules?.state?.collectAsState()?.value?.widgetModules.orEmpty()
    val widgetLabels = remember(widgetModules) { WidgetLabels { widgetModules[it] } }
    // The composition the window draws: the one the document starts on, whatever it is named.
    // A document that starts on another one makes the level anew, so nothing of the old one
    // is read under the new name.
    val name = document.start
    key(name) {
    // The composition's level, around everything it draws, the editor included.
    ChildLevel(ScopeLevel.Composition) {
    // What the document says of the composition, which the pages module starts it from and
    // the history module keeps its history by for the run.
    ProvideCompositionFacts(name, document)
    val show = rememberShow()
    // Out-of-composition navigation requests (notification actions, drivers) show their
    // pages the way the buttons of the interface do.
    LaunchedEffect(navRequests) {
        navRequests.requests.collect { show(it) }
    }
    CompositionLocalProvider(LocalWidgetLabels provides widgetLabels) {
    ScreenEffectHost(
        effects  = effects,
        settings = effectSettings,
    ) {
        Box(Modifier.fillMaxSize()) {
          AppLayout(
              composition            = name,
              customization          = customization,
              onCustomizationChanged = onCustomizationChanged,
          )

        }
    }
    }
    } // end ChildLevel(Composition)
    } // end key(name)
}
