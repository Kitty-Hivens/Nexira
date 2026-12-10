package fixture

import androidx.compose.runtime.Composable
import dev.hivens.module.api.ModuleSetting
import dev.hivens.widget.api.ScreenEffect
import dev.hivens.widget.api.ScreenEffectState

/** A screen effect carried by the fixture module, so the loader's tests can find one in a real jar. */
class FixtureEffect : ScreenEffect {

    override val id: String
        get() = when {
            System.getProperty(BLANK_ID) != null -> " "
            System.getProperty(SLASH_ID) != null -> "a/b"
            else -> EFFECT_ID
        }

    override val label: String = "fixture.label"

    override val settings: List<ModuleSetting>
        get() = when {
            System.getProperty(REPEATED_KEY) != null -> listOf(ModuleSetting.Toggle("flag", "fixture.flag"), ModuleSetting.Toggle("flag", "fixture.flag"))
            System.getProperty(RESERVED_KEY) != null -> listOf(ModuleSetting.Toggle(ModuleSetting.RESERVED_ENABLED, "fixture.flag"))
            else -> listOf(
                ModuleSetting.Toggle("flag", "fixture.flag"),
                ModuleSetting.Amount("amount", "fixture.amount", default = 0.25f),
            )
        }

    @Composable
    override fun Apply(state: ScreenEffectState, content: @Composable () -> Unit) = content()

    companion object {
        const val EFFECT_ID = "fixture.effect"

        /** Set, the effect names itself with nothing, as a hand written one might. */
        const val BLANK_ID = "fixture.effectBlankId"

        /** Set, the effect names itself with a slash, which the stored choices are keyed by. */
        const val SLASH_ID = "fixture.effectSlashId"

        /** Set, the effect declares one setting key twice. */
        const val REPEATED_KEY = "fixture.effectRepeatedKey"

        /** Set, the effect declares the key the launcher keeps for itself. */
        const val RESERVED_KEY = "fixture.effectReservedKey"
    }
}
