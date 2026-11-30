package hivens.ui.theme

import androidx.compose.runtime.ProvidableCompositionLocal

/** What is behind a plane, see [hivens.look.surface.api.Backdrop]. */
typealias Backdrop = hivens.look.surface.api.Backdrop

/** The plane content is drawn on, see [hivens.look.surface.api.Plane]. */
typealias Plane = hivens.look.surface.api.Plane

/** The plane content sits on, see [hivens.look.surface.api.LocalPlane]. Null outside a surface, where the window's own page is what content sits on. */
val LocalPlane: ProvidableCompositionLocal<Plane?> = hivens.look.surface.api.LocalPlane
