package dev.quinton.goa.feature.trivia.quiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.quinton.goa.core.data.trivia.HeroGainUi
import dev.quinton.goa.core.data.trivia.MissUi
import dev.quinton.goa.core.data.trivia.QuizMode
import dev.quinton.goa.core.data.trivia.TriviaCardUi
import dev.quinton.goa.core.data.trivia.TriviaQuizUiState
import dev.quinton.goa.core.data.trivia.TriviaText
import dev.quinton.goa.core.designsystem.component.CardTitle
import dev.quinton.goa.core.designsystem.component.GoaButton
import dev.quinton.goa.core.designsystem.component.GoaCard
import dev.quinton.goa.core.designsystem.component.GoaOutlinedButton
import dev.quinton.goa.core.designsystem.component.HeroPortrait
import dev.quinton.goa.core.designsystem.component.PlateStyle
import dev.quinton.goa.core.designsystem.component.SectionHeader
import dev.quinton.goa.core.designsystem.component.scaledIconSize
import dev.quinton.goa.core.designsystem.theme.GoaTextStyles
import dev.quinton.goa.core.designsystem.theme.Spacing
import dev.quinton.goa.core.domain.trivia.DailyGoal
import dev.quinton.goa.feature.trivia.home.GoalRing
import dev.quinton.goa.feature.trivia.home.MedalIcon
import dev.quinton.goa.feature.trivia.home.StreakBadge
import dev.quinton.goa.feature.trivia.home.medalName
import dev.quinton.goa.feature.trivia.ui.CardKindLine
import dev.quinton.goa.feature.trivia.ui.HeroLine
import dev.quinton.goa.feature.trivia.ui.spokenUnverified

/**
 * The end of a round: score, best streak, newly learned numbers, the misses and what next. A
 * Challenge adds its answer time and the player's place on the board (ADR-032).
 */
@Composable
internal fun SummaryContent(
    state: TriviaQuizUiState.Summary,
    onPractise: () -> Unit,
    onPlayAgain: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onLeaderboard: () -> Unit = {},
) {
    val onBoard = state.challenge?.finished == true && state.playerName != null
    // After a Challenge the phone goes round the table: Leaderboard, Play again and Done sit right
    // under the score, not below up to 20 missed cards. A practice round keeps them after its misses.
    val actionsFirst = state.challenge != null
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screen, vertical = Spacing.lg),
    ) {
        ScoreCard(state)
        state.daily?.let { daily ->
            Spacer(Modifier.height(Spacing.md))
            DailyRow(daily, state.goalMet)
        }
        if (state.gains.isNotEmpty()) {
            SectionHeader("Heroes")
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                state.gains.forEach { GainRow(it) }
            }
        }
        if (actionsFirst) {
            Spacer(Modifier.height(Spacing.lg))
            SummaryActions(state, onBoard, onPractise, onPlayAgain, onDone, onLeaderboard)
        }
        if (state.misses.isNotEmpty()) {
            SectionHeader("Missed")
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                state.misses.forEach { MissRow(it) }
            }
        }
        if (!actionsFirst) {
            Spacer(Modifier.height(Spacing.xl))
            SummaryActions(state, onBoard, onPractise, onPlayAgain, onDone, onLeaderboard)
        }
    }
}

@Composable
private fun SummaryActions(
    state: TriviaQuizUiState.Summary,
    onBoard: Boolean,
    onPractise: () -> Unit,
    onPlayAgain: () -> Unit,
    onDone: () -> Unit,
    onLeaderboard: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        val big = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        if (onBoard) {
            GoaButton(onClick = onLeaderboard, modifier = big) {
                Icon(
                    Icons.Outlined.EmojiEvents,
                    contentDescription = null,
                    modifier = Modifier.size(scaledIconSize(20.dp)),
                )
                Spacer(Modifier.width(Spacing.sm))
                Text("Leaderboard", style = MaterialTheme.typography.titleMedium)
            }
        }
        if (state.canPractise) {
            if (onBoard) {
                GoaOutlinedButton(onClick = onPractise, modifier = big) {
                    Text("Practise the missed ones", style = MaterialTheme.typography.titleMedium)
                }
            } else {
                GoaButton(onClick = onPractise, modifier = big) {
                    Text("Practise the missed ones", style = MaterialTheme.typography.titleMedium)
                }
            }
            GoaOutlinedButton(onClick = onPlayAgain, modifier = big) {
                Text("Play again", style = MaterialTheme.typography.titleMedium)
            }
        } else if (onBoard) {
            GoaOutlinedButton(onClick = onPlayAgain, modifier = big) {
                Text("Play again", style = MaterialTheme.typography.titleMedium)
            }
        } else {
            GoaButton(onClick = onPlayAgain, modifier = big) {
                Text("Play again", style = MaterialTheme.typography.titleMedium)
            }
        }
        TextButton(onClick = onDone, modifier = big) {
            Text("Done", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Who is playing, on the quiz and its summary: "as Sam", or "as Guest · not on the leaderboard". */
internal fun playingAsLine(playerName: String?): String = TriviaText.playingAsLine(playerName)

/**
 * What a Challenge's summary says about the board: "2nd of 5 · your best 18/20", "New best! · 1st
 * of 3", why it isn't on it, or null while the place is still being worked out.
 */
internal fun challengeLine(state: TriviaQuizUiState.Summary): String? = TriviaText.challengeLine(state)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScoreCard(state: TriviaQuizUiState.Summary) {
    val challenge = state.challenge
    val survival = state.survival
    GoaCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(Spacing.xl)) {
        Text(
            when (state.mode) {
                QuizMode.CHALLENGE -> "Challenge · "
                QuizMode.SURVIVAL -> "Survival · "
                else -> ""
            } + playingAsLine(state.playerName),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(Spacing.xs))
        if (state.showsScore) {
            // The round's game is its points; the right answers under them.
            Row(
                Modifier.clearAndSetSemantics {
                    heading()
                    contentDescription = "${TriviaText.count(state.score, "point")}, " +
                        "${state.correct} of ${state.asked} right"
                },
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    TriviaText.number(state.score),
                    style = GoaTextStyles.timerDigitsSmall.copy(fontSize = 48.sp, lineHeight = 52.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    "points",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = Spacing.sm),
                )
            }
            Text(
                "${state.correct} of ${state.asked} right",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        } else {
            Text(
                if (state.asked == 0) "No questions answered" else "${state.correct} of ${state.asked} right",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
        }
        if (survival != null) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                if (survival.newBest) "New best!" else "Best ${TriviaText.number(survival.best)}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.run { if (survival.newBest) secondary else onSurfaceVariant },
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        val line = challengeLine(state)
        if (line != null) {
            Text(
                line,
                style = MaterialTheme.typography.titleMedium,
                color = if (challenge?.finished == true) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Spacer(Modifier.height(Spacing.xs))
        }
        // Only what the score can't show: nothing answered, or progress left as it was.
        when {
            state.asked == 0 -> "No answers to score."
            !state.progressSaved -> "Progress not saved."
            else -> null
        }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (state.saveFailed) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "This round couldn't be saved to the leaderboard.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (state.asked > 0) {
            Spacer(Modifier.height(Spacing.lg))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                if (survival != null) Metric(value = "${survival.level}", label = "Level")
                Metric(value = "${state.bestStreak}", label = "Best streak")
                if (challenge != null) {
                    Metric(
                        value = TriviaText.answerTime(challenge.answerMillis),
                        label = "Answer time",
                        spoken = "Answer time ${TriviaText.spokenAnswerTime(challenge.answerMillis)}",
                    )
                }
                // Nothing learned is nothing to show.
                if (state.progressSaved && state.learned > 0) {
                    Metric(
                        value = "+${state.learned}",
                        label = if (state.learned == 1) "number learned" else "numbers learned",
                        spoken = "${TriviaText.count(state.learned, "number")} learned this round",
                    )
                }
            }
        }
    }
}

/** The day's goal after this round: its ring, the right answers of the goal, the run of days. */
@Composable
private fun DailyRow(daily: DailyGoal, goalMet: Boolean) {
    val spoken = buildString {
        append(if (daily.met) "Today's goal met" else "Today: ${daily.right} of ${daily.goal} right answers")
        if (daily.streak > 0) append(", ${TriviaText.count(daily.streak, "day")} in a row")
    }
    GoaCard(
        Modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = spoken
            if (goalMet) liveRegion = LiveRegionMode.Polite
        },
        contentPadding = PaddingValues(Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GoalRing(daily.right, daily.goal, Modifier.size(scaledIconSize(48.dp, maxScale = 1.5f)))
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    if (goalMet) "Goal met!" else "Today",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.run { if (goalMet) secondary else onSurface },
                )
                Text(
                    "${TriviaText.number(minOf(daily.right, daily.goal))} / ${daily.goal}",
                    style = GoaTextStyles.numeric,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (daily.streak > 0) StreakBadge(daily.streak)
        }
    }
}

/** A hero whose deck moved: portrait, name, learned before → after of the deck, the medal (highlighted when new). */
@Composable
private fun GainRow(gain: HeroGainUi) {
    val spoken = buildString {
        append("${gain.name}: ${gain.after} of ${gain.total} learned, up from ${gain.before}")
        medalName(gain.medal)?.let { append(if (gain.medalWon) ", new $it medal" else ", $it medal") }
    }
    GoaCard(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        contentPadding = PaddingValues(Spacing.md),
        // A medal won this round stands out from the rows that only moved.
        style = if (gain.medalWon) PlateStyle.Primary else PlateStyle.Well,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeroPortrait(
                heroId = gain.heroId,
                portrait = gain.portrait,
                contentDescription = null,
                modifier = Modifier.size(scaledIconSize(36.dp, maxScale = 1.5f)),
                shape = CircleShape,
            )
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    gain.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "${TriviaText.number(
                        gain.before,
                    )} \u2192 ${TriviaText.number(gain.after)} / ${TriviaText.number(gain.total)}",
                    style = GoaTextStyles.numeric,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            MedalIcon(gain.medal, size = 28.dp)
        }
    }
}

@Composable
private fun Metric(value: String, label: String, spoken: String = "$label $value") {
    Column(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
        Text(value, style = GoaTextStyles.timerDigitsSmall, color = MaterialTheme.colorScheme.secondary)
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "Arien's Mad Dash", and ", unverified data" when the hero's data isn't verified. */
private fun spokenOwned(card: TriviaCardUi): String = TriviaText.spokenOwned(card)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MissRow(miss: MissUi) {
    val other = miss.other
    val names = listOfNotNull(spokenOwned(miss.card), other?.let(::spokenOwned)).joinToString(" vs ")
    val spoken = "$names, ${miss.title}: you answered ${miss.yours}, the answer is ${miss.right}" +
        if (miss.times > 1) ", missed ${miss.times} times" else ""
    GoaCard(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        contentPadding = PaddingValues(Spacing.md),
    ) {
        // Each card with its own hero: a duel's two cards are often from different heroes.
        MissCard(miss.card, showKind = other == null)
        if (other != null) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "vs",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.xs))
            MissCard(other, showKind = false)
        }
        Spacer(Modifier.height(Spacing.sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (miss.times > 1) {
                Text(
                    "\u00D7${miss.times}",
                    style = GoaTextStyles.numeric,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                "${miss.title}:",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                MarkIcon(Mark.WRONG)
                Text(miss.yours, style = GoaTextStyles.numeric, color = MaterialTheme.colorScheme.onSurface)
            }
            Icon(
                Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(scaledIconSize(16.dp)),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                MarkIcon(Mark.RIGHT)
                Text(miss.right, style = GoaTextStyles.numeric, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun MissCard(card: TriviaCardUi, showKind: Boolean) {
    HeroLine(card, portraitSize = 24.dp)
    Spacer(Modifier.height(Spacing.xs))
    CardTitle(card.name, color = MaterialTheme.colorScheme.onSurface)
    if (showKind) CardKindLine(card, showPrimary = false)
}
