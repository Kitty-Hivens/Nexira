package dev.hivens.decor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import dev.hivens.decor.api.ScreenEffect
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.module.api.ModuleSetting
import dev.hivens.module.api.ModuleValues
import dev.hivens.module.api.TakenContribution
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.nx.NxChoiceChip
import dev.hivens.ui.nx.NxSectionHeader
import dev.hivens.ui.nx.NxSlider
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.NxToggle
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxType
import dev.hivens.widget.model.Widget

/**
 * Every effect the modules brought with a switch, and under one that is on, what its module lets be set. What is listed
 * and what it is called is that module's. Nothing at all where no module brings one.
 */
@Widget(id = "bg.module.effects", displayName = "widget.bg.module.effects")
@Composable
fun EffectControlsWidget() {
    val effects = rememberScopedSource(DecorKeys.Effects).valueOrNull().orEmpty()
    if (effects.isEmpty()) return
    val settings = rememberScopedSource(DecorKeys.Settings).valueOrNull() ?: return
    val update = rememberScopedCommand(DecorKeys.UpdateSettings) ?: return
    val s = strings(DecorModule.id)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NxSectionHeader(s.text("decor.effects.title"))
        effects.forEach { taken ->
            Effect(taken, settings) { key, value -> update { it.with(taken.effectId, key, value) } }
        }
        if (effects.any { settings.isOn(it.effectId) }) {
            NxText(text = s.text("decor.effects.warning"), style = NxType.bodySmall, color = NxInk.quiet)
        }
    }
}

@Composable
private fun Effect(taken: TakenContribution<ScreenEffect>, settings: DecorSettings, onSet: (key: String, value: String) -> Unit) {
    val words = strings(taken.moduleId)
    val on = settings.isOn(taken.effectId)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        NxToggle(
            label           = words.text(taken.item.label),
            checked         = on,
            description     = words.text(taken.moduleName),
            accent          = NxColor.lead(),
            onCheckedChange = { onSet(ModuleSetting.RESERVED_ENABLED, ModuleValues.encode(it)) },
        )
        if (on) {
            val declared = remember(taken.item) { taken.item.settings }
            val values = ModuleValues(declared, settings.of(taken.effectId))
            declared.forEach { setting -> Setting(setting, values, words, onSet) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Setting(setting: ModuleSetting, values: ModuleValues, words: Strings, onSet: (key: String, value: String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (setting) {
            is ModuleSetting.Toggle -> NxToggle(
                label           = words.text(setting.label),
                checked         = values.toggle(setting.key),
                accent          = NxColor.lead(),
                onCheckedChange = { onSet(setting.key, ModuleValues.encode(it)) },
            )
            is ModuleSetting.Amount -> {
                val value = values.amount(setting.key)
                NxSlider(
                    label         = words.text(setting.label),
                    value         = value,
                    range         = setting.range,
                    valueText     = if (setting.percent) "${((value - setting.range.start) / (setting.range.endInclusive - setting.range.start) * 100).toInt()}%" else "%.2f".format(value),
                    onValueChange = { onSet(setting.key, ModuleValues.encode(it)) },
                    compact       = true,
                )
            }
            is ModuleSetting.Choice -> {
                val chosen = values.choice(setting.key)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NxSectionHeader(words.text(setting.label))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        setting.options.forEach { option ->
                            NxChoiceChip(words.text(option.label), chosen == option.id) { onSet(setting.key, option.id) }
                        }
                    }
                }
            }
        }
        setting.hint?.let { NxText(text = words.text(it), style = NxType.bodySmall, color = NxInk.quiet) }
    }
}
