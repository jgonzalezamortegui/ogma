package app.ogma.feature.ideas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ogma.core.audio.MelodyNote
import app.ogma.core.designsystem.OgmaColors
import app.ogma.core.designsystem.OgmaIcons
import app.ogma.core.designsystem.QuietButton
import app.ogma.core.designsystem.SungNote
import app.ogma.core.model.MelodySettings
import app.ogma.core.model.Note
import kotlin.math.roundToInt

/** One of a few, side by side. The chosen one stands on a carved line. */
@Composable
internal fun Choice(
    options: List<Pair<String, ImageVector>>,
    chosen: Int,
    color: Color,
    quiet: Color,
    modifier: Modifier = Modifier,
    onChoose: (Int) -> Unit,
) = FlowRow(modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
    options.forEachIndexed { index, (label, icon) ->
        val mine = index == chosen
        val shade = if (mine) color else quiet
        Row(
            Modifier
                .selectable(mine, role = Role.RadioButton) { onChoose(index) }
                .drawBehind {
                    if (!mine) return@drawBehind
                    val y = size.height - 5.dp.toPx()
                    drawLine(color, Offset(8.dp.toPx(), y), Offset(size.width - 8.dp.toPx(), y), 2.4.dp.toPx(), StrokeCap.Round)
                }
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(20.dp), shade)
            Spacer(Modifier.width(6.dp))
            Text(label, color = shade, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** What plays the melody, and how. [count] is how many notes were found, null while looking. */
@Composable
internal fun MelodyTools(
    settings: MelodySettings,
    count: Int?,
    ink: Color,
    harp: Boolean,
    onHarp: (Boolean) -> Unit,
    onChange: (MelodySettings) -> Unit,
    onDone: () -> Unit,
) {
    var adjusting by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        if (count == 0) Text(stringResource(R.string.melody_none), color = OgmaColors.InkSoft, style = MaterialTheme.typography.bodyMedium)
        FlowRow(Modifier.fillMaxWidth().offset(x = (-8).dp), Arrangement.SpaceBetween) {
            if (count != 0) {
                Choice(
                    listOf(
                        stringResource(R.string.melody_harp) to OgmaIcons.Melody,
                        stringResource(R.string.melody_voice) to OgmaIcons.Voice,
                    ),
                    if (harp || count == null) 0 else 1,
                    ink,
                    OgmaColors.InkSoft,
                ) { onHarp(it == 0) }
            }
            QuietButton(stringResource(R.string.melody_adjust), if (adjusting) ink else OgmaColors.InkSoft, icon = OgmaIcons.Adjust) { adjusting = !adjusting }
        }
        AnimatedVisibility(adjusting, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column {
                Setting(
                    stringResource(R.string.melody_string), stringResource(R.string.melody_string_less), stringResource(R.string.melody_string_more),
                    settings.string, MelodySettings.STRING, 0.05f, ink, { onChange(settings.copy(string = it)) }, onDone,
                )
                Setting(
                    stringResource(R.string.melody_detail), stringResource(R.string.melody_detail_less), stringResource(R.string.melody_detail_more),
                    settings.hold, MelodySettings.HOLD, 0.01f, ink, { onChange(settings.copy(hold = it)) }, onDone,
                )
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(
                        count?.let { pluralStringResource(R.plurals.melody_notes, it, it) }.orEmpty(),
                        color = OgmaColors.InkSoft,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (settings != MelodySettings()) {
                        QuietButton(stringResource(R.string.melody_reset), OgmaColors.InkSoft, icon = OgmaIcons.Retry) {
                            onChange(MelodySettings())
                            onDone()
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Setting(
    title: String,
    less: String,
    more: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    ink: Color,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) = Column(Modifier.padding(top = 10.dp)) {
    Text(title, color = OgmaColors.Ink, style = MaterialTheme.typography.bodyMedium)
    Slider(
        value,
        // Rounded, so the same place on the slider is always the same setting.
        { onChange((it * 100).roundToInt() / 100f) },
        Modifier.fillMaxWidth().semantics { contentDescription = title },
        valueRange = range,
        steps = ((range.endInclusive - range.start) / step).roundToInt() - 1,
        onValueChangeFinished = onDone,
        // One more line of Ogham: a stem, and a single stroke that moves along it.
        thumb = { Spacer(Modifier.size(4.dp, 30.dp).background(ink, CircleShape)) },
        track = {
            val place = (value - range.start) / (range.endInclusive - range.start)
            Spacer(
                Modifier.fillMaxWidth().height(4.dp).drawBehind {
                    val x = size.width * place
                    drawLine(ink, Offset(0f, center.y), Offset(size.width, center.y), 1.8.dp.toPx(), StrokeCap.Round, alpha = 0.5f)
                    drawLine(ink, Offset(0f, center.y), Offset(x, center.y), 4.dp.toPx(), StrokeCap.Round)
                },
            )
        },
    )
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(less, color = OgmaColors.InkSoft, style = MaterialTheme.typography.labelMedium)
        Text(more, color = OgmaColors.InkSoft, style = MaterialTheme.typography.labelMedium)
    }
}

/** A melody can leave as several things, so it asks which. */
@Composable
internal fun ShareMelody(note: Note, text: String, found: Boolean, actions: IdeaActions) = Box {
    var open by remember { mutableStateOf(false) }
    QuietButton(stringResource(R.string.note_share), OgmaColors.InkSoft, icon = OgmaIcons.Share) { open = true }
    DropdownMenu(open, { open = false }, containerColor = OgmaColors.Night) {
        @Composable
        fun option(label: Int, share: () -> Unit) = DropdownMenuItem(
            { Text(stringResource(label), color = OgmaColors.Bone, style = MaterialTheme.typography.bodyLarge) },
            onClick = {
                open = false
                share()
            },
        )
        if (found) {
            option(R.string.melody_share_midi) { actions.shareMelody(note, true) }
            option(R.string.melody_share_harp) { actions.shareMelody(note, false) }
        }
        option(R.string.melody_share_voice) { actions.shareVoice(note) }
        if (text.isNotBlank()) option(R.string.melody_share_text) { actions.shareNote(note, text) }
    }
}

/** Places the notes on the line. Few notes close together stay close, instead of filling all of the height. */
internal fun List<MelodyNote>.onLine(durationMs: Long): List<SungNote> {
    if (isEmpty()) return emptyList()
    val low = minOf { it.midi }
    val high = maxOf { it.midi }
    val span = (high - low).coerceAtLeast(7)
    val length = durationMs.coerceAtLeast(1) / 1000f
    return map { SungNote((it.start / length).coerceIn(0f, 1f), (it.end / length).coerceIn(0f, 1f), (it.midi - (low + high) / 2f) / span + 0.5f) }
}
