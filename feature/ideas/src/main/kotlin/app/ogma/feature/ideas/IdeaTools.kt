package app.ogma.feature.ideas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ogma.core.designsystem.OgmaColors
import app.ogma.core.designsystem.OgmaIcons
import app.ogma.core.designsystem.StackedButton

/** What can be done with the idea itself. Its colors stay hidden until asked for. */
@Composable
internal fun IdeaTools(color: Color, colorIndex: Int, pinned: Boolean, actions: IdeaActions, modifier: Modifier = Modifier) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            val even = Modifier.weight(1f)
            StackedButton(stringResource(R.string.idea_color), OgmaIcons.Color, color, even) { choosing = !choosing }
            StackedButton(stringResource(if (pinned) R.string.idea_unpin else R.string.idea_pin), OgmaIcons.Pin, if (pinned) color else OgmaColors.InkSoft, even) {
                actions.pin(!pinned)
            }
            StackedButton(stringResource(R.string.idea_share), OgmaIcons.Share, OgmaColors.InkSoft, even, onClick = actions.shareIdea)
            StackedButton(stringResource(R.string.idea_delete), OgmaIcons.Delete, OgmaColors.InkSoft, even, onClick = actions.deleteIdea)
        }
        AnimatedVisibility(choosing, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            val names = stringArrayResource(R.array.idea_colors)
            Row(Modifier.selectableGroup()) {
                OgmaColors.Inks.forEachIndexed { index, choice ->
                    val chosen = index == colorIndex.mod(OgmaColors.Inks.size)
                    ColorMark(choice, chosen, names[index]) { actions.color(index) }
                }
            }
        }
    }
}

/** One carved letter per color. The chosen one stands on a full stem. */
@Composable
private fun ColorMark(color: Color, chosen: Boolean, name: String, onClick: () -> Unit) {
    Canvas(
        Modifier.size(52.dp, 48.dp)
            .selectable(chosen, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
    ) {
        val width = 3.dp.toPx()
        for (step in -1..1) {
            val y = center.y + step * 7.dp.toPx()
            drawLine(color, Offset(center.x - 10.dp.toPx(), y + 3.dp.toPx()), Offset(center.x + 10.dp.toPx(), y - 3.dp.toPx()), width, StrokeCap.Round)
        }
        if (chosen) {
            val reach = 18.dp.toPx()
            drawLine(OgmaColors.Ink, Offset(center.x, center.y - reach), Offset(center.x, center.y + reach), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}
