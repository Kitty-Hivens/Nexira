package dev.hivens.profile.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.ProviderView
import dev.hivens.scope.SourceKey
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.services.ScopeLevel
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon

/**
 * Whose accounts the profile page shows. The nav writes it on a tap, and the surface and the sections read it. One per
 * page, made by the page's level, so a profile page kept in the history comes back on the provider it was left on.
 */
@Stable
internal class ProfileSelection {
    /** The key of the provider picked, or null while none was. */
    var picked by mutableStateOf<String?>(null)
}

internal val ProfileSelectionSource: SourceKey<ProfileSelection> = SourceKey("profile.category", ScopeLevel.Page)

/** The providers the page has a section for: every one a person can sign in with that has accounts. */
internal fun List<ProviderView>.withAccounts(): List<ProviderView> = filter { it.kind != ProviderView.OFFLINE }

/** The provider the page shows: the one picked, or else the one that is playing, or else the first there is. */
@Composable
internal fun shownProvider(selection: ProfileSelection?): ProviderView? {
    val providers = rememberScopedSource(AccountKeys.Providers).valueOrNull()?.withAccounts() ?: return null
    val playing = rememberSession()?.providerKey
    return providers.firstOrNull { it.key == selection?.picked } ?: providers.firstOrNull { it.key == playing } ?: providers.firstOrNull()
}

/** The provider of the page this is drawn on, see [shownProvider]. */
@Composable
internal fun shownProvider(): ProviderView? = shownProvider(rememberScopedSource(ProfileSelectionSource).valueOrNull())

/** What stands for a provider in the nav, by how one signs in with it. */
internal val ProviderView.icon: IconKey get() = if (kind == ProviderView.PASSWORD) NxIcon.AccountCircle else NxIcon.Public
