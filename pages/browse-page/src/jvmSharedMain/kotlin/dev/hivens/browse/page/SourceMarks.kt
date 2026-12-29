package dev.hivens.browse.page

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.Dp
import dev.hivens.catalogue.api.SourceIcon
import dev.hivens.catalogue.api.SourceView
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol

/** What a source is called, in the words of the module that brings it. */
@Composable
fun sourceLabel(source: SourceView): String = strings(source.module).text(source.label)

/** What a source is called in a sentence, in the words of its module. */
@Composable
internal fun sourcePlace(source: SourceView): String = strings(source.module).text(source.place)

/**
 * A source's mark in [tint]: the icon it names, its own SVG, or the plain mark of a
 * source that names neither or whose SVG does not draw here.
 */
@Composable
internal fun SourceMark(icon: SourceIcon?, tint: Color, size: Dp, modifier: Modifier = Modifier, fill: Float = 0f) {
    val svg = (icon as? SourceIcon.Svg)?.let { svgPainter(it.markup) }
    if (svg != null) {
        Image(svg, contentDescription = null, colorFilter = ColorFilter.tint(tint), modifier = modifier.size(size))
    } else {
        Symbol(iconOf(icon), contentDescription = null, tint = tint, fill = fill, size = size, modifier = modifier)
    }
}

private fun iconOf(icon: SourceIcon?): IconKey = (icon as? SourceIcon.Named)?.let { IconKey.named(it.name) } ?: NxIcon.Language
