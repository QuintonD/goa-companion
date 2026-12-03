package dev.quinton.goa.feature.trivia.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.quinton.goa.core.data.trivia.HeroProgressUi
import dev.quinton.goa.core.data.trivia.PlayingAsState
import dev.quinton.goa.core.data.trivia.TodayUi
import dev.quinton.goa.core.data.trivia.TriviaHomeAction
import dev.quinton.goa.core.data.trivia.TriviaHomeUiState
import dev.quinton.goa.core.data.trivia.TriviaText
import dev.quinton.goa.core.designsystem.component.ConfirmDialog
import dev.quinton.goa.core.designsystem.component.EmptyState
import dev.quinton.goa.core.designsystem.component.FootArt
import dev.quinton.goa.core.designsystem.component.GoaButton
import dev.quinton.goa.core.designsystem.component.GoaCard
import dev.quinton.goa.core.designsystem.component.GoaFilterChip
import dev.quinton.goa.core.designsystem.component.GoaOutlinedButton
import dev.quinton.goa.core.designsystem.component.GoaPlate
import dev.quinton.goa.core.designsystem.component.GoaPlateTheme
import dev.quinton.goa.core.designsystem.component.GoaScreen
import dev.quinton.goa.core.designsystem.component.GoaSegment
import dev.quinton.goa.core.designsystem.component.GoaSegmentCheck
import dev.quinton.goa.core.designsystem.component.GoaSegmentedRow
import dev.quinton.goa.core.designsystem.component.GoaSwitch
import dev.quinton.goa.core.designsystem.component.HeroPortrait
import dev.quinton.goa.core.designsystem.component.IdentitySelector
import dev.quinton.goa.core.designsystem.component.PlateShape
import dev.quinton.goa.core.designsystem.component.ScreenFoot
import dev.quinton.goa.core.designsystem.component.SectionHeader
import dev.quinton.goa.core.designsystem.component.UnverifiedBadge
import dev.quinton.goa.core.designsystem.component.scaledIconSize
import dev.quinton.goa.core.designsystem.component.slatePlate
import dev.quinton.goa.core.designsystem.theme.GoaTextStyles
import dev.quinton.goa.core.designsystem.theme.GoaTheme
import dev.quinton.goa.core.designsystem.theme.Spacing
import dev.quinton.goa.core.domain.trivia.AnswerStyle
import dev.quinton.goa.core.domain.trivia.CardGroup
import dev.quinton.goa.core.domain.trivia.HeroMedal
import dev.quinton.goa.core.domain.trivia.TriviaChallenge
import dev.quinton.goa.core.domain.trivia.TriviaConfig
import dev.quinton.goa.core.domain.trivia.TriviaStat
import dev.quinton.goa.feature.trivia.ui.MasteryBar
import dev.quinton.goa.feature.trivia.ui.MasteryLegend
import dev.quinton.goa.feature.trivia.ui.SetupLabel
import dev.quinton.goa.feature.trivia.ui.learnedColor
import dev.quinton.goa.feature.trivia.ui.learningColor
import dev.quinton.goa.feature.trivia.ui.newColor
import dev.quinton.goa.feature.trivia.ui.spokenUnverified

/**
 * Trivia home: Practice, Survival or Challenge first, then who is playing. Practice leads with the day (the goal,
 * the streak and what the next session asks), then the overall progress, a quiz of the player's own making and
 * progress per hero; Survival and Challenge show their fixed rounds. The mode's one Start is pinned at the bottom,
 * the leaderboard on the top bar (ADR-028, ADR-032, ADR-091).
 */
@Suppress("LongParameterList")
@Composable
fun TriviaHomeScreen(
    state: TriviaHomeUiState,
    onAction: (TriviaHomeAction) -> Unit,
    onStart: () -> Unit,
    onStartHero: (heroId: String) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialHeroPicker: Boolean = false,
    onChallenge: () -> Unit = {},
    onLeaderboard: () -> Unit = {},
    playingAsActions: PlayingAsActions = PlayingAsActions(),
    initialPlayingAsPicker: PlayingAsPicker? = null,
    initialMode: TriviaMode = TriviaMode.PRACTICE,
    /** Starts the quiz of the player's own making (Practice's "Custom quiz"); [onStart] is the day's session. */
    onStartCustom: () -> Unit = {},
    onSurvival: () -> Unit = {},
    initialCustomOpen: Boolean = false,
) {
    val ready = state as? TriviaHomeUiState.Ready
    var menu by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var picker by rememberSaveable { mutableStateOf(initialHeroPicker) }
    var playingAsPicker by rememberSaveable { mutableStateOf(initialPlayingAsPicker) }
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    BoxWithConstraints(modifier) {
        val trophyInBar = leaderboardInBar(maxWidth)
        GoaScreen(
            title = HOME_TITLE,
            onBack = onBack,
            actions = {
                if (ready != null) {
                    if (trophyInBar) {
                        IconButton(onClick = onLeaderboard) {
                            Icon(Icons.Outlined.EmojiEvents, contentDescription = "Leaderboard")
                        }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (!trophyInBar) {
                                DropdownMenuItem(
                                    text = { Text("Leaderboard") },
                                    leadingIcon = { Icon(Icons.Outlined.EmojiEvents, contentDescription = null) },
                                    onClick = {
                                        menu = false
                                        onLeaderboard()
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Reset progress") },
                                leadingIcon = { Icon(Icons.Outlined.RestartAlt, contentDescription = null) },
                                enabled = ready.stored.mastered + ready.stored.learning > 0,
                                onClick = {
                                    menu = false
                                    confirmReset = true
                                },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (state) {
                    TriviaHomeUiState.Loading -> CircularProgressIndicator(
                        Modifier.align(Alignment.Center).semantics { contentDescription = "Loading trivia" },
                    )

                    TriviaHomeUiState.Unavailable -> EmptyState(
                        icon = Icons.Outlined.Quiz,
                        title = "No heroes to quiz",
                        message = "The bundled hero data couldn't be read, so there are no card numbers to learn.",
                        modifier = Modifier.align(Alignment.Center),
                    )

                    is TriviaHomeUiState.Ready -> HomeContent(
                        state = state,
                        mode = mode,
                        onMode = { mode = it },
                        onAction = onAction,
                        onStart = onStart,
                        onStartCustom = onStartCustom,
                        onSurvival = onSurvival,
                        initialCustomOpen = initialCustomOpen,
                        onStartHero = onStartHero,
                        onChooseHeroes = { picker = true },
                        onChoosePlayer = { playingAsPicker = PlayingAsPicker.CHOOSE },
                        onChallenge = {
                            // A Challenge goes on the board under a name: Guest picks one first.
                            if (state.playingAs.isGuest) playingAsPicker = PlayingAsPicker.CHALLENGE else onChallenge()
                        },
                    )
                }
            }
        }
    }
    val pickerMode = playingAsPicker
    if (ready != null && pickerMode != null) {
        PlayingAsSheet(
            state = ready.playingAs,
            mode = pickerMode,
            actions = playingAsActions,
            onDismiss = { playingAsPicker = null },
        )
    }
    if (ready != null && picker) {
        HeroPickerSheet(
            options = ready.heroOptions,
            selected = ready.setup.heroIds,
            ownedOnly = ready.ownedOnly,
            ownedCount = ready.ownedHeroCount,
            onToggle = { onAction(TriviaHomeAction.ToggleHero(it)) },
            onAll = { onAction(TriviaHomeAction.AllHeroes) },
            onDismiss = { picker = false },
        )
    }
    if (ready != null && confirmReset) {
        val learned = ready.stored.mastered
        val learning = ready.stored.learning
        ConfirmDialog(
            title = "Reset progress?",
            message = buildString {
                append("This forgets ")
                append(TriviaText.count(learned, "learned number"))
                if (learning > 0) append(" and ${TriviaText.count(learning, "number")} you're still learning")
                append(". Every card number starts again as new. This can't be undone.")
            },
            confirmLabel = "Reset",
            destructive = true,
            icon = Icons.Outlined.RestartAlt,
            onConfirm = {
                confirmReset = false
                onReset()
            },
            onDismiss = { confirmReset = false },
        )
    }
}

/**
 * What the home starts: the day's practice, a Survival run on three lives (ADR-091), or the fixed, ranked
 * Challenge (ADR-032).
 */
enum class TriviaMode { PRACTICE, SURVIVAL, CHALLENGE }

@Suppress("LongParameterList")
@Composable
private fun HomeContent(
    state: TriviaHomeUiState.Ready,
    mode: TriviaMode,
    onMode: (TriviaMode) -> Unit,
    onAction: (TriviaHomeAction) -> Unit,
    onStart: () -> Unit,
    onStartCustom: () -> Unit,
    onSurvival: () -> Unit,
    initialCustomOpen: Boolean,
    onStartHero: (String) -> Unit,
    onChooseHeroes: () -> Unit,
    onChoosePlayer: () -> Unit,
    onChallenge: () -> Unit,
) {
    val padded = Modifier.padding(horizontal = Spacing.screen)
    val challenge = mode == TriviaMode.CHALLENGE
    var optionsOpen by rememberSaveable { mutableStateOf(initialCustomOpen) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= WIDE_START_BAR
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // The Challenge's page is short: it ends in the leaderboards' hall of banners, not in empty navy.
                if (challenge) ScreenFoot(FootArt.HALL)
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = Spacing.md, bottom = Spacing.xl),
                ) {
                    // The choice first: practice on your own setup, or the Challenge that is the same for everyone.
                    item(key = "mode") { ModeChoice(mode, onMode, padded) }
                    item(key = "playing-as") {
                        PlayingAsRow(state.playingAs, mode, onChoosePlayer, padded.padding(top = Spacing.md))
                    }
                    if (challenge) {
                        item(key = "challenge") { ChallengeCard(padded.padding(top = Spacing.md)) }
                    } else if (mode == TriviaMode.SURVIVAL) {
                        item(key = "survival") { SurvivalCard(state.survivalBest, padded.padding(top = Spacing.md)) }
                    } else {
                        // The day first: the goal, the streak and what the next session asks. A tap starts it too.
                        item(key = "today") { TodayPlate(state.today, onStart, padded.padding(top = Spacing.md)) }
                        item(key = "overall") { MasteryHeader(state, padded.padding(top = Spacing.lg)) }
                        // The setup folded into one row that says what the quiz is; it opens in place.
                        item(key = "setup-title") {
                            val toggle = { optionsOpen = !optionsOpen }
                            QuizOptionsRow(state, optionsOpen, toggle, padded.padding(top = Spacing.lg))
                        }
                        if (optionsOpen) {
                            item(key = "setup") {
                                SetupBlock(state, onAction, onChooseHeroes, padded.padding(top = Spacing.md))
                            }
                            item(key = "setup-start") {
                                CustomStart(state, onStartCustom, padded.padding(top = Spacing.md))
                            }
                        }
                        item(key = "heroes-title") {
                            SectionHeader(
                                "By hero",
                                padded,
                            )
                        }
                        items(state.heroes, key = { "hero-${it.heroId}" }) { hero ->
                            GoaPlate(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.screen, vertical = Spacing.xs)
                                    .clip(PlateShape),
                                brackets = false,
                                contentPadding = PaddingValues(0.dp),
                            ) {
                                HeroProgressRow(hero, onClick = { onStartHero(hero.heroId) })
                            }
                        }
                    }
                }
            }
            // Pinned: the live line and the one Start for the chosen mode, however far the list is scrolled.
            val start = when (mode) {
                TriviaMode.PRACTICE -> onStart
                TriviaMode.SURVIVAL -> onSurvival
                TriviaMode.CHALLENGE -> onChallenge
            }
            StartBar(mode, start, wide)
        }
    }
}

/** Practice, Survival or Challenge, side by side: the one choice the home's Start depends on. */
@Composable
private fun ModeChoice(mode: TriviaMode, onMode: (TriviaMode) -> Unit, modifier: Modifier) {
    // Three names don't always fit side by side (large text, a narrow phone): then they wrap as chips instead of being
    // cut short.
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleSmall
    val density = LocalDensity.current
    val labels = TriviaMode.entries.map(::modeLabel)
    val needed = remember(labels, style, density) {
        with(density) {
            labels.sumOf { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }.toDp()
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val fits = needed + (scaledIconSize(18.dp, 1.4f) + SEGMENT_CHROME) * labels.size <= maxWidth
        if (fits) ModeSegments(mode, onMode) else ModeChips(mode, onMode)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModeChips(mode: TriviaMode, onMode: (TriviaMode) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        TriviaMode.entries.forEach { option ->
            GoaFilterChip(selected = option == mode, onClick = { onMode(option) }, label = modeLabel(option))
        }
    }
}

/** What a segment needs besides its label and icon: the icon's gap and the segment's padding. */
private val SEGMENT_CHROME = 36.dp

@Composable
private fun ModeSegments(mode: TriviaMode, onMode: (TriviaMode) -> Unit) {
    GoaSegmentedRow(Modifier.fillMaxWidth()) {
        TriviaMode.entries.forEach { option ->
            val selected = option == mode
            GoaSegment(
                selected = selected,
                onClick = { onMode(option) },
                // The mode's own mark until chosen, then the shared bronze check.
                icon = {
                    if (selected) {
                        GoaSegmentCheck(true)
                    } else {
                        Icon(
                            when (option) {
                                TriviaMode.PRACTICE -> Icons.Outlined.School
                                TriviaMode.SURVIVAL -> Icons.Outlined.FavoriteBorder
                                TriviaMode.CHALLENGE -> Icons.Outlined.Bolt
                            },
                            contentDescription = null,
                            modifier = Modifier.size(scaledIconSize(18.dp, 1.4f)),
                        )
                        Spacer(Modifier.width(Spacing.xs))
                    }
                },
            ) {
                Text(modeLabel(option), style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
        }
    }
}

internal fun modeLabel(mode: TriviaMode): String = when (mode) {
    TriviaMode.PRACTICE -> "Practice"
    TriviaMode.SURVIVAL -> "Survival"
    TriviaMode.CHALLENGE -> "Challenge"
}

/**
 * The day (ADR-091): the goal as a ring that fills with right answers, the run of days it was met, and what the
 * next session asks (numbers whose rest is over, then new ones from the hero in focus). The whole plate starts it.
 */
@Composable
private fun TodayPlate(today: TodayUi, onStart: () -> Unit, modifier: Modifier) {
    val goal = today.goal
    val session = when {
        today.size == 0 -> "All caught up"
        today.due == 0 -> "${today.fresh} new"
        today.fresh == 0 -> "${today.due} to review"
        else -> "${today.due} to review · ${today.fresh} new"
    }
    val spoken = buildString {
        append("Today: ${goal.right} of ${goal.goal} right answers")
        if (goal.streak > 0) append(", ${TriviaText.count(goal.streak, "day")} in a row")
        append(". Next: $session")
        today.focus?.let { append(" from ${it.name}") }
    }
    GoaPlate(
        onClick = onStart,
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken },
    ) {
        Row(Modifier.padding(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            GoalRing(goal.right, goal.goal, Modifier.size(scaledIconSize(64.dp, maxScale = 1.5f)))
            Spacer(Modifier.width(Spacing.lg))
            Column(Modifier.weight(1f)) {
                Text("Today", style = GoaTextStyles.sectionHead, color = GoaTheme.colors.heading)
                Text(session, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                today.focus?.let { hero ->
                    Spacer(Modifier.height(Spacing.xs))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HeroPortrait(
                            heroId = hero.heroId,
                            portrait = hero.portrait,
                            contentDescription = null,
                            modifier = Modifier.size(scaledIconSize(22.dp, maxScale = 1.5f)),
                            shape = CircleShape,
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        Text(
                            hero.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (goal.streak > 0) {
                Spacer(Modifier.width(Spacing.sm))
                StreakBadge(goal.streak)
            }
        }
    }
}

/** The day's goal: a ring filled by the share of it reached, the right answers so far in the middle. */
@Composable
internal fun GoalRing(right: Int, goal: Int, modifier: Modifier = Modifier) {
    val track = newColor()
    val fill = if (right >= goal) learnedColor() else learningColor()
    val share = if (goal <= 0) 0f else (right.toFloat() / goal).coerceIn(0f, 1f)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * RING_STROKE
            val inset = stroke / 2
            val arc = Size(size.width - stroke, size.height - stroke)
            drawArc(
                track,
                0f,
                FULL_TURN,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arc,
                style = Stroke(stroke),
            )
            if (share > 0f) {
                drawArc(
                    fill,
                    startAngle = TOP_OF_RING,
                    sweepAngle = FULL_TURN * share,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arc,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        if (right >= goal) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = fill,
                modifier = Modifier.size(scaledIconSize(28.dp, maxScale = 1.5f)),
            )
        } else {
            Text(
                "$right",
                style = GoaTextStyles.numeric.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

private const val RING_STROKE = 0.12f
private const val FULL_TURN = 360f
private const val TOP_OF_RING = -90f

/** The run of days the goal was met: a flame and the count. */
@Composable
internal fun StreakBadge(days: Int, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Outlined.LocalFireDepartment,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(scaledIconSize(22.dp)),
        )
        Text("$days", style = GoaTextStyles.numeric, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

/** Survival (ADR-091) as it is: three lives, and the best run on this phone once there is one. */
@Composable
private fun SurvivalCard(best: Int, modifier: Modifier) {
    val spoken = "Survival: three lives, the cards get tougher every level" +
        if (best > 0) ". Best ${TriviaText.number(best)} points" else ""
    GoaCard(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            repeat(SURVIVAL_HEARTS) {
                Icon(
                    Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(scaledIconSize(28.dp)),
                )
                Spacer(Modifier.width(Spacing.xs))
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            "Three lives, tougher every level",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (best > 0) {
            Spacer(Modifier.height(Spacing.md))
            Text(
                TriviaText.number(best),
                style = GoaTextStyles.timerDigitsSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
            Text(
                "Best",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val SURVIVAL_HEARTS = 3

/** The custom quiz's own Start, under its setup, with the live count or why it is off. */
@Composable
private fun CustomStart(state: TriviaHomeUiState.Ready, onStart: () -> Unit, modifier: Modifier) {
    val note = startNote(state)
    Column(modifier.fillMaxWidth()) {
        Text(
            "${TriviaText.count(
                state.selection.total,
                "number",
            )} · ${TriviaText.number(state.selection.mastered)} learned",
            style = GoaTextStyles.numeric,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (note != null) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.run { if (state.canStart) onSurfaceVariant else error },
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        GoaOutlinedButton(
            onClick = onStart,
            enabled = state.canStart,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Text("Start custom quiz", style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
}

/**
 * The Challenge (ADR-032) as it is: the fixed round of [TriviaChallenge.CONFIG] (every number, every card group,
 * four choices, duels), the same for everyone; each player's best one is on the board.
 */
@Composable
private fun ChallengeCard(modifier: Modifier) {
    GoaCard(modifier.fillMaxWidth()) {
        Text(
            "${TriviaChallenge.QUESTIONS} questions on every hero",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * "Playing as Sam ›" with the player's crest, the shared [IdentitySelector]; the line under it says whether the rounds
 * go on the leaderboard, and a note when the player isn't this phone's "You" (whose learning progress this is).
 */
@Composable
private fun PlayingAsRow(playing: PlayingAsState, mode: TriviaMode, onClick: () -> Unit, modifier: Modifier) {
    val name = playing.player?.name ?: "Guest"
    val isMe = playing.player?.let { it.id == playing.me?.id } == true
    val subtitle = rankLine(playing, mode)
    val note = playingAsNote(playing)
    Column(modifier.fillMaxWidth()) {
        IdentitySelector(
            title = "Playing as $name",
            scope = subtitle,
            avatar = { size -> PlayingAvatar(playing.player, size = size, showFace = true) },
            onClick = onClick,
            onClickLabel = "Change who's playing",
            spoken = "Playing as $name" + (if (isMe) ", you" else "") + ", $subtitle",
            tag = if (isMe) {
                { YouTag() }
            } else {
                null
            },
        )
        if (note != null) {
            Text(
                note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }
    }
}

/**
 * When the player isn't this phone's "You": whose learning progress this is (where the rounds go is
 * the row's own line). Null when they are, or when no "You" is set (then anyone's rounds teach this
 * phone).
 */
internal fun playingAsNote(playing: PlayingAsState): String? = TriviaText.playingAsNote(playing)

/**
 * Mastery as one header, not a panel: the learned figure large (Inter, as every score), what it counts in the
 * section's Cinzel, the bar and its legend under it.
 */
@Composable
private fun MasteryHeader(state: TriviaHomeUiState.Ready, modifier: Modifier) {
    val overall = state.overall
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.semantics(mergeDescendants = true) {
                heading()
                contentDescription = "${TriviaText.number(overall.mastered)} of " +
                    "${TriviaText.number(overall.total)} numbers learned"
            },
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                TriviaText.number(overall.mastered),
                style = MasteryFigure,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.alignByBaseline(),
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                "of ${TriviaText.number(overall.total)} learned",
                style = GoaTextStyles.sectionHead,
                color = GoaTheme.colors.heading,
                modifier = Modifier.alignByBaseline(),
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        MasteryBar(overall, height = 8.dp)
        Spacer(Modifier.height(Spacing.sm))
        MasteryLegend(overall)
    }
}

/**
 * A quiz of the player's own making folded into one row: "Custom quiz" and what is set ("All heroes · all numbers ·
 * all cards · 4 choices · 10 questions"), wrapping, never cut; a tap opens the setup under it (and closes it again).
 */
@Composable
private fun QuizOptionsRow(state: TriviaHomeUiState.Ready, open: Boolean, onToggle: () -> Unit, modifier: Modifier) {
    val summary = quizSummary(state)
    GoaPlate(
        onClick = onToggle,
        brackets = false,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Custom quiz: $summary"
                stateDescription = if (open) "Expanded" else "Collapsed"
            },
    ) {
        Row(
            Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Custom quiz",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            Icon(
                Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(scaledIconSize(24.dp)).rotate(if (open) 180f else 0f),
            )
        }
    }
}

/** The learned figure: Inter bold, 28 sp, as every score. */
private val MasteryFigure =
    GoaTextStyles.scoreLarge.copy(fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)

/** "All heroes · all numbers · all cards · 4 choices · 10 questions": the setup in one line of words. */
internal fun quizSummary(state: TriviaHomeUiState.Ready): String {
    val setup = state.setup
    val names = state.selectedHeroNames
    val heroes = when {
        names.isEmpty() -> if (state.ownedOnly) "All heroes you own" else "All heroes"
        names.size <= 2 -> names.joinToString(", ")
        else -> "${names.take(2).joinToString(", ")} +${names.size - 2}"
    }
    val numbers = if (setup.stats.size == TriviaStat.entries.size) {
        "all numbers"
    } else {
        TriviaStat.entries.filter { it in setup.stats }.joinToString(", ") { TriviaText.stat(it) }
    }
    val cards = if (setup.groups.size == CardGroup.entries.size) {
        "all cards"
    } else {
        CardGroup.entries.filter { it in setup.groups }.joinToString(", ") { TriviaText.group(it) }
    }
    val answers = when (setup.answerStyle) {
        AnswerStyle.CHOICES -> "4\u00A0choices"
        AnswerStyle.RECALL -> "recall"
        AnswerStyle.ADAPTIVE -> "adaptive"
    }
    val length = if (setup.length == TriviaConfig.ENDLESS) "endless" else "${setup.length}\u00A0questions"
    // A no-break space before each dot: a wrapped line never starts with one.
    return listOf(heroes, numbers, cards, answers, length).joinToString("\u00A0· ")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupBlock(
    state: TriviaHomeUiState.Ready,
    onAction: (TriviaHomeAction) -> Unit,
    onChooseHeroes: () -> Unit,
    modifier: Modifier,
) {
    val setup = state.setup
    val chipSpacing = Arrangement.spacedBy(Spacing.sm)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        // Heroes
        Column {
            SetupLabel("Heroes")
            HeroScopeRow(state, onChooseHeroes)
        }
        Column {
            SetupLabel("Numbers")
            FlowRow(
                horizontalArrangement = chipSpacing,
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                TriviaStat.entries.forEach { stat ->
                    GoaFilterChip(
                        selected = stat in setup.stats,
                        onClick = { onAction(TriviaHomeAction.ToggleStat(stat)) },
                        label = TriviaText.stat(stat),
                    )
                }
            }
        }
        Column {
            SetupLabel("Cards")
            FlowRow(
                horizontalArrangement = chipSpacing,
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                CardGroup.entries.forEach { group ->
                    GoaFilterChip(
                        selected = group in setup.groups,
                        onClick = { onAction(TriviaHomeAction.ToggleGroup(group)) },
                        label = TriviaText.group(group),
                    )
                }
            }
        }
        Column {
            SetupLabel("Answer with")
            FlowRow(
                horizontalArrangement = chipSpacing,
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                GoaFilterChip(
                    selected = setup.answerStyle == AnswerStyle.CHOICES,
                    onClick = { onAction(TriviaHomeAction.SetAnswerStyle(AnswerStyle.CHOICES)) },
                    label = "4 choices",
                )
                GoaFilterChip(
                    selected = setup.answerStyle == AnswerStyle.RECALL,
                    onClick = { onAction(TriviaHomeAction.SetAnswerStyle(AnswerStyle.RECALL)) },
                    label = "Recall",
                )
                // Four choices for a new number, recall once it is half learned.
                GoaFilterChip(
                    selected = setup.answerStyle == AnswerStyle.ADAPTIVE,
                    onClick = { onAction(TriviaHomeAction.SetAnswerStyle(AnswerStyle.ADAPTIVE)) },
                    label = "Adaptive",
                )
            }
        }
        Column {
            SetupLabel("Questions")
            FlowRow(
                horizontalArrangement = chipSpacing,
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                TriviaConfig.LENGTHS.forEach { length ->
                    GoaFilterChip(
                        selected = setup.length == length,
                        onClick = { onAction(TriviaHomeAction.SetLength(length)) },
                        label = TriviaText.length(length),
                    )
                }
            }
        }
        Column {
            SwitchRow("Mixed questions", state.setup.duels) { onAction(TriviaHomeAction.SetDuels(it)) }
            SwitchRow("Auto-next", state.setup.autoNext) { onAction(TriviaHomeAction.SetAutoNext(it)) }
        }
    }
}

@Composable
private fun HeroScopeRow(state: TriviaHomeUiState.Ready, onChooseHeroes: () -> Unit) {
    val names = state.selectedHeroNames
    val summary = when {
        names.isEmpty() -> if (state.ownedOnly) "All heroes you own" else "All heroes"
        names.size <= 2 -> names.joinToString(", ")
        else -> "${names.take(2).joinToString(", ")} +${names.size - 2}"
    }
    // All heroes = the owned ones; the options also list a chosen hero outside them.
    val count = if (names.isEmpty()) state.ownedHeroCount else names.size
    GoaPlate(
        onClick = onChooseHeroes,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics { contentDescription = "Heroes: $summary, ${TriviaText.count(count, "hero", "heroes")}" },
    ) {
        Row(
            Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    TriviaText.count(count, "hero", "heroes"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            Text(
                "Choose",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** A named switch of the setup: the name says what it does when on. */
@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(Spacing.md))
        GoaSwitch(checked = checked, onCheckedChange = null)
    }
}

/** The bar pinned under the home's list: the chosen mode's one Start, as wide as the screen (capped when wide). */
@Composable
private fun StartBar(mode: TriviaMode, onStart: () -> Unit, wide: Boolean) {
    GoaPlateTheme {
        Box(
            Modifier
                .slatePlate(RectangleShape, brackets = false)
                .fillMaxWidth()
                .padding(horizontal = Spacing.screen, vertical = Spacing.md),
            contentAlignment = Alignment.CenterEnd,
        ) {
            StartButton(
                mode,
                enabled = true,
                onStart,
                if (wide) Modifier.widthIn(min = 240.dp) else Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun StartButton(mode: TriviaMode, enabled: Boolean, onStart: () -> Unit, modifier: Modifier) {
    GoaButton(onClick = onStart, enabled = enabled, modifier = modifier.heightIn(min = 56.dp)) {
        Icon(
            when (mode) {
                TriviaMode.PRACTICE -> Icons.Outlined.PlayArrow
                TriviaMode.SURVIVAL -> Icons.Filled.Favorite
                TriviaMode.CHALLENGE -> Icons.Outlined.Bolt
            },
            contentDescription = null,
            modifier = Modifier.size(scaledIconSize(20.dp)),
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(startLabel(mode), style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
}

internal fun startLabel(mode: TriviaMode): String = when (mode) {
    TriviaMode.PRACTICE -> "Start practice"
    TriviaMode.SURVIVAL -> "Start survival"
    TriviaMode.CHALLENGE -> "Start challenge"
}

/** Under "Playing as": whether this player's rounds are ranked, in the chosen mode. */
internal fun rankLine(playing: PlayingAsState, mode: TriviaMode): String = when {
    mode == TriviaMode.CHALLENGE && playing.isGuest -> "Choose a player: a Challenge is ranked by name"
    mode == TriviaMode.CHALLENGE -> "Ranked on the Challenge leaderboard"
    playing.isGuest -> "Practice only · unranked"
    else -> "Rounds count on the Practice leaderboard"
}

/**
 * "Card trivia" must never be clipped (S25 Ultra: 384 dp wide). The title is measured; when it and
 * the Leaderboard icon don't both fit beside Back and the menu, or at large text, Leaderboard is
 * the menu's first item instead (as the timer header does with its tools).
 */
@Composable
private fun leaderboardInBar(width: Dp): Boolean {
    val density = LocalDensity.current
    if (density.fontScale >= LARGE_FONT_SCALE) return false
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleLarge
    return remember(width, density, style) {
        val title = with(density) {
            measurer.measure(HOME_TITLE, style, maxLines = 1, softWrap = false).size.width.toDp()
        }
        width - TOP_BAR_FIXED - title >= TOP_BAR_ICON
    }
}

private const val HOME_TITLE = "Card trivia"
private const val LARGE_FONT_SCALE = 1.5f
private val TOP_BAR_ICON = 48.dp

/** Back and the title's inset (56 dp), the bar's end padding (4 dp), the menu icon and a margin. */
private val TOP_BAR_FIXED = 56.dp + 4.dp + TOP_BAR_ICON + 8.dp

@Composable
private fun HeroProgressRow(hero: HeroProgressUi, onClick: () -> Unit) {
    val p = hero.progress
    val canQuiz = p.total > 0
    val spoken = buildString {
        append(hero.name)
        append(spokenUnverified(hero.verified))
        append(", ${p.mastered} of ${TriviaText.count(p.total, "number")} learned")
        medalName(hero.medal)?.let { append(", $it medal") }
        if (p.learning > 0) append(", ${p.learning} learning")
        if (hero.due > 0) append(", ${hero.due} to review")
    }
    // Only what the figure and the bar can't show: numbers still being learned (striped) and those due again.
    val detail = listOfNotNull(
        "${TriviaText.number(p.learning)} learning".takeIf { p.learning > 0 },
        "${TriviaText.number(hero.due)} to review".takeIf { hero.due > 0 },
    ).joinToString(" \u00B7 ")
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = canQuiz, onClickLabel = "Practise ${hero.name}", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
    ) {
        Row(
            Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeroPortrait(
                heroId = hero.heroId,
                portrait = hero.portrait,
                contentDescription = null,
                modifier = Modifier.size(scaledIconSize(44.dp, maxScale = 1.5f)),
                shape = CircleShape,
            )
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            hero.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!hero.verified) {
                            Spacer(Modifier.width(Spacing.sm))
                            UnverifiedBadge()
                        }
                    }
                    Spacer(Modifier.width(Spacing.sm))
                    MedalIcon(hero.medal)
                    Text(
                        "${p.mastered}/${p.total}",
                        style = GoaTextStyles.numeric,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(Spacing.xs + 2.dp))
                MasteryBar(p, height = 6.dp)
                if (detail.isNotEmpty()) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Spacing.xs),
                    )
                }
            }
            Spacer(Modifier.width(Spacing.sm))
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = if (canQuiz) MaterialTheme.colorScheme.onSurfaceVariant else Color.Transparent,
            )
        }
    }
}

/** "bronze", "silver", "gold", or null without a medal. */
internal fun medalName(medal: HeroMedal): String? = when (medal) {
    HeroMedal.NONE -> null
    HeroMedal.BRONZE -> "bronze"
    HeroMedal.SILVER -> "silver"
    HeroMedal.GOLD -> "gold"
}

/** A hero's medal before its count: bronze from a quarter of the deck learned, silver from 60%, gold when all is. */
@Composable
internal fun MedalIcon(medal: HeroMedal, modifier: Modifier = Modifier, size: Dp = 18.dp) {
    val tint = when (medal) {
        HeroMedal.NONE -> return
        HeroMedal.BRONZE -> GoaTheme.colors.bronzeInk
        HeroMedal.SILVER -> GoaTheme.colors.cardSilver
        HeroMedal.GOLD -> GoaTheme.colors.cardGold
    }
    Icon(
        Icons.Filled.MilitaryTech,
        contentDescription = null,
        tint = tint,
        modifier = modifier.padding(end = Spacing.xs).size(scaledIconSize(size)),
    )
}

/**
 * Why Start is off ("No Ultimate card of the heroes you own prints Initiative."), or a warning for
 * a pool smaller than the round (questions repeat). The claim comes from the counted facts of the
 * quiz's own scope (chosen heroes, owned heroes or every hero) and names that scope, so it is true
 * as written.
 */
internal fun startNote(state: TriviaHomeUiState.Ready): String? = TriviaText.startNote(state)

/** From this width the start bar puts its text and button side by side. */
private val WIDE_START_BAR = 560.dp
