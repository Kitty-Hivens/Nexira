package dev.hivens.settings.page

import dev.hivens.console.api.ConsoleKeys
import dev.hivens.widget.api.rememberCommand
import dev.hivens.widget.api.rememberSource
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxChoiceChip
import dev.hivens.ui.nx.NxColorField
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxSection
import dev.hivens.ui.nx.NxSlider
import dev.hivens.ui.nx.NxSwitch
import dev.hivens.ui.nx.NxToggle
import dev.hivens.ui.surface.NxCard
import dev.hivens.ui.icons.NxIcon
import dev.hivens.console.page.nexiraBrailleFamily
import dev.hivens.console.api.ConsoleSettings
import dev.hivens.console.api.FilterRule
import dev.hivens.console.api.HighlightRule
import kotlin.math.roundToInt
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status

/**
 * Settings > Console. Reads and writes through the console's own keys, over the host's one store,
 * so an edit here reaches a console that is already open instead of waiting for
 * it to be reopened -- and a switch flipped in that console's gear no longer
 * writes a startup copy back over the rules added here.
 *
 * Carries Display (font / wrap / gutter / timestamps / buffer), severity
 * Colours, user highlight + filter rules, and the empty-state art manager --
 * all on the same [settings] value. Composes nx-ui primitives only.
 */
@Composable
internal fun ConsoleSection() {
    val s = strings(SettingsPageModule.ID)
    val settings by rememberSource(ConsoleKeys.Settings)
    val store = rememberCommand(ConsoleKeys.UpdateSettings)
    var artDraft by rememberSaveable { mutableStateOf("") }
    fun update(next: ConsoleSettings) = store(next)

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        NxSection(s.text("consoleSecDisplay")) {
            NxSlider(
                label         = s.text("consoleSecFontSize"),
                value         = settings.fontSize.toFloat(),
                range         = ConsoleSettings.MIN_FONT_SIZE.toFloat()..ConsoleSettings.MAX_FONT_SIZE.toFloat(),
                valueText     = "${settings.fontSize} sp",
                onValueChange = { update(settings.copy(fontSize = it.roundToInt())) },
                keyStep       = 1f,
            )
            NxToggle(s.text("consoleSecWrap"), settings.wrapText) { update(settings.copy(wrapText = it)) }
            NxToggle(s.text("consoleSecGutter"), settings.showGutterStrip) { update(settings.copy(showGutterStrip = it)) }
            NxToggle(s.text("consoleSecTimestamps"), settings.showTimestamps) { update(settings.copy(showTimestamps = it)) }
            NxSlider(
                label         = s.text("consoleSecBuffer"),
                value         = settings.maxInMemoryLines.toFloat(),
                range         = ConsoleSettings.MIN_IN_MEMORY_LINES.toFloat()..ConsoleSettings.MAX_IN_MEMORY_LINES.toFloat(),
                valueText     = "${settings.maxInMemoryLines}",
                onValueChange = { update(settings.copy(maxInMemoryLines = it.roundToInt())) },
                keyStep       = 100f,
            )
        }

        NxSection(s.text("consoleSecColors")) {
            ConsoleColorRow(s.text("consoleSecColorInfo"), settings.infoColor, s.text("consoleSecColorAuto")) { update(settings.copy(infoColor = it)) }
            ConsoleColorRow(s.text("consoleSecColorWarn"), settings.warnColor, s.text("consoleSecColorAuto")) { update(settings.copy(warnColor = it)) }
            ConsoleColorRow(s.text("consoleSecColorError"), settings.errorColor, s.text("consoleSecColorAuto")) { update(settings.copy(errorColor = it)) }
            NxText(
                text  = s.text("consoleSecApplyNote"),
                style = NxType.bodySmall,
                color = NxInk.quiet,
            )
        }

        NxSection(s.text("consoleSecHighlightRules")) {
            settings.highlightRules.forEachIndexed { i, rule ->
                HighlightRuleCard(
                    rule     = rule,
                    onChange = { changed -> update(settings.copy(highlightRules = settings.highlightRules.mapIndexed { j, r -> if (j == i) changed else r })) },
                    onDelete = { update(settings.copy(highlightRules = settings.highlightRules.filterIndexed { j, _ -> j != i })) },
                )
            }
            if (settings.highlightRules.isEmpty()) EmptyRulesHint(s.text("consoleSecRulesEmpty"))
            NxButton(
                label   = s.text("consoleSecAddRule"),
                onClick = { update(settings.copy(highlightRules = settings.highlightRules + HighlightRule())) },
                style   = NxButtonStyle.Secondary,
                icon    = NxIcon.Add,
                compact = true,
            )
        }

        NxSection(s.text("consoleSecFilterRules")) {
            settings.filterRules.forEachIndexed { i, rule ->
                FilterRuleCard(
                    rule     = rule,
                    onChange = { changed -> update(settings.copy(filterRules = settings.filterRules.mapIndexed { j, r -> if (j == i) changed else r })) },
                    onDelete = { update(settings.copy(filterRules = settings.filterRules.filterIndexed { j, _ -> j != i })) },
                )
            }
            if (settings.filterRules.isEmpty()) EmptyRulesHint(s.text("consoleSecRulesEmpty"))
            NxButton(
                label   = s.text("consoleSecAddRule"),
                onClick = { update(settings.copy(filterRules = settings.filterRules + FilterRule())) },
                style   = NxButtonStyle.Secondary,
                icon    = NxIcon.Add,
                compact = true,
            )
        }

        NxSection(s.text("consoleSecArt")) {
            settings.customArt.forEachIndexed { i, art ->
                ArtCard(
                    art      = art,
                    onDelete = { update(settings.copy(customArt = settings.customArt.filterIndexed { j, _ -> j != i })) },
                )
            }
            if (settings.customArt.isEmpty()) EmptyRulesHint(s.text("consoleSecArtEmpty"))
            ArtAdder(
                draft       = artDraft,
                onDraft     = { artDraft = it },
                onAdd       = {
                    val a = artDraft.trim('\n')
                    if (a.isNotBlank()) { update(settings.copy(customArt = settings.customArt + a)); artDraft = "" }
                },
                addLabel    = s.text("consoleSecArtAdd"),
                placeholder = s.text("consoleSecArtPaste"),
            )
        }
    }
}

/** Severity colour row: a label and a library [NxColorField]; the auto label clears
 *  the override back to the theme default. The label column is pinned because the
 *  field fills its row, and a label left to take the remainder is measured at zero.
 *  No vertical padding of its own, so the rows keep the section's toggle rhythm. */
@Composable
private fun ConsoleColorRow(label: String, hex: String?, autoLabel: String, onChange: (String?) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        NxText(
            text       = label,
            color      = NxInk.main,
            fontWeight = FontWeight.Medium,
            maxLines   = 1,
            overflow   = TextOverflow.Ellipsis,
            modifier   = Modifier.width(64.dp),
        )
        NxColorField(
            hex           = hex,
            onValueChange = onChange,
            onClear       = { onChange(null) },
            clearLabel    = autoLabel,
            modifier      = Modifier.weight(1f),
        )
    }
}

@Composable
private fun HighlightRuleCard(rule: HighlightRule, onChange: (HighlightRule) -> Unit, onDelete: () -> Unit) {
    val s = strings(SettingsPageModule.ID)
    NxCard {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NxSwitch(checked = rule.enabled, onCheckedChange = { onChange(rule.copy(enabled = it)) })
                NxField(rule.pattern, { onChange(rule.copy(pattern = it)) }, s.text("consoleSecRulePattern"), Modifier.weight(1f))
                NxIconButton(NxIcon.Delete, null, onDelete, tint = NxColor.status(Status.Error))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NxChoiceChip(s.text("consoleSecRegex"), rule.regex) { onChange(rule.copy(regex = !rule.regex)) }
                NxColorField(hex = rule.colorHex, onValueChange = { onChange(rule.copy(colorHex = it.orEmpty())) }, modifier = Modifier.weight(1f))
                NxChoiceChip(s.text("consoleSecBold"), rule.bold) { onChange(rule.copy(bold = !rule.bold)) }
            }
        }
    }
}

@Composable
private fun FilterRuleCard(rule: FilterRule, onChange: (FilterRule) -> Unit, onDelete: () -> Unit) {
    val s = strings(SettingsPageModule.ID)
    NxCard {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NxSwitch(checked = rule.enabled, onCheckedChange = { onChange(rule.copy(enabled = it)) })
            NxField(rule.pattern, { onChange(rule.copy(pattern = it)) }, s.text("consoleSecRulePattern"), Modifier.weight(1f))
            NxChoiceChip(s.text("consoleSecRegex"), rule.regex) { onChange(rule.copy(regex = !rule.regex)) }
            NxIconButton(NxIcon.Delete, null, onDelete, tint = NxColor.status(Status.Error))
        }
    }
}

@Composable
private fun EmptyRulesHint(text: String) {
    NxText(
        text,
        style    = NxType.bodySmall,
        color    = NxInk.quiet,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun ArtCard(art: String, onDelete: () -> Unit) {
    NxCard {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment     = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Rendered in the Braille font (DejaVu Sans) so Braille previews aren't tofu;
            // no wrap + horizontal scroll keeps wide pictures intact, ellipsis caps height.
            NxText(
                text     = art,
                style    = TextStyle(fontFamily = nexiraBrailleFamily(), fontSize = 11.sp, lineHeight = 12.sp),
                color    = NxInk.quiet,
                softWrap = false,
                maxLines = 10,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).heightIn(max = 140.dp).horizontalScroll(rememberScrollState()),
            )
            NxIconButton(NxIcon.Delete, null, onDelete, tint = NxColor.status(Status.Error))
        }
    }
}

@Composable
private fun ArtAdder(
    draft: String,
    onDraft: (String) -> Unit,
    onAdd: () -> Unit,
    addLabel: String,
    placeholder: String,
) {
    NxCard {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NxField(
                value         = draft,
                onValueChange = onDraft,
                placeholder   = placeholder,
                singleLine    = false,
                modifier      = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                textStyle     = TextStyle(fontFamily = nexiraBrailleFamily(), fontSize = 12.sp, color = NxInk.main),
            )
            NxButton(label = addLabel, onClick = onAdd, style = NxButtonStyle.Secondary, icon = NxIcon.Add, compact = true)
        }
    }
}
