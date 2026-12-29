package app.ogma.feature.ideas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.ogma.core.data.IdeaRepository
import app.ogma.core.designsystem.EmergingText
import app.ogma.core.designsystem.OgmaColors
import app.ogma.core.designsystem.OgmaIcons
import app.ogma.core.designsystem.VoiceLine
import app.ogma.core.designsystem.enchanted
import app.ogma.core.model.IdeaSummary
import app.ogma.core.model.Note
import app.ogma.core.model.TranscriptionStatus
import app.ogma.core.model.formatDuration
import app.ogma.core.transcription.ModelState
import app.ogma.core.transcription.Transcriptions
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@HiltViewModel
class PlaceViewModel @Inject constructor(
    private val repository: IdeaRepository,
    private val transcriptions: Transcriptions,
) : ViewModel() {
    val model = transcriptions.modelState
    fun download() = transcriptions.download()

    val ideas = repository.observeSummaries().map { rows -> rows.filter { it.idea != null } }
    fun note(id: Long) = repository.observeNote(id)

    fun setMelody(noteId: Long, melody: Boolean) {
        viewModelScope.launch { if (melody) repository.startMelody(noteId) else repository.setMelody(noteId, null) }
    }

    fun placeInNewIdea(noteId: Long, done: (Long) -> Unit) {
        viewModelScope.launch { done(repository.placeInNewIdea(noteId)) }
    }

    fun place(noteId: Long, ideaId: Long, done: (Long) -> Unit) {
        viewModelScope.launch {
            repository.place(noteId, ideaId)
            done(ideaId)
        }
    }
}

/** Asks where a note belongs. It is already saved, so leaving without an answer is fine. */
@Composable
fun PlaceRoute(
    noteId: Long,
    justRecorded: Boolean,
    onPlaced: (ideaId: Long, title: String) -> Unit,
    onLeave: () -> Unit,
    viewModel: PlaceViewModel = hiltViewModel(),
) {
    val note by remember(noteId) { viewModel.note(noteId) }.collectAsStateWithLifecycle(null)
    val ideas by viewModel.ideas.collectAsStateWithLifecycle(emptyList())
    val model by viewModel.model.collectAsStateWithLifecycle(ModelState.Ready)
    PlaceSheet(
        note = note,
        model = model,
        onDownload = viewModel::download,
        ideas = ideas.filter { it.idea?.id != note?.ideaId },
        justRecorded = justRecorded,
        onNew = { viewModel.placeInNewIdea(noteId) { onPlaced(it, "") } },
        onIdea = { idea -> viewModel.place(noteId, idea.idea!!.id) { onPlaced(it, idea.idea!!.title) } },
        onLeave = onLeave,
        onMelody = { viewModel.setMelody(noteId, it) },
    )
}

@Composable
internal fun PlaceSheet(
    note: Note?,
    ideas: List<IdeaSummary>,
    justRecorded: Boolean,
    onNew: () -> Unit,
    onIdea: (IdeaSummary) -> Unit,
    onLeave: () -> Unit,
    model: ModelState = ModelState.Ready,
    onDownload: () -> Unit = {},
    onMelody: (Boolean) -> Unit = {},
) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.62f)
                .clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp))
                .background(Color(0xF20C1716))
                .padding(horizontal = 22.dp),
        ) {
            Text(
                stringResource(R.string.place_title),
                Modifier.padding(top = 26.dp).semantics { heading() },
                color = OgmaColors.Bone,
                style = MaterialTheme.typography.headlineMedium,
            )
            val isMelody = note?.melody != null
            val awaited = !isMelody && (note?.status == TranscriptionStatus.Pending || note?.status == TranscriptionStatus.Running)
            val text = note?.text.orEmpty()
            // Only words that arrive while watching emerge. Ones already there are simply shown.
            var watched by remember { mutableStateOf(false) }
            if (note != null && text.isBlank()) watched = true
            val searching = awaited && model == ModelState.Ready && text.isBlank()
            AnimatedVisibility(searching, enter = EnterTransition.None, exit = fadeOut() + shrinkVertically()) {
                VoiceLine(
                    note?.levels.orEmpty(), OgmaColors.Dim, Modifier.padding(top = 10.dp).fillMaxWidth().height(48.dp),
                    light = OgmaColors.Verdigris, casting = true,
                )
            }
            val line = Modifier.padding(top = 10.dp, bottom = 14.dp)
            if (watched && text.isNotBlank()) {
                EmergingText(text, OgmaColors.Mist, MaterialTheme.typography.bodyLarge, line, maxLines = 3)
            } else Text(
                when {
                    note == null -> ""
                    text.isNotBlank() -> text
                    searching -> stringResource(R.string.place_finding)
                    justRecorded && isMelody -> stringResource(R.string.place_saved_melody, formatDuration(note.durationMs))
                    justRecorded -> stringResource(R.string.place_saved, formatDuration(note.durationMs))
                    else -> stringResource(if (isMelody) R.string.ideas_melody else R.string.ideas_recording, formatDuration(note.durationMs))
                },
                line.enchanted(searching, OgmaColors.Verdigris),
                color = OgmaColors.Mist,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (awaited) ModelOffer(model, onDownload)
            LazyColumn(Modifier.weight(1f).navigationBarsPadding()) {
                // It is a voice note until said otherwise, and it can be changed later too.
                if (justRecorded && note?.audioFile != null) item {
                    Choice(
                        listOf(
                            stringResource(R.string.place_voice) to OgmaIcons.Voice,
                            stringResource(R.string.place_melody) to OgmaIcons.Melody,
                        ),
                        if (isMelody) 1 else 0,
                        OgmaColors.Verdigris,
                        OgmaColors.Mist,
                        Modifier.padding(bottom = 8.dp),
                    ) { onMelody(it == 1) }
                }
                item { Destination(stringResource(R.string.place_new), null, OgmaColors.Verdigris, OgmaIcons.Add, onNew) }
                items(ideas, key = { it.idea!!.id }) {
                    Destination(it.displayTitle(), it.noteCount.toString(), OgmaColors.idea(it.idea!!.colorIndex)) { onIdea(it) }
                }
                item {
                    if (justRecorded) {
                        Destination(stringResource(R.string.place_later), stringResource(R.string.place_later_detail), OgmaColors.Dim, OgmaIcons.Inbox, onLeave)
                    } else {
                        Destination(stringResource(R.string.place_cancel), null, OgmaColors.Dim, OgmaIcons.Clear, onLeave)
                    }
                }
            }
        }
    }
}

@Composable
private fun Destination(title: String, detail: String?, color: Color, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp), Alignment.Center) {
            if (icon != null) Icon(icon, null, tint = color) else Spacer(Modifier.size(4.dp, 26.dp).background(color, RoundedCornerShape(2.dp)))
        }
        Text(title, Modifier.weight(1f), color = OgmaColors.Bone, style = MaterialTheme.typography.bodyLarge)
        if (detail != null) Text(detail, color = OgmaColors.Dim, style = MaterialTheme.typography.labelMedium)
    }
}
