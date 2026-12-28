package app.ogma.feature.ideas

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ogma.core.designsystem.OgmaColors
import app.ogma.core.designsystem.OgmaIcons
import app.ogma.core.designsystem.PlainIconButton
import app.ogma.core.designsystem.fadeUnderOrb
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class MoreViewModel @Inject constructor(val backups: Backups) : ViewModel()

/** Backup, and ways to reach Ogma faster. */
@Composable
fun MoreRoute(
    onBack: () -> Unit,
    onAddWidget: () -> Unit,
    onAddTile: () -> Unit,
    viewModel: MoreViewModel = hiltViewModel(),
) {
    val backups = viewModel.backups
    val state by backups.state.collectAsStateWithLifecycle()
    val save = rememberLauncherForActivityResult(CreateDocument("application/zip")) { it?.let(backups::save) }
    val words = rememberLauncherForActivityResult(CreateDocument("text/markdown")) { it?.let(backups::saveWords) }
    val restore = rememberLauncherForActivityResult(OpenDocument()) { it?.let(backups::restore) }
    DisposableEffect(Unit) { onDispose { backups.forget() } }
    MoreScreen(
        state = state,
        onBack = onBack,
        onSave = { save.launch("ogma-${LocalDate.now()}.zip") },
        // Many file apps mislabel zips, so everything can be picked and the contents decide.
        onRestore = { restore.launch(arrayOf("*/*")) },
        onSaveWords = { words.launch("ogma-${LocalDate.now()}.md") },
        onAddWidget = onAddWidget,
        onAddTile = onAddTile,
    )
}

@Composable
internal fun MoreScreen(
    state: BackupState,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onRestore: () -> Unit,
    onSaveWords: () -> Unit,
    onAddWidget: () -> Unit,
    onAddTile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val idle = state !is BackupState.Working
    Column(modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 18.dp)) {
        PlainIconButton(stringResource(R.string.idea_back), OgmaIcons.Back, OgmaColors.Bone, Modifier.padding(top = 8.dp).offset(x = (-12).dp), onBack)
        Column(Modifier.fillMaxSize().fadeUnderOrb().verticalScroll(rememberScrollState()).padding(bottom = 170.dp)) {
            Heading(R.string.more_backup)
            BackupProgress(state)
            Choice(OgmaIcons.Backup, R.string.more_save, R.string.more_save_detail, OgmaColors.idea(0), onSave, idle)
            Choice(OgmaIcons.Restore, R.string.more_restore, R.string.more_restore_detail, OgmaColors.idea(0), onRestore, idle)
            Choice(OgmaIcons.Document, R.string.more_words, R.string.more_words_detail, OgmaColors.idea(0), onSaveWords, idle)
            Heading(R.string.more_reach)
            Choice(OgmaIcons.Widget, R.string.more_widget, R.string.more_widget_detail, OgmaColors.idea(1), onAddWidget)
            Choice(OgmaIcons.Tile, R.string.more_tile, R.string.more_tile_detail, OgmaColors.idea(1), onAddTile)
        }
    }
}

@Composable
private fun Heading(text: Int) = Text(
    stringResource(text),
    Modifier.padding(top = 18.dp, bottom = 12.dp).semantics { heading() },
    color = OgmaColors.Bone,
    style = MaterialTheme.typography.headlineMedium,
)

@Composable
private fun BackupProgress(state: BackupState) {
    val text = when (state) {
        BackupState.Idle -> return
        is BackupState.Working -> stringResource(R.string.backup_working)
        BackupState.Saved -> stringResource(R.string.backup_saved)
        is BackupState.Failed -> stringResource(state.reason)
        is BackupState.Added -> state.restored.run {
            if (ideas == 0 && notes == 0) {
                stringResource(R.string.backup_nothing_new)
            } else {
                stringResource(
                    R.string.backup_added,
                    pluralStringResource(R.plurals.backup_ideas, ideas, ideas),
                    pluralStringResource(R.plurals.ideas_notes, notes, notes),
                )
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
        Text(
            text,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = if (state is BackupState.Failed) OgmaColors.Ember else OgmaColors.Verdigris,
            style = MaterialTheme.typography.bodyLarge,
        )
        if (state is BackupState.Working) {
            val track = OgmaColors.Bone.copy(alpha = 0.15f)
            val progress = state.progress
            if (progress == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth(), OgmaColors.Verdigris, track)
            } else {
                LinearProgressIndicator({ progress }, Modifier.fillMaxWidth(), OgmaColors.Verdigris, track)
            }
        }
    }
}

/** Hangs from a line like a note does. */
@Composable
private fun Choice(icon: ImageVector, title: Int, detail: Int, color: Color, onClick: () -> Unit, enabled: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .drawBehind {
                val x = 11.dp.toPx()
                val width = 2.dp.toPx()
                drawLine(color, Offset(x, 0f), Offset(x, size.height), width, alpha = 0.55f)
                drawLine(color, Offset(x - 8.dp.toPx(), 27.dp.toPx()), Offset(x + 8.dp.toPx(), 20.dp.toPx()), width, StrokeCap.Round)
            }
            .padding(start = 34.dp, top = 10.dp, bottom = 14.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(title),
                color = if (enabled) OgmaColors.Bone else OgmaColors.Dim,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(stringResource(detail), color = OgmaColors.Mist, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(icon, null, Modifier.padding(top = 2.dp).size(26.dp), color)
    }
}
