package dev.quinton.goa.feature.trivia.quiz

import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.quinton.goa.core.data.trivia.QuizMode
import dev.quinton.goa.core.data.trivia.QuizQuestionUi
import dev.quinton.goa.core.data.trivia.QuizTimerUi
import dev.quinton.goa.core.data.trivia.TriviaQuizUiState
import dev.quinton.goa.core.data.trivia.TriviaText
import dev.quinton.goa.core.designsystem.component.BannerTextButton
import dev.quinton.goa.core.designsystem.component.ConfirmDialog
import dev.quinton.goa.core.designsystem.component.EmptyState
import dev.quinton.goa.core.designsystem.component.GoaButton
import dev.quinton.goa.core.designsystem.component.GoaOutlinedButton
import dev.quinton.goa.core.designsystem.component.GoaPlateTheme
import dev.quinton.goa.core.designsystem.component.GoaProgressBar
import dev.quinton.goa.core.designsystem.component.GoaScreen
import dev.quinton.goa.core.designsystem.component.scaledIconSize
import dev.quinton.goa.core.designsystem.component.slatePlate
import dev.quinton.goa.core.designsystem.theme.GoaTextStyles
import dev.quinton.goa.core.designsystem.theme.Spacing
import dev.quinton.goa.core.domain.trivia.TriviaAnswer
import dev.quinton.goa.core.domain.trivia.TriviaEngine

/**
 * A quiz round: one question at a time, then the round's summary. End (top bar) shows the summary
 * at any point. Leaving with Back once a question is answered asks first: the answers are already
 * saved, but the round's results would go.
 */
@Composable
fun TriviaQuizScreen(
    state: TriviaQuizUiState,
    onAnswer: (TriviaAnswer) -> Unit,
    onNext: () -> Unit,
    onStop: () -> Unit,
    onPractise: () -> Unit,
    onPlayAgain: () -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialConfirmLeave: Boolean = false,
    onLeaderboard: () -> Unit = {},
    /** The screen came into view (true) or left it (false): answer time pauses meanwhile. */
    onVisibleChange: (Boolean) -> Unit = {},
    /** A screen reader is on (true) or off: with one, nothing moves on by itself and Survival's clock rests. */
    onScreenReader: (Boolean) -> Unit = {},
) {
    val playing = state as? TriviaQuizUiState.Playing
    var confirmLeave by rememberSaveable { mutableStateOf(initialConfirmLeave) }
    val askFirst = playing?.started == true
    val back = { if (askFirst) confirmLeave = true else onBack() }
    BackHandler(enabled = askFirst) { confirmLeave = true }
    LifecycleResumeEffect(Unit) {
        onVisibleChange(true)
        onPauseOrDispose { onVisibleChange(false) }
    }
    ScreenReaderEffect(onScreenReader)
    GoaScreen(
        title = when {
            state is TriviaQuizUiState.Summary -> "Round over"
            playing?.challenge == true -> "Challenge"
            playing?.mode == QuizMode.SURVIVAL -> "Survival"
            else -> "Card trivia"
        },
        onBack = back,
        modifier = modifier,
        actions = {
            if (playing != null) {
                BannerTextButton(
                    "End",
                    onClick = onStop,
                    modifier = Modifier.semantics { contentDescription = "End round" },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (state) {
                TriviaQuizUiState.Loading -> CircularProgressIndicator(
                    Modifier.align(Alignment.Center).semantics { contentDescription = "Loading quiz" },
                )

                TriviaQuizUiState.Empty -> EmptyState(
                    icon = Icons.Outlined.Quiz,
                    title = "Nothing to ask",
                    message = "None of the chosen cards print these numbers. Go back and add a number or more cards.",
                    modifier = Modifier.align(Alignment.Center),
                    action = { GoaOutlinedButton(onClick = onDone) { Text("Back to setup") } },
                )

                is TriviaQuizUiState.Playing -> QuizPlaying(state, onAnswer, onNext)

                is TriviaQuizUiState.Summary -> SummaryContent(
                    state,
                    onPractise,
                    onPlayAgain,
                    onDone,
                    Modifier.fillMaxSize(),
                    onLeaderboard = onLeaderboard,
                )
            }
        }
    }
    if (confirmLeave && askFirst) {
        ConfirmDialog(
            title = "Leave this round?",
            message = "Your answers are saved. The round's results won't be.",
            confirmLabel = "See results",
            onConfirm = {
                confirmLeave = false
                onStop()
            },
            dismissLabel = "Leave",
            onDismissButton = {
                confirmLeave = false
                onBack()
            },
            onDismiss = { confirmLeave = false },
            icon = Icons.AutoMirrored.Outlined.ExitToApp,
        )
    }
}

@Composable
private fun QuizPlaying(state: TriviaQuizUiState.Playing, onAnswer: (TriviaAnswer) -> Unit, onNext: () -> Unit) {
    AnswerHaptics(state)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(Spacing.screen),
                ) {
                    QuizHeader(state)
                    Spacer(Modifier.height(Spacing.lg))
                    QuestionPanel(state.question, artHeight = LANDSCAPE_ART)
                }
                Column(Modifier.weight(1f).fillMaxSize()) {
                    val scroll = rememberScrollState()
                    BoxWithConstraints(Modifier.weight(1f)) {
                        val imageMax = imageRoom(maxHeight, padding = Spacing.screen * 2)
                        Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(scroll)
                                .padding(Spacing.screen),
                        ) {
                            AnswerArea(state, onAnswer)
                            Reveal(state, scroll = scroll, imageMaxHeight = imageMax)
                        }
                    }
                    NextBar(state, onNext)
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                // Pinned: where the round is and the score stay in sight, also once answered.
                QuizHeader(
                    state,
                    Modifier
                        .padding(horizontal = Spacing.screen)
                        .padding(top = Spacing.md, bottom = Spacing.sm),
                )
                // A question about one card leads with its painting; one that offers cards is all answers.
                if (state.question is QuizQuestionUi.Number || state.question is QuizQuestionUi.WhoseCard) {
                    NumberQuestion(state, onAnswer, Modifier.weight(1f))
                } else {
                    DuelQuestion(state, onAnswer, Modifier.weight(1f))
                }
                NextBar(state, onNext)
            }
        }
    }
}

/**
 * A card-number question upright. The question (the card's name, whose it is, its painting cropped clear of every
 * printed number, "What is its Defense?") and the answers under it never change size or place when it is answered:
 * the painting takes the room the screen leaves before the answer and keeps it after. The verdict and the whole scan,
 * as large as round 3 had it (up to 300 dp wide), are added under the answers, and the list scrolls to them.
 */
@Composable
private fun NumberQuestion(
    state: TriviaQuizUiState.Playing,
    onAnswer: (TriviaAnswer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val question = state.question
    val scroll = rememberScrollState()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        // The panel without its painting, and the answers, as measured; the painting fills what they leave.
        var foot by remember(state.number) { mutableIntStateOf(0) }
        var panel by remember(state.number) { mutableIntStateOf(0) }
        var artPx by remember(state.number) { mutableIntStateOf(0) }
        val rest = panel - if (artPx > 0) artPx + with(density) { Spacing.md.roundToPx() } else 0
        var kept by remember(state.number) { mutableStateOf<Dp?>(null) }
        // The list's padding and gap, and a margin over Next.
        val room = with(density) { maxHeight - Spacing.md * 4 - rest.toDp() - foot.toDp() }
        val art = kept ?: if (room < MIN_ART) 0.dp else room.coerceAtMost(MAX_ART)
        // Answered: the painting keeps its height, so nothing above the verdict moves.
        if (state.answered && kept == null && rest > 0) SideEffect { kept = art }
        val imageMax = imageRoom(maxHeight, padding = Spacing.md * 2)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = Spacing.screen, vertical = Spacing.md),
        ) {
            QuestionPanel(
                question,
                artHeight = art,
                // The painting is often shorter than its band (never enlarged past sharp): the rest is the panel
                // without the painting as drawn.
                onArtHeight = { artPx = it },
                modifier = Modifier.onSizeChanged { panel = it.height },
            )
            Spacer(Modifier.height(Spacing.md))
            Box(Modifier.onSizeChanged { foot = it.height }) { AnswerArea(state, onAnswer) }
            Reveal(state, scroll = scroll, imageMaxHeight = imageMax)
        }
    }
}

/**
 * A duel or a which-card question upright: the question, the cards to tap, and once answered the verdict with the
 * scans under them.
 */
@Composable
private fun DuelQuestion(
    state: TriviaQuizUiState.Playing,
    onAnswer: (TriviaAnswer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val imageMax = imageRoom(maxHeight, padding = Spacing.md * 2)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = Spacing.screen, vertical = Spacing.md),
        ) {
            QuestionPanel(state.question)
            Spacer(Modifier.height(Spacing.md))
            AnswerArea(state, onAnswer)
            Reveal(state, scroll = scroll, imageMaxHeight = imageMax)
        }
    }
}

/**
 * The tallest a card scan may be so the feedback line and the whole scan fit the visible list
 * ([viewport] high, less its [padding]) once scrolled into view; never below a legible minimum.
 */
@Composable
private fun imageRoom(viewport: Dp, padding: Dp): Dp {
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    return (viewport - padding - FEEDBACK_ROOM * fontScale).coerceAtLeast(MIN_IMAGE_HEIGHT)
}

/** The card's painting in the question: none below this (large text), never taller than this. */
private val MIN_ART = 96.dp
private val MAX_ART = 320.dp

/** The card's painting beside the answers when held sideways. */
private val LANDSCAPE_ART = 120.dp

/** Room for the feedback line (up to two lines) and its spacing above the scan. */
private val FEEDBACK_ROOM = 96.dp
private val MIN_IMAGE_HEIGHT = 160.dp

/** A confirm tick for a right answer, a reject buzz for a wrong one; once per answer. */
@Composable
private fun AnswerHaptics(state: TriviaQuizUiState.Playing) {
    val haptics = LocalHapticFeedback.current
    var felt by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(state.number, state.correct) {
        val correct = state.correct ?: return@LaunchedEffect
        if (felt == state.number) return@LaunchedEffect
        felt = state.number
        if (state.hapticsEnabled) {
            haptics.performHapticFeedback(if (correct) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
        }
    }
}

/**
 * Tells the round whether a screen reader is exploring by touch: then nothing moves on by itself and Survival's
 * clock rests, so every answer can be heard out.
 */
@Composable
private fun ScreenReaderEffect(onScreenReader: (Boolean) -> Unit) {
    val manager = LocalContext.current.getSystemService(AccessibilityManager::class.java) ?: return
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { onScreenReader(it) }
        onScreenReader(manager.isTouchExplorationEnabled)
        manager.addTouchExplorationStateChangeListener(listener)
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
}

/**
 * Where the round is, pinned: the question's number (or Survival's lives and level) on the left, the points with the
 * combo on the right, a Challenge's right answers instead; under them the round's progress, or Survival's clock.
 */
@Composable
private fun QuizHeader(state: TriviaQuizUiState.Playing, modifier: Modifier = Modifier) {
    val length = state.length
    val lives = state.lives
    val spoken = buildString {
        if (lives != null) {
            append("Level ${state.level ?: 1}, ${TriviaText.count(lives, "life", "lives")} left, ")
        }
        append(if (length != null) "question ${state.number} of $length" else "question ${state.number}")
        if (state.showsScore) {
            append(", ${TriviaText.count(state.score, "point")}")
            if (state.combo > 1) append(", combo times ${state.combo}")
        } else {
            append(", ${state.correctCount} right")
        }
        state.playerName?.let { append(", as $it") }
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (lives != null) {
                Lives(lives)
                Spacer(Modifier.width(Spacing.md))
                Text(
                    "Level ${state.level ?: 1}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            } else {
                Text(
                    if (length != null) "${state.number} / $length" else "${state.number}",
                    style = GoaTextStyles.numeric.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                state.playerName?.let {
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (state.showsScore) {
                ScoreReadout(state)
            } else {
                Text(
                    "${state.correctCount} right",
                    style = GoaTextStyles.numeric,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        val timer = state.timer
        when {
            timer != null -> TimerBar(timer, state.number)

            // Survival's clock stopped by the answer: its track stays, so nothing under it moves.
            lives != null -> GoaProgressBar({ 0f }, Modifier.fillMaxWidth().clearAndSetSemantics {})

            length != null -> {
                val done = state.number - if (state.answered) 0 else 1
                GoaProgressBar(
                    { done.toFloat() / length },
                    Modifier.fillMaxWidth().semantics { contentDescription = "$done of $length answered" },
                )
            }
        }
    }
}

/** Survival's lives: a heart each, the lost ones hollow. */
@Composable
private fun Lives(lives: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(TriviaEngine.SURVIVAL_LIVES) { i ->
            val left = i < lives
            Icon(
                if (left) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.run { if (left) error else onSurfaceVariant },
                modifier = Modifier.size(scaledIconSize(22.dp, 1.4f)),
            )
        }
    }
}

/**
 * The points: what the answer just given earned ("+200", while it is on screen), the combo once it is past 1, and
 * the round's total.
 */
@Composable
private fun ScoreReadout(state: TriviaQuizUiState.Playing) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (state.answered && state.points > 0) {
            Text(
                "+${TriviaText.number(state.points)}",
                style = GoaTextStyles.numeric.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
            )
            Spacer(Modifier.width(Spacing.sm))
        }
        if (state.combo > 1) {
            Text(
                "\u00D7${state.combo}",
                style = GoaTextStyles.numeric.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onPrimary,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = Spacing.sm, vertical = 2.dp),
            )
            Spacer(Modifier.width(Spacing.sm))
        }
        Text(
            TriviaText.number(state.score),
            style = GoaTextStyles.numeric.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/**
 * Survival's clock: a bar that empties over what is left of the question's time, from where the round says it
 * stands; still while the round holds it (the screen out of view).
 */
@Composable
private fun TimerBar(timer: QuizTimerUi, question: Int) {
    val start = if (timer.limitMillis <= 0) 0f else timer.leftMillis.toFloat() / timer.limitMillis
    val left = remember(question) { Animatable(start) }
    LaunchedEffect(question, timer) {
        left.snapTo(start)
        if (timer.running) left.animateTo(0f, tween(timer.leftMillis.toInt().coerceAtLeast(0), easing = LinearEasing))
    }
    GoaProgressBar(
        { left.value },
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Time left" },
    )
}

@Composable
private fun NextBar(state: TriviaQuizUiState.Playing, onNext: () -> Unit) {
    GoaPlateTheme {
        Column(Modifier.slatePlate(RectangleShape, brackets = false)) {
            // A right answer moves on by itself: the hairline fills while it waits. Its room is always there.
            val auto = state.autoNextMillis
            if (auto != null) {
                val wait = remember(state.number) { Animatable(0f) }
                LaunchedEffect(state.number) { wait.animateTo(1f, tween(auto.toInt(), easing = LinearEasing)) }
                GoaProgressBar({ wait.value }, Modifier.fillMaxWidth().height(AUTO_NEXT_BAR).clearAndSetSemantics {})
            } else {
                Spacer(Modifier.height(AUTO_NEXT_BAR))
            }
            // Always in its slot, so the answers above never move: off, and saying what it waits for, until answered.
            GoaButton(
                onClick = onNext,
                enabled = state.answered,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.screen, vertical = Spacing.md)
                    .heightIn(min = 56.dp),
            ) {
                Text(
                    when {
                        !state.answered -> "Answer to go on"
                        state.lastQuestion -> "See results"
                        else -> "Next"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

private val AUTO_NEXT_BAR = 3.dp
