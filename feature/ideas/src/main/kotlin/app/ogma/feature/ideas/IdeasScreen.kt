package app.ogma.feature.ideas

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ogma.core.designsystem.LocalReducedMotion
import app.ogma.core.designsystem.OghamCarving
import app.ogma.core.designsystem.OgmaColors
import app.ogma.core.designsystem.OgmaIcons
import app.ogma.core.designsystem.PlainIconButton
import app.ogma.core.designsystem.QuietButton
import app.ogma.core.designsystem.VoiceLine
import app.ogma.core.designsystem.drawLineEnd
import app.ogma.core.designsystem.drawLineStart
import app.ogma.core.designsystem.fadeUnderOrb
import app.ogma.core.model.IdeaSummary
import app.ogma.core.model.SearchHit
import app.ogma.core.model.formatDuration
import app.ogma.core.model.markdown

@Composable
fun IdeasRoute(
    onClose: () -> Unit,
    onOpen: (id: Long?, title: String) -> Unit,
    onMore: () -> Unit,
    onMessage: (text: String, undoable: Undoable?) -> Unit,
    titleModifier: @Composable (Long?) -> Modifier,
    viewModel: IdeasViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    IdeasScreen(
        state, onClose, onOpen,
        onCreate = { viewModel.create { onOpen(it, "") } },
        onSearch = viewModel::search,
        onMore = onMore,
        titleModifier = titleModifier,
        actionsFor = { row ->
            val context = LocalContext.current
            val title = row.displayTitle()
            val deleted = stringResource(if (row.noteCount == 0) R.string.idea_deleted_empty else R.string.idea_deleted)
            val id = row.idea?.id
            IdeaActions(
                color = { index -> viewModel.setColor(id, index) },
                pin = { pinned -> id?.let { viewModel.setPinned(it, pinned) } },
                shareIdea = { viewModel.notes(id) { context.shareText(title, markdown(title, it, context::describeRecording)) } },
                deleteIdea = { id?.let { viewModel.delete(it) { undoable -> onMessage(deleted, undoable) } } },
            )
        },
    )
}

@Composable
internal fun IdeasScreen(
    state: IdeasUiState,
    onClose: () -> Unit,
    onOpen: (id: Long?, title: String) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
    onSearch: (String) -> Unit = {},
    onMore: () -> Unit = {},
    titleModifier: @Composable (Long?) -> Modifier = { Modifier },
    actionsFor: @Composable (IdeaSummary) -> IdeaActions = { IdeaActions() },
) {
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                PlainIconButton(stringResource(R.string.idea_back), OgmaIcons.Back, OgmaColors.Bone, Modifier.offset(x = (-12).dp), onClose)
                Text(
                    stringResource(R.string.ideas_title),
                    Modifier.weight(1f).semantics { heading() },
                    color = OgmaColors.Bone,
                    style = MaterialTheme.typography.headlineMedium,
                )
                QuietButton(stringResource(R.string.ideas_new), OgmaColors.Verdigris, icon = OgmaIcons.Add, onClick = onCreate)
            }
            if (state is IdeasUiState.Loaded) {
                if (state.rows.isEmpty()) {
                    Text(
                        stringResource(R.string.ideas_empty),
                        Modifier.padding(top = 24.dp, bottom = 12.dp),
                        color = OgmaColors.Dim,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                } else {
                    SearchField(onSearch)
                    IdeaLine(state.hits ?: state.rows.map { SearchHit(it, emptyList()) }, state.hits != null, onOpen, titleModifier, actionsFor)
                }
            }
        }
        MoreButton(onMore, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun SearchField(onSearch: (String) -> Unit) {
    val field = rememberTextFieldState()
    val focus = LocalFocusManager.current
    val search by rememberUpdatedState(onSearch)
    val clear = {
        field.clearText()
        focus.clearFocus()
    }
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect { search(it) } }
    BackHandler(field.text.isNotEmpty(), clear)
    val label = stringResource(R.string.ideas_search)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .drawBehind {
                val lit = field.text.isNotEmpty()
                drawLine(
                    if (lit) OgmaColors.Verdigris else OgmaColors.Bone, Offset(0f, size.height), Offset(size.width, size.height),
                    1.dp.toPx(), alpha = if (lit) 0.8f else 0.25f,
                )
            }
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(OgmaIcons.Search, null, Modifier.padding(end = 10.dp).size(22.dp), OgmaColors.Dim)
        BasicTextField(
            field,
            Modifier.weight(1f).semantics { contentDescription = label },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = OgmaColors.Bone),
            cursorBrush = SolidColor(OgmaColors.Verdigris),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { focus.clearFocus() },
            decorator = { inner ->
                if (field.text.isEmpty()) Text(label, color = OgmaColors.Dim, style = MaterialTheme.typography.bodyLarge)
                inner()
            },
        )
        if (field.text.isNotEmpty()) PlainIconButton(stringResource(R.string.ideas_search_clear), OgmaIcons.Clear, OgmaColors.Mist, onClick = clear)
    }
}

/** Stays beside the docked orb, level with it, however long the list is. */
@Composable
private fun MoreButton(onClick: () -> Unit, modifier: Modifier = Modifier) = PlainIconButton(
    stringResource(R.string.ideas_more),
    OgmaIcons.Backup,
    OgmaColors.Bone,
    modifier
        .navigationBarsPadding()
        .padding(end = 24.dp, bottom = 34.dp)
        .size(48.dp)
        .background(OgmaColors.Night.copy(alpha = 0.7f), CircleShape)
        .border(1.5.dp, OgmaColors.Bone.copy(alpha = 0.35f), CircleShape),
    onClick,
)

/** Every idea is carved along one continuous line. Rows are open, not cards. */
@Composable
private fun IdeaLine(
    rows: List<SearchHit>,
    searching: Boolean,
    onOpen: (Long?, String) -> Unit,
    titleModifier: @Composable (Long?) -> Modifier,
    actionsFor: @Composable (IdeaSummary) -> IdeaActions,
) {
    val list = rememberLazyListState()
    // The row that was held, by its key. Its actions show under it, one row at a time.
    var held by rememberSaveable { mutableStateOf<Long?>(null) }
    BackHandler(rows.any { it.summary.key == held }) { held = null }
    KeepInSight(list, held)
    var searched by remember { mutableStateOf(searching) }
    LaunchedEffect(searching) {
        // Starting or ending a search shows the top, but coming back from an idea keeps the place.
        if (searched != searching) list.scrollToItem(0)
        searched = searching
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().fadeUnderOrb(), list, contentPadding = PaddingValues(top = 30.dp, bottom = 150.dp)) {
            if (rows.isEmpty()) {
                item(key = "none") {
                    Text(
                        stringResource(R.string.ideas_not_found),
                        Modifier.animateItem().padding(top = 16.dp),
                        color = OgmaColors.Dim,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            itemsIndexed(rows, key = { _, hit -> hit.summary.key }) { index, hit ->
                val row = hit.summary
                IdeaRow(
                    row, hit.marks, index,
                    above = rows.getOrNull(index - 1)?.summary?.color(),
                    below = rows.getOrNull(index + 1)?.summary?.color(),
                    titleModifier = titleModifier(row.idea?.id),
                    held = held == row.key,
                    onOpen = { onOpen(row.idea?.id, row.idea?.title.orEmpty()) },
                    onHold = { held = row.key.takeIf { it != held } },
                    onDone = { held = null },
                    actions = actionsFor(row),
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (!LocalReducedMotion.current) WanderingLight(list)
    }
}

/** Scrolls along while the held row grows, so its actions never open behind the orb. */
@Composable
private fun KeepInSight(list: LazyListState, held: Long?) = LaunchedEffect(held) {
    if (held == null) return@LaunchedEffect
    var before: Int? = null
    snapshotFlow { list.layoutInfo.visibleItemsInfo.find { it.key == held }?.size }.collect { size ->
        val grew = size != null && before.let { it != null && size > it }
        before = size
        val row = list.layoutInfo.visibleItemsInfo.find { it.key == held }
        if (!grew || row == null) return@collect
        val hidden = row.offset + row.size - (list.layoutInfo.viewportEndOffset - list.layoutInfo.afterContentPadding)
        if (hidden > 0) list.scrollBy(hidden.toFloat())
    }
}

/**
 * A light that wanders down the line, from idea to idea. It lies over the list instead of inside it,
 * so the list itself is never redrawn for it.
 */
@Composable
private fun WanderingLight(list: LazyListState) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withInfiniteAnimationFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { time = (it - start) / 1e9f }
    }
    Spacer(
        Modifier.fillMaxHeight().width(44.dp).drawBehind {
            val ideas = list.layoutInfo.visibleItemsInfo.filter { it.key is Long }
            if (ideas.isEmpty()) return@drawBehind
            val top = ideas.first().offset.toFloat().coerceAtLeast(0f)
            // Gone before the rows dissolve under the orb.
            val bottom = ideas.last().run { offset + size }.toFloat().coerceAtMost(size.height - 170.dp.toPx())
            val reach = 46.dp.toPx()
            val at = top - reach + time * 100.dp.toPx() % (bottom - top + 5 * reach).coerceAtLeast(1f)
            val from = Offset(22.dp.toPx(), (at - reach).coerceAtLeast(top))
            val to = Offset(from.x, (at + reach).coerceAtMost(bottom))
            if (to.y <= from.y) return@drawBehind
            val glow = Brush.verticalGradient(
                listOf(Color.Transparent, OgmaColors.Bone, Color.Transparent), startY = at - reach, endY = at + reach,
            )
            drawLine(glow, from, to, 7.dp.toPx(), alpha = 0.14f)
            drawLine(glow, from, to, 2.dp.toPx(), alpha = 0.9f)
        },
    )
}

@Composable
private fun IdeaRow(
    row: IdeaSummary,
    marks: List<IntRange>,
    index: Int,
    above: Color?,
    below: Color?,
    titleModifier: Modifier,
    held: Boolean,
    onOpen: () -> Unit,
    onHold: () -> Unit,
    onDone: () -> Unit,
    actions: IdeaActions,
    modifier: Modifier = Modifier,
) {
    val title = row.displayTitle()
    val color = row.color()
    val notes = pluralStringResource(R.plurals.ideas_notes, row.noteCount, row.noteCount)
    Column(
        modifier
            .fillMaxWidth()
            .drawBehind {
                val x = 22.dp.toPx()
                // Each idea's color flows into the next one's, so it stays a single line.
                val stem = Brush.verticalGradient(
                    0f to (above?.let { lerp(it, color, 0.5f) } ?: color),
                    0.35f to color,
                    0.65f to color,
                    1f to (below?.let { lerp(color, it, 0.5f) } ?: color),
                )
                drawLine(stem, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx(), alpha = 0.55f)
                // The whole list is one line, so it starts and ends like the lines in the old books.
                if (above == null) drawLineStart(Offset(x, 0f), Offset(0f, 1f), 10.dp.toPx(), color, 0.9f)
                if (below == null) drawLineEnd(Offset(x, size.height), Offset(x, size.height + 46.dp.toPx()), color.copy(alpha = 0.7f))
            },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onLongClickLabel = stringResource(if (held) R.string.ideas_hide_actions else R.string.ideas_show_actions),
                    onLongClick = onHold,
                    onClick = onOpen,
                )
                .heightIn(min = 112.dp)
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OghamCarving(
                title,
                color,
                Modifier.padding(top = 8.dp).size(44.dp, 96.dp),
                delayMillis = index.coerceAtMost(8) * 70,
            )
            Column(Modifier.weight(1f).padding(vertical = 15.dp), Arrangement.spacedBy(5.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        title,
                        Modifier.weight(1f).alignByBaseline().then(titleModifier),
                        color = OgmaColors.Bone,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (row.idea?.pinned == true) {
                        Icon(OgmaIcons.Pin, stringResource(R.string.ideas_pinned), Modifier.align(Alignment.CenterVertically).size(18.dp), color)
                    }
                    Text(
                        notes,
                        Modifier.alignByBaseline(),
                        color = OgmaColors.Dim,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (row.latestText.isNullOrBlank() && row.latestDurationMs > 0) {
                    val recording = stringResource(if (row.latestIsMelody) R.string.ideas_melody else R.string.ideas_recording, formatDuration(row.latestDurationMs))
                    Row(
                        Modifier.clearAndSetSemantics { contentDescription = recording },
                        Arrangement.spacedBy(12.dp),
                        Alignment.CenterVertically,
                    ) {
                        if (row.latestIsMelody) Icon(OgmaIcons.Melody, null, Modifier.size(20.dp), color)
                        VoiceLine(row.latestLevels, color, Modifier.size(if (row.latestIsMelody) 158.dp else 190.dp, 28.dp))
                        Text(formatDuration(row.latestDurationMs), color = OgmaColors.Mist, style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    Text(
                        row.preview().marked(marks),
                        color = OgmaColors.Mist,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        AnimatedVisibility(held, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            // Colors stay open to try several. Everything else is done in one touch.
            val once = IdeaActions(
                color = actions.color,
                pin = { onDone(); actions.pin(it) },
                shareIdea = { onDone(); actions.shareIdea() },
                deleteIdea = { onDone(); actions.deleteIdea() },
            )
            val place = Modifier.padding(start = 60.dp, bottom = 14.dp)
            when (val idea = row.idea) {
                null -> InboxTools(color, row.inboxColor, once, place)
                else -> IdeaTools(color, idea.colorIndex, idea.pinned, once, place)
            }
        }
    }
}

/** The Inbox has no id. Real ones start at 1. */
private val IdeaSummary.key: Long get() = idea?.id ?: 0L

private fun IdeaSummary.color() = (idea?.colorIndex ?: inboxColor)?.let(OgmaColors::idea) ?: OgmaColors.Bone

private fun String.marked(marks: List<IntRange>) = AnnotatedString(
    this,
    marks.filter { it.last < length }.map { AnnotatedString.Range(SpanStyle(color = OgmaColors.Verdigris), it.first, it.last + 1) },
)

@Composable
internal fun IdeaSummary.displayTitle(): String = when (val named = idea) {
    null -> stringResource(R.string.ideas_inbox)
    else -> named.title.ifBlank { stringResource(R.string.ideas_unnamed) }
}

@Composable
private fun IdeaSummary.preview(): String = when {
    noteCount == 0 -> stringResource(R.string.ideas_no_notes)
    !latestText.isNullOrBlank() -> latestText.orEmpty()
    else -> stringResource(R.string.ideas_blank_note)
}
