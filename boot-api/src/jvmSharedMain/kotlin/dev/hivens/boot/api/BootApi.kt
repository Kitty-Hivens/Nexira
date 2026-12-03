package dev.hivens.boot.api

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import dev.hivens.update.api.UpdateView
import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey

/**
 * The boot screen's API: what a module compiles against to draw the screen the launcher boots behind.
 *
 * The host reads [BootKeys.Screen] before the boot, from the modules the document names, and draws the screen it
 * answers over the page while the launcher boots. A document that names no module answering it boots behind the bare
 * page. Answered before the boot, so only a module compiled into the application brings one.
 */
object BootApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.boot"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. The
     * module builds stamp their manifests from the `nexira.bootApi` Gradle property, which a test holds equal to this.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}

/** The key the host reads the boot screen through, before the boot and at the app level. */
object BootKeys {
    const val SCREEN_ID: String = "boot.screen"

    /** The screen drawn while the launcher boots. */
    val Screen: SourceKey<BootScreen> = SourceKey(SCREEN_ID, ScopeLevel.App)
}

/**
 * A screen the launcher boots behind. The host draws the page under it, fades it in and out, holds it until the
 * launcher is up, and draws a failed boot itself, so a screen draws only the boot going well.
 */
interface BootScreen {
    /** Draws [progress] filling the space it is given, for the launcher [identity] names. Called every frame the boot moves. */
    @Composable
    fun Draw(progress: BootProgress, identity: BootIdentity)
}

/** The launcher a boot screen is drawn for: its [mark], line art in one colour, and its [name]. */
class BootIdentity(val mark: Painter, val name: String)

/**
 * How far the boot has come, as the host measures it.
 *
 * [fraction] runs from 0 to 1 and never back, smoothed so the line it is drawn as is never still and never ahead of
 * the boot by more than one step. [step] names the step under way in the person's words. Where this start waits for a
 * newer version of the launcher to come in, [update] is that update and [updateFraction] its share come in, smoothed
 * the same way, and [startNow] starts the launcher at once, leaving the update to go on in the background.
 */
class BootProgress(
    val fraction: Float,
    val step: String,
    val update: UpdateView?,
    val updateFraction: Float,
    val startNow: () -> Unit,
)
