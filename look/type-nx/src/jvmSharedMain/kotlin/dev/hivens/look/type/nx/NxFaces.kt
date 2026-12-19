package dev.hivens.look.type.nx

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily

/**
 * Bundled type. Both families ship inside the app under the SIL Open Font
 * License, so the UI renders identically on every machine instead of inheriting
 * whatever sans the OS happens to default to (which is also how a non-free
 * system font would otherwise leak into the look).
 *
 * - Roboto Flex: all UI text. Covers Latin, Cyrillic and Greek, so Russian
 *   and German render in the bundled face instead of falling back to a system
 *   font (Google Sans Flex was Latin-only). Its variable source is sliced to
 *   four static weights (400/500/600/700), subset to those scripts, at tooling
 *   time for predictable Skia rendering.
 * - JetBrains Mono: code / hex / console, the mono face, so call sites swap
 *   the platform-generic monospace for the bundled one.
 * - Noto Sans CJK: see [nexiraCjkFamily], for strings that come off the user's
 *   disk rather than from the app.
 */
@Composable
internal expect fun nexiraSansFamily(): FontFamily

@Composable
internal expect fun nexiraMonoFamily(): FontFamily

/** Reads the faces the interface is drawn in, where they are not read yet, so that no text waits for them. */
internal expect fun readFaces()

/**
 * The bundled CJK face, for text the app did not write: track titles, pack names,
 * file names. Roboto Flex is subset to Latin, Cyrillic and Greek, and a family
 * cannot borrow coverage from a sibling: Compose picks one face by weight and
 * style and never by what it contains, so a missing glyph leaves the bundle and
 * lands on whatever the host has, or on nothing. That is why this is a separate
 * family chosen per string by [needsCjkFace] and not another [Font] appended to
 * [nexiraSansFamily].
 *
 * It is the pan-CJK JP face, so it covers Japanese, Chinese in both scripts and
 * Korean with no missing glyph in any of them. Where regional forms diverge the
 * Japanese ones are drawn, which is right for the audience and visibly wrong for
 * Chinese (about one character in five). A second face fixes that when someone
 * needs it, without changing this arrangement. Latin, Greek and Cyrillic are
 * inside it too, because whatever family draws a string has to cover the whole
 * string, and a title mixes scripts more often than not.
 *
 * At 7.8 MB it is read the first time a string needs it. On a desktop that happens on
 * another thread, and the string is drawn in [nexiraSansFamily] until then.
 *
 * Regenerate with tools/fonts/regenerate.py.
 */
@Composable
internal expect fun nexiraCjkFamily(): FontFamily
