package app.ogma.feature.ideas

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ogma.core.audio.MelodyNote
import app.ogma.core.audio.Playback
import app.ogma.core.designsystem.EmergingText
import app.ogma.core.designsystem.OgmaColors
import app.ogma.core.designsystem.OgmaIcons
import app.ogma.core.designsystem.PlainIconButton
import app.ogma.core.designsystem.QuietButton
import app.ogma.core.designsystem.RoomToWrite
import app.ogma.core.designsystem.SungNote
import app.ogma.core.designsystem.VoiceLine
import app.ogma.core.designsystem.VellumPage
import app.ogma.core.designsystem.enchanted
import app.ogma.core.designsystem.orbPadding
import app.ogma.core.designsystem.voicePlace
import app.ogma.core.model.MelodySettings
import app.ogma.core.model.Note
import app.ogma.core.model.TranscriptionStatus
import app.ogma.core.model.formatDuration
import app.ogma.core.model.markdown
import app.ogma.core.transcription.ModelState
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop

/** One idea and its notes, or the Inbox when [ideaId] is null. [initialTitle] shows until it loads. */
@Composable
fun IdeaRoute(
    ideaId: Long?,
    initialTitle: String,
    onBack: () -> Unit,
    onMove: (noteId: Long) -> Unit,
    onMessage: (text: String, undoable: Undoable?) -> Unit,
    titleModifier: Modifier = Modifier,
    viewModel: IdeaViewModel = hiltViewModel<IdeaViewModel, IdeaViewModel.Factory> { it.create(ideaId) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val preparing by viewModel.preparing.collectAsStateWithLifecycle()
    val model by viewModel.model.collectAsStateWithLifecycle(ModelState.Ready)
    var writing by rememberSaveable { mutableStateOf<Long?>(null) }
    val noteDeleted = stringResource(R.string.note_deleted)
    val unplayable = stringResource(R.string.note_unplayable)
    val ideaDeleted = stringResource(if (state?.notes.isNullOrEmpty()) R.string.idea_deleted_empty else R.string.idea_deleted)

    val context = LocalContext.current
    val title = state?.idea?.title ?: initialTitle
    val shownTitle = title.ifBlank { stringResource(if (ideaId == null) R.string.ideas_inbox else R.string.ideas_unnamed) }

    IdeaScreen(
        isInbox = ideaId == null,
        title = title,
        colorIndex = if (ideaId == null) state?.inboxColor else state?.idea?.colorIndex ?: 0,
        pinned = state?.idea?.pinned == true,
        color = (state?.idea?.colorIndex ?: state?.inboxColor)?.let(OgmaColors::idea) ?: if (ideaId == null) OgmaColors.Bone else OgmaColors.Verdigris,
        notes = state?.notes,
        playback = { playback },
        preparing = preparing,
        model = model,
        focusedNote = writing,
        onFocused = { writing = null },
        titleModifier = titleModifier,
        actions = IdeaActions(
            back = onBack,
            rename = viewModel::rename,
            deleteIdea = {
                viewModel.deleteIdea {
                    onBack()
                    onMessage(ideaDeleted, it)
                }
            },
            color = viewModel::setColor,
            pin = viewModel::setPinned,
            shareIdea = { context.shareText(shownTitle, markdown(shownTitle, state?.notes.orEmpty(), context::describeRecording)) },
            // The words if there are any, since that's what most apps can take. Otherwise the recording.
            shareNote = { note, text ->
                val recording = viewModel.recording(note)
                if (text.isNotBlank() || recording == null) context.shareText(shownTitle, text.trim()) else context.shareFile(recording)
            },
            write = { viewModel.write { writing = it } },
            setText = viewModel::setText,
            play = { if (!viewModel.togglePlay(it)) onMessage(unplayable, null) },
            playFrom = { note, progress -> if (!viewModel.playFrom(note, progress)) onMessage(unplayable, null) },
            playHarp = { note, progress -> viewModel.playHarp(note, progress) { onMessage(unplayable, null) } },
            hear = viewModel::notes,
            tune = viewModel::tune,
            setMelody = viewModel::setMelody,
            shareMelody = { note, midi ->
                viewModel.export(note, midi) { file ->
                    val name = shownTitle.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ").trim().take(60).ifEmpty { "Melody" }
                    when {
                        file == null -> onMessage(unplayable, null)
                        midi -> context.shareFile(file, "audio/midi", "$name.mid")
                        else -> context.shareFile(file, name = "$name.wav")
                    }
                }
            },
            shareVoice = { note -> viewModel.recording(note)?.let(context::shareFile) ?: onMessage(unplayable, null) },
            move = onMove,
            download = viewModel::download,
            retry = viewModel::retry,
            delete = { note, text -> viewModel.delete(note, text) { onMessage(noteDeleted, it) } },
        ),
    )
}

internal class IdeaActions(
    val back: () -> Unit = {},
    val rename: (String) -> Unit = {},
    val deleteIdea: () -> Unit = {},
    /** Null takes the color away, which only the Inbox allows. */
    val color: (Int?) -> Unit = {},
    val pin: (Boolean) -> Unit = {},
    val shareIdea: () -> Unit = {},
    val shareNote: (Note, String) -> Unit = { _, _ -> },
    val write: () -> Unit = {},
    val setText: (Long, String) -> Unit = { _, _ -> },
    val play: (Note) -> Unit = {},
    val playFrom: (Note, Float) -> Unit = { _, _ -> },
    /** From a place in the recording, or null to play and pause. */
    val playHarp: (Note, Float?) -> Unit = { _, _ -> },
    val hear: suspend (Note, MelodySettings) -> List<MelodyNote> = { _, _ -> emptyList() },
    val tune: (Note, MelodySettings) -> Unit = { _, _ -> },
    val setMelody: (Note, Boolean) -> Unit = { _, _ -> },
    /** As MIDI, or else as the sound of the instruments. */
    val shareMelody: (Note, midi: Boolean) -> Unit = { _, _ -> },
    val shareVoice: (Note) -> Unit = {},
    val move: (Long) -> Unit = {},
    val download: () -> Unit = {},
    val retry: (Long) -> Unit = {},
    val delete: (Note, String) -> Unit = { _, _ -> },
)

@Composable
internal fun IdeaScreen(
    isInbox: Boolean,
    title: String,
    color: Color,
    notes: List<Note>?,
    playback: () -> Playback?,
    actions: IdeaActions,
    modifier: Modifier = Modifier,
    model: ModelState = ModelState.Ready,
    focusedNote: Long? = null,
    onFocused: () -> Unit = {},
    titleModifier: Modifier = Modifier,
    colorIndex: Int? = null,
    pinned: Boolean = false,
    preparing: Long? = null,
) {
    val light by animateColorAsState(color, tween(600), label = "idea light")
    val ink by animateColorAsState(colorIndex?.let(OgmaColors::ink) ?: OgmaColors.Ink, tween(600), label = "idea ink")
    val list = rememberLazyListState()
    val offered = notes?.any { it.status == TranscriptionStatus.Pending && it.melody == null } == true && model != ModelState.Ready
    val before = 2 + (if (offered) 1 else 0)
    // A new note may start outside of what is visible, and only a visible one can take the keyboard.
    // The page moves first. Focus scrolls by itself as well, and would stop it halfway.
    var arrived by remember { mutableStateOf<Long?>(null) }
    val place = notes?.indexOfFirst { it.id == focusedNote } ?: -1
    val shade = with(LocalDensity.current) { 34.dp.roundToPx() }
    LaunchedEffect(focusedNote, place >= 0) {
        if (place < 0) return@LaunchedEffect
        try {
            list.animateScrollToItem(before + place, -shade)
        } finally {
            arrived = focusedNote
        }
    }
    Column(modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            PlainIconButton(stringResource(R.string.idea_back), OgmaIcons.Back, OgmaColors.Bone, Modifier.offset(x = (-12).dp), actions.back)
            QuietButton(stringResource(R.string.idea_write), OgmaColors.Verdigris, icon = OgmaIcons.Write, onClick = actions.write)
        }
        VellumPage(list, { light }, Modifier.fillMaxSize()) {
            RoomToWrite {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    list,
                    contentPadding = orbPadding(170.dp, start = 32.dp, end = 32.dp),
                ) {
                    item(key = "title") {
                        if (isInbox) {
                            Text(
                                stringResource(R.string.ideas_inbox),
                                titleModifier.padding(top = 24.dp, bottom = 14.dp).semantics { heading() },
                                color = OgmaColors.Ink,
                                style = MaterialTheme.typography.headlineMedium,
                            )
                        } else {
                            SavedTextField(
                                value = title,
                                onSave = actions.rename,
                                hint = stringResource(R.string.idea_name_hint),
                                label = stringResource(R.string.idea_title_label),
                                style = MaterialTheme.typography.headlineMedium,
                                modifier = titleModifier.fillMaxWidth().padding(top = 24.dp, bottom = 4.dp),
                            )
                        }
                    }
                    item(key = "tools") {
                        val space = Modifier.padding(bottom = 14.dp)
                        if (isInbox) InboxTools(ink, colorIndex, actions, space, onPage = true) else IdeaTools(ink, colorIndex ?: 0, pinned, actions, space, onPage = true)
                    }
                    if (offered) item(key = "offer") { ModelOffer(model, actions.download, onPage = true) }
                    if (notes?.isEmpty() == true) {
                        item(key = "empty") {
                            Text(stringResource(R.string.idea_empty), color = OgmaColors.InkSoft, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    items(notes.orEmpty(), key = { it.id }) { note ->
                        NoteItem(note, ink, light, playback, actions, model, note.id == focusedNote && note.id == arrived, onFocused, note.id == preparing, Modifier.animateItem())
                    }
                }
            }
        }
    }
}

/** A note is a line of Ogham, as said or as written, with its words below. */
@Composable
private fun NoteItem(
    note: Note,
    ink: Color,
    light: Color,
    playback: () -> Playback?,
    actions: IdeaActions,
    model: ModelState,
    focus: Boolean,
    onFocused: () -> Unit,
    preparing: Boolean,
    modifier: Modifier = Modifier,
) {
    var shown by remember { mutableStateOf(note.text) }
    val requester = remember { FocusRequester() }
    LaunchedEffect(focus) {
        if (focus) {
            requester.requestFocus()
            onFocused()
        }
    }
    val searching = note.status == TranscriptionStatus.Running && note.melody == null
    // What the sliders show, which is ahead of what is saved while a finger is on them.
    var tuned by remember(note.melody) { mutableStateOf(note.melody) }
    val sung by produceState<List<MelodyNote>?>(null, note.audioFile, tuned?.hold) { value = tuned?.let { actions.hear(note, it) } }
    var harp by rememberSaveable { mutableStateOf(true) }
    val onHarp = harp && !sung.isNullOrEmpty()
    Column(modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        if (note.audioFile != null) {
            PlayLine(
                note, shown, ink, light, playback,
                play = { if (onHarp) actions.playHarp(note, null) else actions.play(note) },
                playFrom = { if (onHarp) actions.playHarp(note, it) else actions.playFrom(note, it) },
                searching = searching || preparing || note.melody != null && sung == null,
                melody = remember(sung, note.durationMs) { sung.orEmpty().onLine(note.durationMs) },
            )
            tuned?.let { settings ->
                MelodyTools(
                    settings, sung?.size, ink, onHarp,
                    onHarp = {
                        harp = it
                        // Changing instruments in the middle goes on from the same place.
                        if (playback()?.let { now -> now.noteId == note.id && now.playing && now.harp != it } == true) {
                            if (it) actions.playHarp(note, null) else actions.play(note)
                        }
                    },
                    onChange = { tuned = it },
                    onDone = { tuned?.let { actions.tune(note, it) } },
                )
            }
        } else {
            VoiceLine("", ink, Modifier.fillMaxWidth().height(40.dp), words = shown)
        }
        SavedTextField(
            value = note.text,
            onSave = { actions.setText(note.id, it) },
            hint = stringResource(note.hint(model)),
            enabled = !searching,
            hintModifier = Modifier.enchanted(searching, ink),
            label = stringResource(R.string.note_text_label),
            style = MaterialTheme.typography.bodyLarge,
            onShown = { shown = it },
            inset = 11.dp,
            modifier = Modifier.fillMaxWidth().focusRequester(requester),
        )
        // Wraps instead of squeezing when the phone's text is set to large.
        FlowRow(Modifier.offset(x = (-8).dp)) {
            if (note.status == TranscriptionStatus.Failed && note.melody == null) {
                QuietButton(stringResource(R.string.note_retry), ink, icon = OgmaIcons.Retry) { actions.retry(note.id) }
            }
            if (note.text.isNotBlank() || shown.isNotBlank() || note.audioFile != null) {
                if (note.melody == null) {
                    QuietButton(stringResource(R.string.note_share), OgmaColors.InkSoft, icon = OgmaIcons.Share) { actions.shareNote(note, shown) }
                } else {
                    ShareMelody(note, shown, !sung.isNullOrEmpty(), actions)
                }
            }
            QuietButton(stringResource(R.string.note_move), OgmaColors.InkSoft, icon = OgmaIcons.Move) { actions.move(note.id) }
            QuietButton(stringResource(R.string.note_delete), OgmaColors.InkSoft, icon = OgmaIcons.Delete) { actions.delete(note, shown) }
            if (note.audioFile != null) {
                val label = if (note.melody == null) R.string.note_to_melody else R.string.note_to_voice
                QuietButton(stringResource(label), OgmaColors.InkSoft, icon = if (note.melody == null) OgmaIcons.Melody else OgmaIcons.Voice) {
                    actions.setMelody(note, note.melody == null)
                }
            }
        }
    }
}

private fun Note.hint(model: ModelState): Int = when {
    audioFile == null -> R.string.note_write_hint
    melody != null -> R.string.note_melody_hint
    status == TranscriptionStatus.Running -> R.string.note_running_hint
    status == TranscriptionStatus.Failed -> R.string.note_failed_hint
    status == TranscriptionStatus.Ready -> R.string.note_silent_hint
    model == ModelState.Ready -> R.string.note_waiting_hint
    else -> R.string.note_untranscribed_hint
}

/** Play it, or touch the wave anywhere to hear it from there. */
@Composable
private fun PlayLine(
    note: Note,
    words: String,
    ink: Color,
    light: Color,
    playback: () -> Playback?,
    play: () -> Unit,
    playFrom: (Float) -> Unit,
    searching: Boolean,
    melody: List<SungNote>,
) {
    val from by rememberUpdatedState(playFrom)
    val mine by remember(note.id) { derivedStateOf { playback()?.takeIf { it.noteId == note.id }?.playing } }
    val active = mine != null
    val playing = mine == true
    var dragged by remember { mutableStateOf<Float?>(null) }
    val progress = { dragged ?: playback()?.takeIf { it.noteId == note.id }?.progress ?: 0f }
    val seconds by remember(note.id) { derivedStateOf { (progress() * note.durationMs).toLong() / 1000 } }
    val length = formatDuration(note.durationMs)
    val wave = stringResource(R.string.note_wave)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        PlayButton(playing, ink) { play() }
        VoiceLine(
            note.levels,
            ink,
            Modifier
                .weight(1f)
                .height(if (note.melody == null) 56.dp else 104.dp)
                .pointerInput(note.id) { detectTapGestures { from(voicePlace(it.x, size.width)) } }
                .pointerInput(note.id) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragged = voicePlace(it.x, size.width) },
                        onDragCancel = { dragged = null },
                        onDragEnd = {
                            dragged?.let(from)
                            dragged = null
                        },
                    ) { change, _ -> dragged = voicePlace(change.position.x, size.width) }
                }
                .semantics {
                    contentDescription = wave
                    progressBarRangeInfo = ProgressBarRangeInfo(seconds * 1000f / note.durationMs.coerceAtLeast(1), 0f..1f)
                    setProgress { from(it); true }
                },
            words = words,
            melody = melody,
            light = light,
            onPage = true,
            active = active || dragged != null,
            playing = playing,
            casting = searching,
            progress = progress,
        )
        Text(
            if (active || dragged != null) formatDuration(seconds * 1000) else length,
            Modifier.widthIn(min = 36.dp),
            color = if (active) ink else OgmaColors.InkSoft,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun PlayButton(playing: Boolean, color: Color, onClick: () -> Unit) {
    val label = stringResource(if (playing) R.string.note_pause else R.string.note_play)
    val fill by animateFloatAsState(if (playing) 0.3f else 0.12f, label = "play fill")
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(3.dp)
            .drawBehind {
                drawCircle(color, alpha = fill)
                drawCircle(color, size.minDimension / 2 - 1.dp.toPx(), alpha = 0.8f, style = Stroke(1.5.dp.toPx()))
            },
        Alignment.Center,
    ) {
        Crossfade(playing, animationSpec = tween(180), label = "play") {
            Icon(if (it) OgmaIcons.Pause else OgmaIcons.Play, null, Modifier.size(22.dp), color)
        }
    }
}

/** Saves shortly after typing stops, and at once when it leaves the screen. */
@OptIn(FlowPreview::class)
@Composable
private fun SavedTextField(
    value: String,
    onSave: (String) -> Unit,
    hint: String,
    label: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    onShown: (String) -> Unit = {},
    enabled: Boolean = true,
    inset: Dp = 0.dp,
    hintModifier: Modifier = Modifier,
) {
    val field = rememberTextFieldState(value)
    val save by rememberUpdatedState(onSave)
    val report by rememberUpdatedState(onShown)
    var stored by remember { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    var emerging by remember { mutableStateOf<String?>(null) }
    // Text that arrives from elsewhere, such as a finished transcription, never overwrites typing.
    LaunchedEffect(value) {
        if (!focused && field.text.toString() == stored && value != stored) {
            if (stored.isBlank()) emerging = value
            field.setTextAndPlaceCursorAtEnd(value)
        }
        if (!focused) stored = value
    }
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect { report(it) } }
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.drop(1).debounce(300).collect {
            if (it != stored) {
                stored = it
                save(it)
            }
        }
    }
    DisposableEffect(field) {
        onDispose { field.text.toString().let { if (it != stored) save(it) } }
    }
    BasicTextField(
        state = field,
        enabled = enabled,
        modifier = modifier.onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
        textStyle = style.copy(color = OgmaColors.Ink),
        cursorBrush = SolidColor(OgmaColors.ink(0)),
        lineLimits = TextFieldLineLimits.MultiLine(),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorator = { inner ->
            val arriving = emerging
            // Space inside of the field, not around it, so all of it can be touched.
            Box(Modifier.padding(vertical = inset)) {
                if (field.text.isEmpty()) Text(hint, hintModifier, color = OgmaColors.InkSoft, style = style)
                Box(Modifier.alpha(if (arriving == null) 1f else 0f)) { inner() }
                if (arriving != null) EmergingText(arriving, OgmaColors.Ink, style, onDone = { emerging = null })
            }
        },
    )
}
