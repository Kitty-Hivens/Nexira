package dev.hivens.auth.smartycraft

import dev.hivens.accounts.api.AccountsApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.news.api.NewsApi
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.flowSource
import dev.hivens.services.find
import dev.hivens.smartycraft.api.SmartyCraftApi
import dev.hivens.smartycraft.api.SmartyCraftKeys
import dev.hivens.smartycraft.api.SmartyCraftStanding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What SmartyCraft alone has, as the application carries it: compiled in, and brought in by whatever requires [SmartyCraftApi.ID]. */
object SmartyCraftModule : CompiledModule {
    override val id: String = SmartyCraftApi.ID
    override val name: String = "smartycraft.name"
    override val strings: ModuleStrings = ModuleStrings.resources(SmartyCraftModule::class.java, SmartyCraftApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(SmartyCraftApi.ID to SmartyCraftApi.VERSION)

    // How a skin or a cape put on an account ended is said in the accounts' words, and the site's news is a channel.
    override val uses: Map<String, ApiVersion> = mapOf(AccountsApi.ID to AccountsApi.VERSION, NewsApi.ID to NewsApi.VERSION)

    override val contributions: List<ModuleContribution> = listOf(SmartyCraftKeysContribution, SmartyCraftNewsSource)
}

/**
 * What every account stood at as it was last signed in, in memory. The bridge says it with a sign-in and nowhere else,
 * so it is kept from there rather than asked for: another sign-in would end the session in hand.
 */
class SmartyCraftStandings {
    private val _all = MutableStateFlow<Map<String, SmartyCraftStanding>>(emptyMap())

    /** By the player's uuid without dashes. */
    val all: StateFlow<Map<String, SmartyCraftStanding>> = _all.asStateFlow()

    internal fun learned(uuid: String, standing: SmartyCraftStanding) = _all.update { it + (uuid to standing) }
}

internal object SmartyCraftKeysContribution : KeyContribution {
    override val id: String = "smartycraft.keys"
    override val label: String = "SmartyCraft"

    override fun declare(keys: ModuleKeys) {
        keys.source(SmartyCraftKeys.Standings, sample = { emptyMap() }) { app ->
            flowSource(app.services.find<SmartyCraftStandings>()?.all ?: MutableStateFlow(emptyMap()))
        }
    }
}
