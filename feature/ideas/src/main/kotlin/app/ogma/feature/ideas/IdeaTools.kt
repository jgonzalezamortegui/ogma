package app.ogma.feature.ideas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ogma.core.designsystem.OgmaColors
import app.ogma.core.designsystem.OgmaIcons
import app.ogma.core.designsystem.QuietButton
import app.ogma.core.designsystem.StackedButton

/** The Inbox isn't an idea, only the place for notes without one. It always comes first and can't be deleted. */
@Composable
internal fun InboxTools(color: Color, colorIndex: Int?, actions: IdeaActions, modifier: Modifier = Modifier, onPage: Boolean = false) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Column(modifier) {
        Row(Modifier.offset(x = (-8).dp)) {
            QuietButton(stringResource(R.string.idea_color), color, icon = OgmaIcons.Color) { choosing = !choosing }
            QuietButton(stringResource(R.string.idea_share), if (onPage) OgmaColors.InkSoft else OgmaColors.Mist, icon = OgmaIcons.Share, onClick = actions.shareIdea)
        }
        ColorChoices(choosing, colorIndex, plain = true, onPage, actions.color)
    }
}

/** What can be done with the idea itself. Its colors stay hidden until asked for. */
@Composable
internal fun IdeaTools(
    color: Color,
    colorIndex: Int,
    pinned: Boolean,
    actions: IdeaActions,
    modifier: Modifier = Modifier,
    onPage: Boolean = false,
) {
    val quiet = if (onPage) OgmaColors.InkSoft else OgmaColors.Mist
    var choosing by rememberSaveable { mutableStateOf(false) }
    Column(modifier) {
        // Two by two when the text is very large, so no word is ever broken.
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = if (LocalDensity.current.fontScale > 1.5f) 2 else 4) {
            val even = Modifier.weight(1f)
            StackedButton(stringResource(R.string.idea_color), OgmaIcons.Color, color, even) { choosing = !choosing }
            StackedButton(stringResource(if (pinned) R.string.idea_unpin else R.string.idea_pin), OgmaIcons.Pin, if (pinned) color else quiet, even) {
                actions.pin(!pinned)
            }
            StackedButton(stringResource(R.string.idea_share), OgmaIcons.Share, quiet, even, onClick = actions.shareIdea)
            StackedButton(stringResource(R.string.idea_delete), OgmaIcons.Delete, quiet, even, onClick = actions.deleteIdea)
        }
        ColorChoices(choosing, colorIndex, plain = false, onPage, actions.color)
    }
}

/** With [plain] there is also a way to have no color, which is a null index. */
@Composable
private fun ColorChoices(shown: Boolean, chosen: Int?, plain: Boolean, onPage: Boolean, onChoose: (Int?) -> Unit) =
    AnimatedVisibility(shown, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        val names = stringArrayResource(R.array.idea_colors)
        val colors = if (onPage) OgmaColors.Inks else OgmaColors.Ideas
        val stem = if (onPage) OgmaColors.Ink else OgmaColors.Bone
        FlowRow(Modifier.selectableGroup()) {
            if (plain) ColorMark(stem, stem, chosen == null, stringResource(R.string.idea_color_plain)) { onChoose(null) }
            colors.forEachIndexed { index, choice ->
                ColorMark(choice, stem, index == chosen?.mod(colors.size), names[index]) { onChoose(index) }
            }
        }
    }

/** One carved letter per color. The chosen one stands on a full stem. */
@Composable
private fun ColorMark(color: Color, stem: Color, chosen: Boolean, name: String, onClick: () -> Unit) {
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
            drawLine(stem, Offset(center.x, center.y - reach), Offset(center.x, center.y + reach), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}
