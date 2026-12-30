package dev.hivens.accounts

import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** What the person chose about their accounts. */
@Serializable
data class AccountSettings(
    /** The provider whose account fronts the launcher, or null for the order of the providers. */
    val face: String? = null,
    /** Whether a sign-in keeps its account. */
    val remember: Boolean = true,
) {
    /**
     * Without the choice of [provider], where it is the one chosen. The choice would outlive its account otherwise, and
     * decide who fronts the launcher again the moment that provider is signed in to.
     */
    fun releasing(provider: String): AccountSettings = if (face == provider) copy(face = null) else this
}

/**
 * [AccountSettings] in `settings/accounts.json`.
 *
 * Both were fields of the launcher's one settings file, where a build from before the move still reads them, so they are
 * written there too, and a choice such a build made there is taken back.
 */
object AccountSettingsDomain : SettingsDomain<AccountSettings>("accounts", AccountSettings.serializer()) {
    private const val FACE = "preferredFaceProvider"
    private const val REMEMBER = "saveCredentials"

    override fun defaults(): AccountSettings = AccountSettings()

    override fun imported(legacy: JsonObject, current: AccountSettings?): AccountSettings? {
        if (FACE !in legacy && REMEMBER !in legacy) return null
        val base = current ?: defaults()
        return AccountSettings(
            face = if (FACE in legacy) (legacy[FACE] as? JsonPrimitive)?.contentOrNull else base.face,
            remember = (legacy[REMEMBER] as? JsonPrimitive)?.booleanOrNull ?: base.remember,
        )
    }

    override fun mirrored(value: AccountSettings): Map<String, JsonElement> =
        mapOf(FACE to (value.face?.let(::JsonPrimitive) ?: JsonNull), REMEMBER to JsonPrimitive(value.remember))
}

/** The module's own keys of [AccountSettings], in no API: a reader has `accounts.remember`, and who plays is `accounts.playAs`. */
internal object AccountSettingsKeys {
    val Settings: SourceKey<AccountSettings> = SourceKey("accounts.settings", ScopeLevel.App)
    val Update: CommandKey<SettingsChange<AccountSettings>> = CommandKey("accounts.settings.update", ScopeLevel.App)
}
