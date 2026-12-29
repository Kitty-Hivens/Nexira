package dev.hivens.ui

import androidx.compose.runtime.Composable
import dev.hivens.launcher.legacy.RetiredClientAdopter
import dev.hivens.launcher.legacy.RetiredClientScanner
import dev.hivens.launcher.legacy.RetiredDataSweeper
import dev.hivens.ui.legacy.RetiredClientsGate
import dev.hivens.ui.screens.ScreenRoot
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.flowSource
import dev.hivens.services.get
import dev.hivens.scope.hostServices
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.scope.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.reflect.KClass

/** What the reminder about the retired server path's clients is made from: what it finds, adopts and sweeps. */
internal class RetiredParts(resolve: (KClass<*>) -> Any) : ScreenRoot(resolve) {
    val gate: RetiredClientsGate by lazy { get<RetiredClientsGate>() }
    val scanner: RetiredClientScanner by lazy { get<RetiredClientScanner>() }
    val adopter: RetiredClientAdopter by lazy { get<RetiredClientAdopter>() }
    val sweeper: RetiredDataSweeper by lazy { get<RetiredDataSweeper>() }

    /** The app's scope: a sweep outlives the reminder that started it. */
    val appScope: CoroutineScope by lazy { get<CoroutineScope>() }
}

/** The keys only the desktop answers, which its host registers beside the launcher's own. */
internal object DesktopSources {
    val Retired = SourceKey<RetiredParts>("desktop.retired")
}

/** Opens the retired clients' reminder, which the button of its notice runs. */
internal val ShowRetiredClients: CommandKey<Unit> = CommandKey("desktop.retired.show")

/** Registers the desktop's keys into [registry], each answered by the root of its kind the app level's services hold. */
internal fun registerDesktopSources(registry: SourceRegistry) {
    registry.registerFactory(DesktopSources.Retired) { app -> flowSource(MutableStateFlow(app.hostServices.get<RetiredParts>())) }
}

/** The retired clients' root, which only the launcher's own composition answers. */
@Composable
internal fun retiredParts(): RetiredParts =
    checkNotNull(rememberScopedSource(DesktopSources.Retired).valueOrNull()) { "the retired clients are drawn where nothing answers ${DesktopSources.Retired.id}" }
