package app.ogma

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.lifecycle.withResumed
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import app.ogma.core.audio.RecorderState
import app.ogma.core.designsystem.OgmaColors
import app.ogma.core.designsystem.orbPadding
import app.ogma.core.designsystem.OrbPose
import app.ogma.core.designsystem.OrbStage
import app.ogma.feature.ideas.IdeaRoute
import app.ogma.feature.ideas.IdeasRoute
import app.ogma.feature.ideas.MoreRoute
import app.ogma.feature.ideas.PlaceRoute
import app.ogma.feature.ideas.Undoable
import app.ogma.feature.record.HomeScreen
import app.ogma.feature.record.RecordingProblem
import app.ogma.feature.record.RecordingScreen
import app.ogma.feature.record.RecordingService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object Home : NavKey
@Serializable data object Ideas : NavKey
@Serializable data object More : NavKey

/** A null [id] is the Inbox. [title] lets the name glide over before the idea has loaded. */
@Serializable data class IdeaKey(val id: Long?, val title: String) : NavKey

/** What covers the browsing screens, if anything. Recording always wins, wherever it was started. */
private sealed interface Mode {
    data object Browse : Mode
    data object Recording : Mode
    data class Placing(val noteId: Long, val justRecorded: Boolean) : Mode
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun OgmaApp(viewModel: OgmaViewModel = hiltViewModel()) {
    val session = viewModel.session
    val context = LocalActivity.current ?: return
    val haptics = LocalHapticFeedback.current
    val backStack = rememberNavBackStack(Home)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val recorder = session.state.collectAsStateWithLifecycle()
    val playback = viewModel.player.state.collectAsStateWithLifecycle()
    val saved by session.saved.collectAsStateWithLifecycle()
    var moving by rememberSaveable { mutableStateOf<Long?>(null) }
    val mode by remember {
        derivedStateOf {
            val fresh = saved
            val older = moving
            when {
                fresh != null -> Mode.Placing(fresh.noteId, justRecorded = true)
                recorder.value is RecorderState.Active -> Mode.Recording
                older != null -> Mode.Placing(older, justRecorded = false)
                else -> Mode.Browse
            }
        }
    }

    val undoLabel = stringResource(R.string.undo)
    fun show(text: String, action: String? = null, onAction: () -> Unit = {}, onGone: () -> Unit = {}) {
        snackbar.currentSnackbarData?.dismiss()
        scope.launch {
            val result = try {
                snackbar.showSnackbar(text, action, duration = SnackbarDuration.Long)
            } catch (e: CancellationException) {
                onGone()
                throw e
            }
            if (result == SnackbarResult.ActionPerformed) onAction() else onGone()
        }
    }
    fun message(text: String, undoable: Undoable?) =
        if (undoable == null) show(text) else show(text, undoLabel, undoable.undo, undoable.expire)

    fun goTo(vararg keys: NavKey) {
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        backStack.addAll(keys)
    }
    val back: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }

    val record = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        moving = null
        RecordingService.start(context, (backStack.last() as? IdeaKey)?.id)
    }
    val needsMicrophone = stringResource(R.string.needs_microphone)
    val settingsLabel = stringResource(R.string.settings)
    val permissions = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        if (context.canRecord()) record() else show(needsMicrophone, settingsLabel, onAction = { context.openAppSettings() })
    }
    val recordOrAsk = {
        if (context.canRecord()) {
            record()
        } else {
            permissions.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    val recordRequested by viewModel.recordRequest.pending.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(recordRequested) {
        if (!recordRequested) return@LaunchedEffect
        // The microphone only opens for an app that is fully on screen.
        lifecycle.withResumed {
            viewModel.recordRequest.clear()
            if (recorder.value !is RecorderState.Active) {
                goTo()
                recordOrAsk()
            }
        }
    }

    val problem by session.problem.collectAsStateWithLifecycle()
    val unavailable = stringResource(R.string.microphone_unavailable)
    val widgetByHand = stringResource(R.string.widget_by_hand)
    val tileThere = stringResource(R.string.tile_there)
    val tooShort = stringResource(R.string.too_short)
    LaunchedEffect(problem) {
        when (problem ?: return@LaunchedEffect) {
            RecordingProblem.MicrophoneUnavailable -> show(unavailable)
            RecordingProblem.TooShort -> show(tooShort)
        }
        session.clearProblem()
    }

    val current = mode
    OrbStage(
        pose = when (current) {
            Mode.Recording -> OrbPose.Recording
            is Mode.Placing -> if (current.justRecorded) OrbPose.Saved else OrbPose.Placing
            Mode.Browse -> if (backStack.last() == Home) OrbPose.Home else OrbPose.Docked
        },
        orbLabel = when (current) {
            Mode.Recording -> stringResource(R.string.orb_finish)
            is Mode.Placing -> null
            Mode.Browse -> stringResource(if ((backStack.last() as? IdeaKey)?.id != null) R.string.orb_record_here else R.string.orb_record)
        },
        onOrbClick = {
            if (current == Mode.Recording) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                viewModel.finish()
            } else {
                recordOrAsk()
            }
        },
        energy = {
            val playing = playback.value?.takeIf { it.playing }
            when (val now = recorder.value) {
                is RecorderState.Active -> now.level
                else -> playing?.level ?: 0f
            }
        },
        marks = { saved?.marks ?: (recorder.value as? RecorderState.Active)?.marks.orEmpty() },
    ) {
        val enter = fadeIn(tween(450, 100)) + slideInVertically(tween(600, 100)) { it / 30 }
        val change = enter togetherWith fadeOut(tween(140))
        AnimatedContent(current, transitionSpec = { change }, label = "mode") { shown ->
            when (shown) {
                Mode.Recording -> {
                    // Leaving the app is not finishing: the recording goes on in the notification.
                    BackHandler { context.moveTaskToBack(true) }
                    RecordingScreen(
                        recorder.value,
                        onPause = session::togglePause,
                        onDiscard = { viewModel.discard { show(context.getString(R.string.discarded), undoLabel, it.undo, it.expire) } },
                    )
                }

                is Mode.Placing -> {
                    val leave = {
                        if (shown.justRecorded) {
                            goTo(Ideas)
                            session.clearSaved()
                        } else {
                            moving = null
                        }
                    }
                    BackHandler(onBack = leave)
                    PlaceRoute(
                        noteId = shown.noteId,
                        justRecorded = shown.justRecorded,
                        onPlaced = { id, title ->
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            goTo(Ideas, IdeaKey(id, title))
                            session.clearSaved()
                            moving = null
                        },
                        onLeave = leave,
                    )
                }

                Mode.Browse -> SharedTransitionLayout {
                    NavDisplay(
                        backStack = backStack,
                        onBack = { back() },
                        entryDecorators = listOf(
                            rememberSaveableStateHolderNavEntryDecorator(),
                            rememberViewModelStoreNavEntryDecorator(),
                        ),
                        transitionSpec = { change },
                        popTransitionSpec = { change },
                        predictivePopTransitionSpec = { change },
                        entryProvider = entryProvider {
                            entry<Home> { HomeScreen(onOpenIdeas = { if (backStack.last() == Home) backStack.add(Ideas) }) }
                            entry<Ideas> {
                                IdeasRoute(
                                    onClose = back,
                                    onOpen = { id, title -> if (backStack.last() == Ideas) backStack.add(IdeaKey(id, title)) },
                                    onMore = { if (backStack.last() == Ideas) backStack.add(More) },
                                    onMessage = ::message,
                                    titleModifier = { glidingTitle(it) },
                                )
                            }
                            entry<More> {
                                MoreRoute(
                                    onBack = back,
                                    onAddWidget = { if (!context.offerWidget()) show(widgetByHand) },
                                    onAddTile = { context.offerTile { show(tileThere) } },
                                )
                            }
                            entry<IdeaKey> { key ->
                                IdeaRoute(
                                    ideaId = key.id,
                                    initialTitle = key.title,
                                    onBack = back,
                                    onMove = { moving = it },
                                    onMessage = ::message,
                                    titleModifier = glidingTitle(key.id),
                                )
                            }
                        },
                    )
                }
            }
        }
        Box(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(orbPadding(104.dp))) {
                Snackbar(
                    it,
                    shape = RoundedCornerShape(18.dp),
                    containerColor = OgmaColors.Bone,
                    contentColor = OgmaColors.Night,
                    actionColor = OgmaColors.Night,
                )
            }
        }
    }
}

/** An idea's name moves from its row to the top of its own screen, instead of vanishing and reappearing. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.glidingTitle(ideaId: Long?): Modifier =
    Modifier.sharedBounds(rememberSharedContentState("title-$ideaId"), LocalNavAnimatedContentScope.current)

private fun Context.canRecord() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private fun Context.openAppSettings() =
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
