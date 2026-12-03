package dev.hivens.profile.page

import androidx.compose.runtime.Composable
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.services.get
import dev.hivens.wardrobe.page.skins.SkinManager
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import java.nio.file.Path

/**
 * What the profile's skin is drawn and uploaded with: the skins the wardrobe keeps, the launcher's data directory a
 * picked file with no path of its own is copied under, and the app's scope, which an upload outlives the page on.
 */
class ProfileSkins internal constructor(
    val skins: SkinManager,
    val dataDir: Path,
    val appScope: CoroutineScope,
)

/** The profile's own key to what its skin is drawn with. This module declares and answers it, and no API names it. */
internal val ProfileSkinsSource: SourceKey<ProfileSkins> = SourceKey("profile.page.skins")

/** What the profile's skin is drawn with, or null where this module or the wardrobe it reads the skins of is not brought in. */
@Composable
internal fun profileSkins(): ProfileSkins? = rememberScopedSource(ProfileSkinsSource).valueOrNull()

/**
 * The profile page's keys: what its skin is drawn with, made from the wardrobe's skins and what the host offers under
 * its engine API, and the section the page shows, fresh on each visit of the page.
 */
internal object ProfilePageKeys : KeyContribution {
    override val id: String = "profile.page.keys"
    override val label: String = "Profile page"

    override fun declare(keys: ModuleKeys) {
        keys.source(ProfileSkinsSource) { app ->
            val services = app.services
            flowSource(MutableStateFlow(ProfileSkins(services.get(), services.get<PlatformPaths>().dataDir, app.coroutineScope)))
        }
        keys.source(ProfileSelectionSource, sample = ::ProfileSelection) { flowSource(MutableStateFlow(ProfileSelection())) }
    }
}
