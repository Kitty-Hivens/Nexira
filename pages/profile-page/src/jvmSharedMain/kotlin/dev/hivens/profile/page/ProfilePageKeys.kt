package dev.hivens.profile.page

import androidx.compose.runtime.Composable
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.profile.page.api.ProfilePage
import dev.hivens.services.get
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.flowSource
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.scope.SourceKey
import dev.hivens.scope.command
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import java.nio.file.Path

/**
 * What a skin is uploaded from the profile with: the launcher's data directory a
 * picked file with no path of its own is copied under, and the app's scope, which an upload outlives the page on.
 */
class ProfileSkins internal constructor(
    val dataDir: Path,
    val appScope: CoroutineScope,
)

/** The profile's own key to what its skin is uploaded with. This module declares and answers it, and no API names it. */
internal val ProfileSkinsSource: SourceKey<ProfileSkins> = SourceKey("profile.page.skins")

/** What the profile's skin is uploaded with, or null where this module is not brought in. */
@Composable
internal fun profileSkins(): ProfileSkins? = rememberScopedSource(ProfileSkinsSource).valueOrNull()

/**
 * The profile page's keys: what its skin is uploaded with, made from what the host offers, and the section the page shows, fresh on each visit of the page.
 */
internal object ProfilePageKeys : KeyContribution {
    override val id: String = "profile.page.keys"
    override val label: String = "Profile page"

    override fun declare(keys: ModuleKeys) {
        keys.source(ProfileSkinsSource) { app ->
            val services = app.services
            flowSource(MutableStateFlow(ProfileSkins(services.get<PlatformPaths>().dataDir, app.coroutineScope)))
        }
        keys.source(ProfileSelectionSource, sample = ::ProfileSelection) { flowSource(MutableStateFlow(ProfileSelection())) }
        keys.command(ProfilePage.Open) { composition -> command { composition.findCommand(PagesKeys.Show)?.run(Show(ProfilePage.Screen)) } }
    }
}
