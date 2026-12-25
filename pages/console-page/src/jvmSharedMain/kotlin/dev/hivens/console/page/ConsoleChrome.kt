package dev.hivens.console.page

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.console.api.ConsoleSettings
import dev.hivens.i18n.api.Strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.persistentInput
import dev.hivens.ui.nx.NxBasicTextField
import dev.hivens.ui.nx.NxContextMenu
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxMenuItem
import dev.hivens.ui.nx.NxSteadyText
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.Status

// What stands around the log: its head, the search and the command line. The log alone is in the mono face, and all of this
// is set as the rest of the launcher is.

private val FONT_SIZES = listOf(11, 12, 14)

/** One level of the log in the head: whether its lines are shown, and how many there are where that is worth saying. */
internal class Level(val label: String, val accent: Color, val shown: Boolean, val count: Int?, val onShow: (Boolean) -> Unit)

/**
 * The head of the console: what log it is ([lead]), the levels, how much there is, and what can be done with it. The three
 * wrap apart where they do not fit one line, as do the levels, so all of them are seen on a phone. The controls scroll
 * where they are wider than a line of their own.
 */
@Composable
internal fun ConsoleHead(
    strings: Strings,
    lead: (@Composable () -> Unit)?,
    levels: List<Level>,
    /** What the log shows, whose numbers are of one moment. The buffer itself may be a snapshot further. */
    lines: LineModels,
    historyOffset: Int,
    settings: ConsoleSettings,
    onSettings: (ConsoleSettings) -> Unit,
    searching: Boolean,
    onSearch: () -> Unit,
    onSave: () -> Unit,
    onCopyAll: () -> Unit,
    /** Null for a log out of a file, which has no buffer to empty. */
    onClear: (() -> Unit)?,
) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            lead?.invoke()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                levels.forEach { LevelChip(it) }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (lines.totalCount > 0) {
                NxText(linesOf(strings, lines.filteredCount, lines.totalCount, historyOffset), style = NxType.labelLarge, color = NxInk.quiet, maxLines = 1)
                Spacer(Modifier.width(8.dp))
            }
            FontSize(settings.fontSize.coerceIn(ConsoleSettings.MIN_FONT_SIZE, ConsoleSettings.MAX_FONT_SIZE)) { onSettings(settings.copy(fontSize = it)) }
            Tool(NxIcon.Search, strings.text("consoleSearchPlaceholder"), on = searching, onClick = onSearch)
            Tool(NxIcon.WrapText, strings.text("consoleWrap"), on = settings.wrapText) { onSettings(settings.copy(wrapText = !settings.wrapText)) }
            Tool(NxIcon.Save, strings.text("consoleSaveToFile"), onClick = onSave)
            Tool(NxIcon.ContentCopy, strings.text("consoleCopyAll"), onClick = onCopyAll)
            Tool(NxIcon.Delete, strings.text("consoleClear"), enabled = onClear != null) { onClear?.invoke() }
            var more by remember { mutableStateOf(false) }
            Box {
                Tool(NxIcon.Settings, strings.text("consoleSettingsLabel")) { more = true }
                // Both are switches, so the menu stays for the next one and is closed by a press outside it.
                NxContextMenu(expanded = more, onDismissRequest = { more = false }) {
                    NxMenuItem(strings.text("consoleSecGutter"), selected = settings.showGutterStrip, onClick = { onSettings(settings.copy(showGutterStrip = !settings.showGutterStrip)) })
                    NxMenuItem(strings.text("consoleSecTimestamps"), selected = settings.showTimestamps, onClick = { onSettings(settings.copy(showTimestamps = !settings.showTimestamps)) })
                }
            }
        }
    }
}

/** How many lines there are, how many of them the levels and the filters leave, and how many more are on the disk. */
internal fun linesOf(strings: Strings, filtered: Int, total: Int, historyOffset: Int): String =
    (if (filtered == total) strings.text("consoleLines", total) else strings.text("consoleLinesShown", filtered, total)) +
        if (historyOffset > 0) "  " + strings.text("consoleLinesBefore", historyOffset) else ""

@Composable
private fun Tool(icon: IconKey, name: String, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    NxIconButton(icon, name, onClick, tint = if (on) NxColor.lead() else NxInk.quiet, enabled = enabled, iconSize = 20.dp)

/** The size of the log: a press takes the next of three, and the wheel over it goes by one through all there are. */
@Composable
private fun FontSize(size: Int, onSize: (Int) -> Unit) {
    Box(
        Modifier
            .clip(NxShapes.control)
            .clickable { onSize(FONT_SIZES[(FONT_SIZES.indexOf(size) + 1) % FONT_SIZES.size]) }
            .onWheelScroll { delta ->
                // Down is positive, and up is what makes it larger.
                if (delta != 0f) onSize((size + if (delta < 0) 1 else -1).coerceIn(ConsoleSettings.MIN_FONT_SIZE, ConsoleSettings.MAX_FONT_SIZE))
            }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) { NxText("$size px", style = NxType.labelLarge, color = NxInk.quiet, maxLines = 1) }
}

/** A capsule with a dot in the colour of the level, full while its lines are shown. */
@Composable
private fun LevelChip(level: Level) {
    Row(
        Modifier
            .clip(NxShapes.capsule)
            .background(NxColor.wash(NxInk.main, if (level.shown) 0.12f else 0.04f))
            .clickable { level.onShow(!level.shown) }
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (level.shown) level.accent else NxInk.off))
        // Measured at the weight it can take, so the row does not step sideways as a level is switched.
        NxSteadyText(
            text = if (level.count != null && level.count > 0) "${level.label}  ${level.count}" else level.label,
            style = NxType.labelLarge,
            color = if (level.shown) NxInk.main else NxInk.quiet,
            weight = if (level.shown) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

/**
 * A line to type on under or over the log: its sign and the field, and at its end what goes with it ([aside]), which takes a
 * line of its own where the field would be left with less than [FIELD_WIDTH].
 */
@Composable
private fun InputLine(icon: IconKey, tint: Color, aside: (@Composable RowScope.() -> Unit)? = null, field: @Composable RowScope.() -> Unit) {
    NxSurface(SurfaceKind.Field, modifier = Modifier.fillMaxWidth(), shape = NxShapes.control) {
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            // A stated width under the weight, or the line would break by the length of what is typed.
            InputPart(Modifier.weight(1f).width(FIELD_WIDTH)) {
                Symbol(icon, contentDescription = null, tint = tint, size = 20.dp)
                Spacer(Modifier.width(4.dp))
                field()
            }
            if (aside != null) InputPart(content = aside)
        }
    }
}

@Composable
private fun InputPart(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(
    // Stated for the wrapping row above, which would otherwise ask the field for its height at a width it is not drawn at.
    modifier.height(INPUT_HEIGHT),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    content = content,
)

/** The least the sign and the field of an [InputLine] take together. */
private val FIELD_WIDTH = 220.dp

private val INPUT_HEIGHT = 44.dp

/**
 * What is typed on an [InputLine]. The line box is stated and the glyphs stand in the middle of it, since a caret is as tall
 * as that box and left to this face's own metrics it stood above the letters. The standing text takes the same line.
 */
@Composable
private fun inputStyle(): TextStyle = TextStyle(
    color = NxInk.main,
    fontSize = INPUT_SIZE,
    fontFamily = NxType.mono,
    lineHeight = INPUT_SIZE * 1.35f,
    lineHeightStyle = LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.None),
)

private val INPUT_SIZE = 14.sp

/** What the search is set to and where it stands. */
internal class SearchState(val query: String, val regex: Boolean, val regexValid: Boolean, val filters: Boolean, val current: Int, val matches: Int, val capped: Boolean)

@Composable
internal fun SearchLine(
    strings: Strings,
    search: SearchState,
    onQuery: (String) -> Unit,
    onRegex: () -> Unit,
    onFilter: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClose: () -> Unit,
    focusRequester: FocusRequester,
    onFocus: (Boolean) -> Unit,
) = InputLine(NxIcon.Search, NxInk.quiet, aside = { SearchAside(strings, search, onRegex, onFilter, onNext, onPrevious, onClose) }) {
    NxBasicTextField(
        value = search.query,
        onValueChange = onQuery,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { onNext() },
        textStyle = inputStyle(),
        cursorBrush = SolidColor(NxColor.lead()),
        modifier = Modifier.weight(1f).focusRequester(focusRequester).onFocusChanged { onFocus(it.isFocused) },
        decorationBox = { inner ->
            if (search.query.isEmpty()) NxText(strings.text("consoleSearchPlaceholder"), style = inputStyle(), color = NxInk.quiet)
            inner()
        },
    )
}

/** What stands at the end of the search: where it is among the matches, how it searches, and the way through them. */
@Composable
private fun SearchAside(strings: Strings, search: SearchState, onRegex: () -> Unit, onFilter: () -> Unit, onNext: () -> Unit, onPrevious: () -> Unit, onClose: () -> Unit) {
    if (search.query.isNotBlank()) {
        // The plus says that there are more than were counted.
        NxText("${search.current} / ${search.matches}${if (search.capped) "+" else ""}", style = NxType.labelLarge, color = NxInk.quiet, maxLines = 1)
    }
    SearchSwitch(".*", on = search.regex, wrong = search.regex && !search.regexValid, onClick = onRegex)
    // None of these takes the focus: the next letters typed belong to the query and not to the log's keys.
    val still = Modifier.focusProperties { canFocus = false }
    NxIconButton(NxIcon.FilterAlt, strings.text("consoleSearchFilters"), onFilter, still, tint = if (search.filters) NxColor.lead() else NxInk.quiet, iconSize = 20.dp)
    NxIconButton(NxIcon.ExpandLess, strings.text("consoleSearchPrevious"), onPrevious, still, iconSize = 20.dp)
    NxIconButton(NxIcon.ExpandMore, strings.text("consoleSearchNext"), onNext, still, iconSize = 20.dp)
    NxIconButton(NxIcon.Close, strings.text("consoleSearchClose"), onClose, still, iconSize = 20.dp)
}

@Composable
private fun SearchSwitch(sign: String, on: Boolean, wrong: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(NxShapes.control).focusProperties { canFocus = false }.clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        NxText(
            sign,
            fontFamily = NxType.mono,
            fontWeight = FontWeight.Bold,
            fontSize = INPUT_SIZE,
            color = if (wrong) NxColor.status(Status.Error) else if (on) NxColor.lead() else NxInk.quiet,
        )
    }
}

/** The line a command is typed on. It keeps the keyboard, and an Escape it has no use for goes on to the window. */
@Composable
internal fun CommandLine(
    strings: Strings,
    value: String,
    onValue: (String) -> Unit,
    onSubmit: () -> Unit,
    onOlder: () -> Unit,
    onNewer: () -> Unit,
    /** Whether Escape was used. */
    onEscape: () -> Boolean,
    focusRequester: FocusRequester,
    onFocus: (Boolean) -> Unit,
) = InputLine(NxIcon.ChevronRight, NxColor.lead()) {
    NxBasicTextField(
        value = value,
        onValueChange = onValue,
        singleLine = true,
        // The key on a soft keyboard is an action and not an Enter, so the key handler below never sees it.
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        onKeyboardAction = { onSubmit() },
        textStyle = inputStyle(),
        cursorBrush = SolidColor(NxColor.lead()),
        modifier = Modifier
            .weight(1f)
            .persistentInput()
            .focusRequester(focusRequester)
            .onFocusChanged { onFocus(it.isFocused) }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Enter, Key.NumPadEnter -> { onSubmit(); true }
                    Key.DirectionUp -> { onOlder(); true }
                    Key.DirectionDown -> { onNewer(); true }
                    Key.Escape -> onEscape()
                    else -> false
                }
            },
        decorationBox = { inner ->
            if (value.isEmpty()) {
                NxText(strings.text("consoleCommandPlaceholder"), style = inputStyle(), color = NxInk.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            inner()
        },
    )
}
