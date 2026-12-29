package dev.hivens.ui.nx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.hivens.module.api.ModuleSetting
import dev.hivens.module.api.ModuleValues
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxType

/**
 * The control of [setting], which a module declared: a switch, a slider or a row of choices, at what [values] hold of it.
 * [text] looks the module's own strings up, and [onSet] is handed the key of the setting and the value as it is stored.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NxModuleSetting(setting: ModuleSetting, values: ModuleValues, text: (key: String) -> String, onSet: (key: String, value: String) -> Unit) {
    if (setting is ModuleSetting.Toggle) {
        NxToggle(
            label           = text(setting.label),
            checked         = values.toggle(setting.key),
            description     = setting.hint?.let(text),
            accent          = NxColor.lead(),
            onCheckedChange = { onSet(setting.key, ModuleValues.encode(it)) },
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (setting) {
            is ModuleSetting.Toggle -> Unit
            is ModuleSetting.Amount -> {
                val value = values.amount(setting.key)
                NxSlider(
                    label         = text(setting.label),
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
                    NxSectionHeader(text(setting.label))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        setting.options.forEach { option ->
                            NxChoiceChip(text(option.label), chosen == option.id) { onSet(setting.key, option.id) }
                        }
                    }
                }
            }
        }
        setting.hint?.let { NxText(text = text(it), style = NxType.bodySmall, color = NxInk.quiet) }
    }
}
