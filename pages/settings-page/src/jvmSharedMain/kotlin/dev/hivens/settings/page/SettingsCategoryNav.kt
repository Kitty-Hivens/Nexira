package dev.hivens.settings.page

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.icons.Symbol
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.hivens.ui.nx.NxNavRowContent
import dev.hivens.ui.theme.NxColor

/**
 * Vertical category nav for the two-column Settings layout. Renders
 * one row per [SettingsEntry]; the selected one takes the primary
 * fill, inactive rows sit on the section background tint and lift
 * slightly on hover. Click invokes [onSelect].
 *
 * Width is intentionally fixed (200.dp) -- not weight-based -- so
 * category labels don't reflow when the content side resizes.
 */
@Composable
internal fun SettingsCategoryNav(
    entries: List<SettingsEntry>,
    current: SettingsEntry,
    onSelect: (SettingsEntry) -> Unit,
    modifier: Modifier = Modifier,
    /** Takes the width it is given instead of a fixed column, for a window with no room beside it. */
    fill: Boolean = false,
) {
    Column(
        modifier = modifier
            .then(if (fill) Modifier else Modifier.width(200.dp).padding(end = 12.dp))
            .fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        entries.forEach { entry ->
            val isSelected = entry.id == current.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(NxShapes.card)
                    .background(
                        if (isSelected) NxColor.lead().copy(alpha = 0.18f)
                        else NxColor.page.copy(alpha = 0.0f),
                    )
                    .clickable { onSelect(entry) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NxNavRowContent(
                    icon = entry.icon,
                    label = entry.label(),
                    isSelected = isSelected,
                )
            }
        }
    }
}

/**
 * The categories as a row of pills along the top, for a window with no room for the column beside
 * the page. Scrolls sideways when they do not all fit, and the selected one keeps the accent wash
 * the column gives its row.
 */
@Composable
internal fun SettingsCategoryChips(
    entries: List<SettingsEntry>,
    current: SettingsEntry,
    onSelect: (SettingsEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        entries.forEach { entry ->
            val isSelected = entry.id == current.id
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (isSelected) NxColor.lead().copy(alpha = 0.22f)
                        else NxColor.wash(NxInk.quiet, 0.10f),
                    )
                    .clickable { onSelect(entry) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Symbol(
                    entry.icon,
                    contentDescription = null,
                    tint = if (isSelected) NxColor.lead() else NxInk.quiet,
                    size = 18.dp,
                )
                NxText(
                    entry.label(),
                    style = NxType.labelLarge,
                    color = if (isSelected) NxColor.lead() else NxInk.main,
                    maxLines = 1,
                )
            }
        }
    }
}
