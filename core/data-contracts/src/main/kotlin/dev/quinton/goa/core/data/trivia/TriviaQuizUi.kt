package dev.quinton.goa.core.data.trivia

import dev.quinton.goa.core.domain.trivia.ChallengeStanding
import dev.quinton.goa.core.domain.trivia.DailyGoal
import dev.quinton.goa.core.domain.trivia.DuelPick
import dev.quinton.goa.core.domain.trivia.HeroMedal
import dev.quinton.goa.core.domain.trivia.TriviaAnswer
import dev.quinton.goa.core.domain.trivia.TriviaStat

/** What kind of round is on screen (ADR-091). */
enum class QuizMode {
    /** A round on the player's own setup, or on the numbers just missed. */
    PRACTICE,

    /** The day's session: due numbers first, then new ones from one hero. */
    TODAY,

    /** Three lives, no end but the last one. */
    SURVIVAL,

    /** The fixed, ranked Challenge (ADR-032). */
    CHALLENGE,
}

/** The question on screen, with what the answer reveals. */
sealed interface QuizQuestionUi {
    /** "[stat]?" for [card]; [value] is the printed number ([plus] = printed `+`). */
    data class Number(
        val card: TriviaCardUi,
        val stat: TriviaStat,
        val value: Int,
        val plus: Boolean,
        val choices: List<Int>,
    ) : QuizQuestionUi

    /** "Which has the higher initiative?" */
    data class Duel(
        val first: TriviaCardUi,
        val second: TriviaCardUi,
        val firstValue: Int,
        val secondValue: Int,
        val right: DuelPick,
    ) : QuizQuestionUi

    /** "Which of [hero]'s cards has [stat] [value]?" — one of [options]. */
    data class WhichCard(
        val hero: HeroOption,
        val stat: TriviaStat,
        val value: Int,
        val plus: Boolean,
        val options: List<CardOptionUi>,
        val rightCardId: String,
    ) : QuizQuestionUi

    /** "Whose card is this?" — [card], answered with one of [heroes]. */
    data class WhoseCard(
        val card: TriviaCardUi,
        val heroes: List<HeroOption>,
        val rightHeroId: String,
    ) : QuizQuestionUi
}

/** A card offered as an answer; [value] is what it prints for the stat asked, shown once answered. */
data class CardOptionUi(val card: TriviaCardUi, val value: Int, val plus: Boolean)

/** One printed number of the card just answered about; [asked] marks the one the question was on. */
data class CardStatUi(val stat: TriviaStat, val value: Int, val plus: Boolean, val asked: Boolean)

/** Survival's clock for the question on screen: [leftMillis] of [limitMillis] when this state was made. */
data class QuizTimerUi(val limitMillis: Long, val leftMillis: Long, val running: Boolean)

/** A wrong answer in the round summary: "[title]: [yours] → [right]". */
data class MissUi(
    val card: TriviaCardUi,
    /** "Initiative", or "Higher initiative" for a duel. */
    val title: String,
    val yours: String,
    val right: String,
    /** The other card of a missed duel. */
    val other: TriviaCardUi? = null,
    /** How often this very question was missed in the round. */
    val times: Int = 1,
)

/** A hero whose deck moved this round: numbers learned before and after, and a medal won (ADR-091). */
data class HeroGainUi(
    val heroId: String,
    val name: String,
    val portrait: String?,
    val before: Int,
    val after: Int,
    val total: Int,
    val medal: HeroMedal,
    /** The medal is new this round. */
    val medalWon: Boolean,
)

/** How a Survival run ended. */
data class SurvivalResultUi(
    val level: Int,
    /** The best score on this device, this run included. */
    val best: Int,
    val newBest: Boolean,
)

sealed interface TriviaQuizUiState {
    data object Loading : TriviaQuizUiState

    /** Nothing to ask: the setup's cards print none of the chosen numbers. */
    data object Empty : TriviaQuizUiState

    data class Playing(
        /** 1-based number of the question on screen. */
        val number: Int,
        /** Questions in the round, or null when it runs until stopped. */
        val length: Int?,
        val correctCount: Int,
        val streak: Int,
        val question: QuizQuestionUi,
        /** The answer given, or null while the question is open. */
        val answer: TriviaAnswer?,
        val correct: Boolean?,
        /** "Right! …" / "Not quite. Mad Dash is initiative 7.", once answered. */
        val feedback: String?,
        /** Next ends the round (shows "See results"). */
        val lastQuestion: Boolean,
        val hapticsEnabled: Boolean,
        /** The fixed Challenge (ADR-032). */
        val challenge: Boolean = false,
        /** Who is playing; null = Guest (not on the leaderboard). */
        val playerName: String? = null,
        val mode: QuizMode = if (challenge) QuizMode.CHALLENGE else QuizMode.PRACTICE,
        /** Points so far, and the points the answer just given earned (0 for a miss). */
        val score: Int = 0,
        val points: Int = 0,
        /** The multiplier in force: of the answer just given, or the one the next right answer gets. */
        val combo: Int = 1,
        /** Lives left and the level, in Survival only. */
        val lives: Int? = null,
        val level: Int? = null,
        /** The answer just given cleared a level. */
        val levelUp: Boolean = false,
        /** Survival's clock, when it runs. */
        val timer: QuizTimerUi? = null,
        /** The round moves on by itself this long after the answer; null = it waits for Next. */
        val autoNextMillis: Long? = null,
        /** Every number on the card answered about, once answered (not for a duel: its tiles show theirs). */
        val reveal: List<CardStatUi> = emptyList(),
    ) : TriviaQuizUiState {
        val answered: Boolean get() = answer != null

        /** At least one answer given this round: leaving asks first (the round's results would go). */
        val started: Boolean get() = answered || number > 1

        /** Points are the round's game everywhere but the Challenge, which ranks by right answers and time. */
        val showsScore: Boolean get() = mode != QuizMode.CHALLENGE
    }

    data class Summary(
        val correct: Int,
        val asked: Int,
        val bestStreak: Int,
        /** Numbers that reached "learned" this round. */
        val learned: Int,
        val misses: List<MissUi>,
        /** The round's learning progress was saved (played as this phone's "You", or no "You" set). */
        val progressSaved: Boolean = true,
        /** Who played; null = Guest (not recorded). */
        val playerName: String? = null,
        /** Set for a Challenge; null for a practice round. */
        val challenge: ChallengeResultUi? = null,
        /** The round couldn't be saved to the leaderboard (a storage error). */
        val saveFailed: Boolean = false,
        val mode: QuizMode = if (challenge != null) QuizMode.CHALLENGE else QuizMode.PRACTICE,
        val score: Int = 0,
        /** The heroes whose decks moved most this round, when progress was saved. */
        val gains: List<HeroGainUi> = emptyList(),
        /** The day's goal after this round; null when the round didn't count towards it. */
        val daily: DailyGoal? = null,
        /** The goal was met by this round. */
        val goalMet: Boolean = false,
        val survival: SurvivalResultUi? = null,
    ) : TriviaQuizUiState {
        val canPractise: Boolean get() = misses.isNotEmpty()

        val showsScore: Boolean get() = mode != QuizMode.CHALLENGE && asked > 0
    }
}

/** How a Challenge went, for its summary (ADR-032). */
data class ChallengeResultUi(
    /** Every question answered: on the board (when played as a player). */
    val finished: Boolean,
    /** Summed time from each question appearing to its answer. */
    val answerMillis: Long,
    /** This round's id, to tell "New best!" from an older best. */
    val roundId: String,
    /** The player's place once the round is stored; null before that, for Guest or unfinished. */
    val standing: ChallengeStanding? = null,
) {
    val newBest: Boolean get() = standing?.best?.id == roundId
}
