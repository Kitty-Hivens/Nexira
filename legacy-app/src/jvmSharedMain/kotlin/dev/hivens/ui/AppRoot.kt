package dev.hivens.ui

import dev.hivens.ui.host.hostService
import dev.hivens.ui.host.hostServiceOrNull
import dev.hivens.ui.host.levelService
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import coil3.ComponentRegistry
import coil3.SingletonImageLoader
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.ui.host.CompositionWindows
import dev.hivens.ui.layout.DocumentStore
import dev.hivens.ui.navigation.NavRequests
import dev.hivens.app.information.api.AppInformation
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.notices.api.Kind
import dev.hivens.ui.notifications.NotificationCenter
import dev.hivens.notices.api.Severity
import dev.hivens.pictures.PictureRechecks
import dev.hivens.pictures.pictureLoader
import dev.hivens.ui.pictures.WarmLibrary
import dev.hivens.themes.api.WallpaperTone
import dev.hivens.ui.widgets.ChildLevel
import dev.hivens.widget.model.Document
import dev.hivens.services.ScopeLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.Json
import okhttp3.Call
import dev.hivens.ui.widgets.modules.widgetWordsOf
import dev.hivens.widget.api.LocalWidgetWords
import dev.hivens.ui.widgets.modules.WidgetLabels
import dev.hivens.ui.widgets.modules.WidgetModules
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
fun AppRoot() {
    val dataDirectory: Path                    = hostService()
    val json: Json                             = hostService()
    // Smartycraft-routed Call.Factory for Coil's image fetcher. The
    // bypass / direct routing rule lives in Modules.kt alongside the
    // same rule for the Ktor HttpClientProvider; both must agree or
    // news / skin images would diverge from auth and protocol traffic
    // on the same host.
    val routingCallFactory: Call.Factory       = hostService()
    val appScope: CoroutineScope               = hostService()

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

    val store: DocumentStore = hostService()
    val document by store.document.collectAsState()
    val navRequests: NavRequests = levelService()

    // An interface of a shape this build no longer reads was deleted on the way in, and the standard one is drawn.
    val notifications: NotificationCenter = hostService()
    val s = nexiraStrings()
    LaunchedEffect(store) {
        if (!store.takeOutdatedNotice()) return@LaunchedEffect
        notifications.push(
            sourceKey = "interface-outdated",
            sender    = AppInformation.found.name,
            iconUrl   = null,
            severity  = Severity.Info,
            kind      = Kind.Sticky,
            title     = s.text("interfaceOutdatedReplaced"),
        )
    }

    val modules = hostServiceOrNull<WidgetModules>()
    // Names of a module's widgets in the person's language, which the editor panels read.
    val widgetModules = modules?.state?.collectAsState()?.value?.widgetModules.orEmpty()
    val widgetWords = remember(widgetModules) { widgetWordsOf(WidgetLabels { widgetModules[it] }) }
    // The composition the window draws: the one the document starts on, whatever it is named.
    // A document that starts on another one makes the level anew, so nothing of the old one
    // is read under the new name.
    val name = document.start
    key(name) {
    // The composition's level, around everything it draws, its residents and the editor among them.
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
    CompositionLocalProvider(LocalWidgetWords provides widgetWords) {
        Box(Modifier.fillMaxSize()) {
          AppLayout(composition = name)
        }
    }
    } // end ChildLevel(Composition)
    } // end key(name)
}
