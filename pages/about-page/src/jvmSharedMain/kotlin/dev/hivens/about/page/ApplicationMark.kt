package dev.hivens.about.page

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.Dp
import dev.hivens.app.information.api.AppInformation
import dev.hivens.ui.nx.rememberMarkPainter
import dev.hivens.ui.theme.NxColor

/** The application's own mark, [size] wide, in the lead colour, so it follows a change of theme. Nothing where it has none. */
@Composable
internal fun ApplicationMark(size: Dp, contentDescription: String? = null) {
    val mark = AppInformation.found.mark ?: return
    Image(rememberMarkPainter(mark), contentDescription, Modifier.size(size), colorFilter = ColorFilter.tint(NxColor.lead()))
}
