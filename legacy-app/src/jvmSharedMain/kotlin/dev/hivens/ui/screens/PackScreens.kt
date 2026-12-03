package dev.hivens.ui.screens

import androidx.compose.runtime.Composable
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.launcher.sources.PackArtResolver
import dev.hivens.ui.activity.SelectionRegistry
import dev.hivens.ui.widgets.Sources
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import kotlinx.coroutines.CoroutineScope
import kotlin.reflect.KClass

/**
 * What the launcher's own parts that draw packs are made from, now that the pages of packs are modules of their own:
 * the packs and their pictures the warm-up reads, and the selection a pack's page hands the activity surface. One for
 * the app, read through [Sources.PackScreens] rather than the launcher's container, each member resolved by [resolve]
 * the first time a part takes it, so a test stands up only what the part it draws takes.
 */
internal class PackScreens(resolve: (KClass<*>) -> Any) : ScreenRoot(resolve) {
    val repo: IPackRepository by lazy { get<IPackRepository>() }
    val art: PackArtResolver by lazy { get<PackArtResolver>() }
    val selections: SelectionRegistry by lazy { get<SelectionRegistry>() }
}

/** The screens of packs' root, which only the launcher's own composition answers. */
@Composable
internal fun packScreens(): PackScreens =
    checkNotNull(rememberScopedSource(Sources.PackScreens).valueOrNull()) { "the screens of packs are drawn where nothing answers ${Sources.PackScreens.id}" }

/**
 * What one family of the launcher's screens is made from, each member resolved by [resolve] the first time a screen
 * takes it: the composition root of those screens, read through a host key rather than the launcher's container.
 */
internal abstract class ScreenRoot(private val resolve: (KClass<*>) -> Any) {
    protected inline fun <reified T : Any> get(): T = take(T::class) as T

    @PublishedApi
    internal fun take(type: KClass<*>): Any = resolve(type)
}

