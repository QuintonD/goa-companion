package dev.quinton.goa.core.domain.trivia

import kotlin.math.abs
import kotlin.random.Random
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How a card-number question is answered. */
@Serializable
enum class AnswerStyle {
    /** Four nearby numbers to pick from. */
    @SerialName("choices")
    CHOICES,

    /** Every number the stat takes on any card (1–13 for Initiative): recall, not recognition. */
    @SerialName("recall")
    RECALL,

    /**
     * Four choices while a number is new, the whole range once it is half learned
     * ([TriviaEngine.RECALL_FROM_BOX]): recognising it first, then recalling it (ADR-091).
     */
    @SerialName("adaptive")
    ADAPTIVE,
}

/** A quiz the player set up. Hero scope is resolved by the caller into the fact pool. */
@Serializable
data class TriviaConfig(
    /** Heroes to quiz; empty = every hero in the player's owned products. */
    val heroIds: List<String> = emptyList(),
    val stats: Set<TriviaStat> = TriviaStat.entries.toSet(),
    val groups: Set<CardGroup> = CardGroup.entries.toSet(),
    val answerStyle: AnswerStyle = AnswerStyle.CHOICES,
    /** Questions per round; [ENDLESS] = until the player stops. */
    val length: Int = DEFAULT_LENGTH,
    /**
     * Mix in the other kinds of question (ADR-091): "which card has the higher initiative?" (needs
     * Initiative in [stats]), "which of this hero's cards has Attack 5?" and "whose card is this?".
     * The stored name is from when duels were the only other kind.
     */
    val duels: Boolean = true,
    /** Move on by itself a moment after a right answer; a miss always waits for Next (ADR-091). */
    val autoNext: Boolean = true,
) {
    /**
     * The setup of a "Practise the missed ones" round on [missedFacts] numbers: no duels, and two
     * questions per number, capped by this round's length; never endless.
     */
    fun forPractice(missedFacts: Int): TriviaConfig {
        val twice = PRACTICE_QUESTIONS_PER_FACT * missedFacts.coerceAtLeast(1)
        return copy(duels = false, length = if (length == ENDLESS) twice else minOf(twice, length))
    }

    companion object {
        const val ENDLESS = 0
        const val DEFAULT_LENGTH = 10
        val LENGTHS = listOf(10, 20, ENDLESS)
        const val PRACTICE_QUESTIONS_PER_FACT = 2
    }
}

/** Mastery of one fact (Leitner box), stored per fact key. [value]/[plus] = what was learned. */
@Serializable
data class FactProgress(
    val value: Int,
    val plus: Boolean = false,
    val box: Int = 0,
    val seen: Int = 0,
    val correct: Int = 0,
    val lastSeenAt: Long = 0,
)

data class MasterySummary(val total: Int, val mastered: Int, val learning: Int) {
    val unseen: Int get() = total - mastered - learning
}

/**
 * Leitner boxes: a right answer moves a fact up one box (max [MAX_BOX]), a wrong one back to 0.
 * A fact is mastered from [MASTERED_BOX] (three right in a row). Progress recorded for a different
 * printed value (the catalog was corrected) no longer counts: the fact is new again. A right
 * answer recorded with `promote = false` (asked again too soon, [TriviaEngine.MIN_SPACING]) counts
 * as seen and correct but leaves the box where it is.
 */
object TriviaMastery {
    const val MASTERED_BOX = 3
    const val MAX_BOX = 5

    fun current(fact: TriviaFact, progress: FactProgress?): FactProgress? =
        progress?.takeIf { it.value == fact.value && it.plus == fact.plus }

    fun box(fact: TriviaFact, progress: FactProgress?): Int = current(fact, progress)?.box ?: 0

    fun isMastered(fact: TriviaFact, progress: FactProgress?): Boolean = box(fact, progress) >= MASTERED_BOX

    fun record(
        fact: TriviaFact,
        previous: FactProgress?,
        correct: Boolean,
        now: Long,
        promote: Boolean = true,
    ): FactProgress {
        val base = current(fact, previous) ?: FactProgress(value = fact.value, plus = fact.plus)
        return base.copy(
            box = when {
                !correct -> 0
                promote -> (base.box + 1).coerceAtMost(MAX_BOX)
                else -> base.box
            },
            seen = base.seen + 1,
            correct = base.correct + if (correct) 1 else 0,
            lastSeenAt = now,
        )
    }

    fun summary(facts: Collection<TriviaFact>, progress: Map<String, FactProgress>): MasterySummary {
        var mastered = 0
        var learning = 0
        facts.forEach { fact ->
            val p = current(fact, progress[fact.key])
            when {
                p == null -> Unit
                p.box >= MASTERED_BOX -> mastered++
                else -> learning++
            }
        }
        return MasterySummary(facts.size, mastered, learning)
    }
}

sealed interface TriviaQuestion {
    /** "What is the [fact.stat] of this card?" — answered with one of [choices] (ascending). */
    data class CardNumber(val fact: TriviaFact, val choices: List<Int>) : TriviaQuestion

    /** "Which card has the higher initiative?" — [first] or [second], or a tie. */
    data class HigherInitiative(val first: TriviaFact, val second: TriviaFact) : TriviaQuestion

    /**
     * "Which of this hero's cards has [fact]'s number?" — one of [options], cards of the same hero
     * that print the stat; only [fact]'s card prints that value (ADR-091).
     */
    data class WhichCard(val fact: TriviaFact, val options: List<TriviaFact>) : TriviaQuestion

    /** "Whose card is this?" — [fact]'s card, answered with one of [heroIds] (ADR-091). */
    data class WhoseCard(val fact: TriviaFact, val heroIds: List<String>) : TriviaQuestion

    /** The numbers the answer shows: what a miss brings back and "Practise the missed ones" asks. */
    val facts: List<TriviaFact>
        get() = when (this) {
            is CardNumber -> listOf(fact)
            is HigherInitiative -> listOf(first, second)
            is WhichCard -> listOf(fact)
            is WhoseCard -> emptyList()
        }

    /** The cards the question is about: not asked about again straight away. */
    val cardIds: List<String>
        get() = when (this) {
            is CardNumber -> listOf(fact.cardId)
            is HigherInitiative -> listOf(first.cardId, second.cardId)
            is WhichCard -> listOf(fact.cardId)
            is WhoseCard -> listOf(fact.cardId)
        }
}

enum class DuelPick { FIRST, SECOND, TIE }

sealed interface TriviaAnswer {
    data class Number(val value: Int) : TriviaAnswer

    data class Duel(val pick: DuelPick) : TriviaAnswer

    /** The card picked in a [TriviaQuestion.WhichCard]. */
    data class Card(val cardId: String) : TriviaAnswer

    /** The hero picked in a [TriviaQuestion.WhoseCard]. */
    data class Hero(val heroId: String) : TriviaAnswer

    /** Survival's clock ran out before an answer: wrong, whatever the question. */
    data object TimeUp : TriviaAnswer
}

data class TriviaResult(val question: TriviaQuestion, val answer: TriviaAnswer, val correct: Boolean)

/** A missed fact asked again once [dueAfter] questions have been answered this round. */
data class TriviaRetry(val fact: TriviaFact, val dueAfter: Int)

/** How a round draws its questions. */
enum class TriviaDraw {
    /** Practice: weighted towards missed, new and still-learning facts; misses come back (ADR-028). */
    WEIGHTED,

    /**
     * The Challenge (ADR-032): every fact equally likely whatever the progress, no fact asked twice
     * (a duel uses up both its cards' Initiative), no retries. Scores compare across players.
     */
    UNIFORM,

    /**
     * The day's session (ADR-091): the pool is the plan ([TriviaPlanner]) and is asked in its order,
     * each number once; a miss comes back as in practice and takes a later number's place.
     */
    PLANNED,

    /**
     * Survival (ADR-091): three lives, no end but the last life. Uniform, nothing asked twice; the
     * cards open with Basic and Tier I and widen as the level climbs ([TriviaEngine.survivalGroups]),
     * and from [TriviaEngine.SURVIVAL_RECALL_LEVEL] a number is recalled, not picked from four.
     */
    SURVIVAL,
}

/**
 * One round of trivia: the pool it asks from, the question on screen ([current]; null once the
 * round is over), and the answer given to it ([answer], null until answered).
 */
data class TriviaSession(
    val config: TriviaConfig,
    val pool: List<TriviaFact>,
    val ranges: Map<TriviaStat, List<Int>>,
    val progress: Map<String, FactProgress>,
    val current: TriviaQuestion?,
    val answer: TriviaAnswer? = null,
    val results: List<TriviaResult> = emptyList(),
    val retries: List<TriviaRetry> = emptyList(),
    val draw: TriviaDraw = TriviaDraw.WEIGHTED,
    /** The catalog around the pool, for the other kinds of question; empty = number questions and duels only. */
    val deck: TriviaDeck = TriviaDeck.EMPTY,
    /** The time of the round's last event (epoch ms): what "due" is measured against in a weighted draw. */
    val at: Long = 0,
    /** Points so far and the points of the last answer ([TriviaScore]). */
    val score: Int = 0,
    val lastPoints: Int = 0,
    /** Lives left in Survival; null in every other round. */
    val lives: Int? = null,
) {
    val finished: Boolean get() = current == null

    /** Survival's level, from 1: one up for every [TriviaEngine.SURVIVAL_LEVEL_UP] right answers. */
    val level: Int get() = 1 + correctCount / TriviaEngine.SURVIVAL_LEVEL_UP

    /** The multiplier the next right answer gets ([TriviaScore.combo]). */
    val combo: Int get() = TriviaScore.combo(streak + 1)
    val answered: Boolean get() = answer != null
    val correctCount: Int get() = results.count { it.correct }

    /** The round's fixed length, or null when it runs until stopped. */
    val length: Int? get() = config.length.takeIf { it != TriviaConfig.ENDLESS }

    /** Right answers in a row, counting back from the latest. */
    val streak: Int get() = results.asReversed().takeWhile { it.correct }.size

    /** The longest run of right answers this round. */
    val bestStreak: Int
        get() {
            var best = 0
            var run = 0
            results.forEach { r ->
                run = if (r.correct) run + 1 else 0
                best = maxOf(best, run)
            }
            return best
        }

    /** Facts behind each wrong answer (both cards of a missed duel), first miss first, no repeats. */
    val missedFacts: List<TriviaFact>
        get() = results.filterNot { it.correct }.flatMap { it.question.facts }.distinctBy { it.key }
}

/** The answer to [TriviaEngine.answer]: the new session plus the progress to store. */
data class TriviaOutcome(val session: TriviaSession, val correct: Boolean, val updates: Map<String, FactProgress>)

/**
 * Pure quiz engine: picks questions weighted towards what the player doesn't know yet, re-asks a
 * missed number a few questions later, and scores answers. Randomness is injected for tests.
 */
object TriviaEngine {
    /** Share of questions that are initiative duels, when enabled and possible. */
    const val DUEL_SHARE = 0.2

    /** A missed fact comes back after this many other questions. */
    const val RETRY_GAP = 3

    /** Cards not asked again within this many questions (when the pool allows). */
    const val RECENT_CARDS = 3

    /**
     * A right answer moves a fact up a box only on its first card-number question of the round, or
     * once at least this many other questions were answered since it was last asked that way: an
     * answer still in short-term memory doesn't show it is learned.
     */
    const val MIN_SPACING = 4

    /** Duel partners are looked for within this initiative distance first (ties included). */
    const val DUEL_CLOSE = 2

    const val CHOICE_COUNT = 4

    /** Shares of the other kinds of question, where the setup mixes them in and they are possible. */
    const val MIX_DUEL = 0.15
    const val MIX_WHICH = 0.15
    const val MIX_WHOSE = 0.1

    /** With [AnswerStyle.ADAPTIVE], a number in this box or higher is recalled from the whole range. */
    const val RECALL_FROM_BOX = 2

    const val SURVIVAL_LIVES = 3

    /** Right answers per Survival level. */
    const val SURVIVAL_LEVEL_UP = 5

    /** From this level Survival's numbers are recalled from the whole range. */
    const val SURVIVAL_RECALL_LEVEL = 4

    fun start(
        pool: List<TriviaFact>,
        ranges: Map<TriviaStat, List<Int>>,
        progress: Map<String, FactProgress>,
        config: TriviaConfig,
        random: Random = Random.Default,
        draw: TriviaDraw = TriviaDraw.WEIGHTED,
        deck: TriviaDeck = TriviaDeck.EMPTY,
        now: Long = 0,
    ): TriviaSession {
        val empty = TriviaSession(
            config,
            pool.distinctBy { it.key },
            ranges,
            progress,
            current = null,
            draw = draw,
            deck = deck,
            at = now,
            lives = if (draw == TriviaDraw.SURVIVAL) SURVIVAL_LIVES else null,
        )
        return if (empty.pool.isEmpty()) empty else empty.ask(pick(empty, random))
    }

    /**
     * Scores [answer] to the current question, given [answerMillis] after it appeared (for the
     * points' speed bonus). Ignored (no updates) if already answered or finished.
     */
    fun answer(session: TriviaSession, answer: TriviaAnswer, now: Long, answerMillis: Long? = null): TriviaOutcome {
        val question = session.current
        if (question == null || session.answered) return TriviaOutcome(session, correct = false, updates = emptyMap())
        val correct = isCorrect(question, answer)
        // Only a card-number question tests a number exactly; a duel can be right by a rough sense of order, and
        // picking a card or a hero from four is recognition.
        val updates = when (question) {
            is TriviaQuestion.CardNumber -> mapOf(
                question.fact.key to TriviaMastery.record(
                    question.fact,
                    session.progress[question.fact.key],
                    correct,
                    now,
                    promote = spacedOut(session, question.fact),
                ),
            )

            is TriviaQuestion.HigherInitiative, is TriviaQuestion.WhichCard, is TriviaQuestion.WhoseCard -> emptyMap()
        }
        val asked = session.results.size + 1
        val retries = if (correct || session.draw == TriviaDraw.UNIFORM || session.draw == TriviaDraw.SURVIVAL) {
            // A Challenge and a Survival run never ask a number twice, so a miss isn't queued again.
            session.retries
        } else {
            session.retries + question.facts.filter { f -> session.retries.none { it.fact.key == f.key } }
                .map { TriviaRetry(it, dueAfter = asked + RETRY_GAP) }
        }
        val points = if (correct) TriviaScore.points(session.streak + 1, answerMillis) else 0
        val rightSoFar = session.correctCount + if (correct) 1 else 0
        val lives = session.lives?.let { lives ->
            when {
                !correct -> lives - 1

                // A level cleared gives a life back, never more than the run began with.
                rightSoFar % SURVIVAL_LEVEL_UP == 0 -> (lives + 1).coerceAtMost(SURVIVAL_LIVES)

                else -> lives
            }
        }
        val next = session.copy(
            answer = answer,
            results = session.results + TriviaResult(question, answer, correct),
            progress = session.progress + updates,
            retries = retries,
            at = now,
            score = session.score + points,
            lastPoints = points,
            lives = lives,
        )
        return TriviaOutcome(next, correct, updates)
    }

    /** True when the answer just given ends the round: its last question, or Survival's last life. */
    fun isLast(session: TriviaSession): Boolean =
        (session.length?.let { session.results.size >= it } ?: false) || session.lives?.let { it <= 0 } == true

    /** Moves on after an answer: the next question, or the end of the round. */
    fun next(session: TriviaSession, random: Random = Random.Default): TriviaSession {
        if (session.finished || !session.answered) return session
        val done = isLast(session)
        return if (done) {
            session.copy(current = null, answer = null)
        } else {
            session.ask(pick(session, random))
        }
    }

    /**
     * True when [fact] hasn't been asked as a card-number question yet this round, or at least
     * [MIN_SPACING] other questions were answered since it last was.
     */
    fun spacedOut(session: TriviaSession, fact: TriviaFact): Boolean {
        val last = session.results.indexOfLast { (it.question as? TriviaQuestion.CardNumber)?.fact?.key == fact.key }
        return last < 0 || session.results.size - 1 - last >= MIN_SPACING
    }

    /**
     * Shows [question]. Only a card-number question uses up a pending retry of its fact: a duel
     * touching the same card tests a rough sense of order, not the number.
     */
    private fun TriviaSession.ask(question: TriviaQuestion): TriviaSession {
        val key = (question as? TriviaQuestion.CardNumber)?.fact?.key
        return copy(current = question, answer = null, retries = retries.filterNot { it.fact.key == key })
    }

    /** Ends the round now (an endless round, or stopping early). */
    fun stop(session: TriviaSession): TriviaSession = session.copy(current = null, answer = null)

    fun isCorrect(question: TriviaQuestion, answer: TriviaAnswer): Boolean = when (question) {
        is TriviaQuestion.CardNumber -> (answer as? TriviaAnswer.Number)?.value == question.fact.value
        is TriviaQuestion.HigherInitiative -> (answer as? TriviaAnswer.Duel)?.pick == duelAnswer(question)
        is TriviaQuestion.WhichCard -> (answer as? TriviaAnswer.Card)?.cardId == question.fact.cardId
        is TriviaQuestion.WhoseCard -> (answer as? TriviaAnswer.Hero)?.heroId == question.fact.heroId
    }

    fun duelAnswer(question: TriviaQuestion.HigherInitiative): DuelPick = when {
        question.first.value > question.second.value -> DuelPick.FIRST
        question.first.value < question.second.value -> DuelPick.SECOND
        else -> DuelPick.TIE
    }

    private fun pick(session: TriviaSession, random: Random): TriviaQuestion = when (session.draw) {
        TriviaDraw.UNIFORM -> pickUniform(session, random)
        TriviaDraw.WEIGHTED -> pickWeighted(session, random)
        TriviaDraw.PLANNED -> pickPlanned(session, random)
        TriviaDraw.SURVIVAL -> pickSurvival(session, random)
    }

    /** The card tiers Survival asks at [level]: the cards a game opens with first, the Ultimate last. */
    fun survivalGroups(level: Int): Set<CardGroup> = when {
        level <= 1 -> setOf(CardGroup.BASIC, CardGroup.TIER_1)
        level == 2 -> setOf(CardGroup.BASIC, CardGroup.TIER_1, CardGroup.TIER_2)
        else -> CardGroup.entries.toSet()
    }

    /**
     * Survival's draw: uniform over the level's cards not asked yet this run (then over any card
     * not asked yet), never the card just asked when another is left. Progress plays no part.
     */
    private fun pickSurvival(session: TriviaSession, random: Random): TriviaQuestion {
        val used = session.results.flatMapTo(HashSet()) { r -> r.question.facts.map { it.key } }
        val fresh = session.pool.filter { it.key !in used }.ifEmpty { session.pool }
        val groups = survivalGroups(session.level)
        val tier = fresh.filter { fact ->
            session.deck.group(fact.cardId)?.let { it in groups } ?: true
        }.ifEmpty { fresh }
        val last = session.lastCards()
        val candidates = tier.filter { it.cardId !in last }.ifEmpty { tier }
        val fact = candidates.random(random)
        return mixed(session, fact, candidates, random)
            ?: numberQuestion(session, fact, random, recall = session.level >= SURVIVAL_RECALL_LEVEL)
    }

    /**
     * The day's session: a due retry first, then the plan's next number not asked yet (skipping the
     * card just asked when another is left). With the plan used up it goes on as a weighted draw.
     */
    private fun pickPlanned(session: TriviaSession, random: Random): TriviaQuestion {
        val asked = session.results.size
        val last = session.lastCards()
        val elsewhere = session.pool.any { it.cardId !in last }
        val due = session.retries.firstOrNull { it.dueAfter <= asked && (it.fact.cardId !in last || !elsewhere) }
        if (due != null) return numberQuestion(session, due.fact, random)
        val used = session.results.flatMapTo(HashSet()) { r -> r.question.facts.map { it.key } }
        val open = session.pool.filter { it.key !in used }
        val fact = open.firstOrNull { it.cardId !in last } ?: open.firstOrNull() ?: return pickWeighted(session, random)
        // A number never answered before is asked as a number first: the other kinds assume it has been met.
        val met = TriviaMastery.current(fact, session.progress[fact.key]) != null
        return (if (met) mixed(session, fact, open, random) else null) ?: numberQuestion(session, fact, random)
    }

    /**
     * [fact] asked as one of the other kinds of question, at their shares, when the setup mixes them
     * in and the kind rolled is possible here; null = ask it as a number. [around] are the facts a
     * duel may take its second card from.
     */
    private fun mixed(
        session: TriviaSession,
        fact: TriviaFact,
        around: List<TriviaFact>,
        random: Random,
    ): TriviaQuestion? {
        if (!session.config.duels || session.deck.facts.isEmpty()) return null
        val roll = random.nextDouble()
        return when {
            roll < MIX_DUEL -> duelWith(session, fact, around, random)
            roll < MIX_DUEL + MIX_WHICH -> whichCard(session, fact, random)
            roll < MIX_DUEL + MIX_WHICH + MIX_WHOSE -> whoseCard(session, fact, random)
            else -> null
        }
    }

    /** A duel between [fact]'s card and another from [around] (close in initiative first); null when it can't be. */
    private fun duelWith(
        session: TriviaSession,
        fact: TriviaFact,
        around: List<TriviaFact>,
        random: Random,
    ): TriviaQuestion? {
        if (fact.stat != TriviaStat.INITIATIVE) return null
        val last = session.lastCards()
        val others = around.filter {
            it.stat == TriviaStat.INITIATIVE && it.cardId != fact.cardId && it.cardId !in last
        }
        if (others.isEmpty()) return null
        val second = others.filter { abs(it.value - fact.value) <= DUEL_CLOSE }.ifEmpty { others }.random(random)
        return if (random.nextBoolean()) {
            TriviaQuestion.HigherInitiative(fact, second)
        } else {
            TriviaQuestion.HigherInitiative(second, fact)
        }
    }

    /**
     * "Which of the hero's cards has this number?": [fact]'s card among [CHOICE_COUNT] cards of its
     * hero that print the stat, the others with a different value (the nearest values first, so it
     * isn't given away). Null when the hero has too few such cards.
     */
    private fun whichCard(session: TriviaSession, fact: TriviaFact, random: Random): TriviaQuestion? {
        val others = session.deck.of(fact.heroId, fact.stat).filter {
            it.cardId != fact.cardId && it.value != fact.value
        }
        if (others.size < CHOICE_COUNT - 1) return null
        val near = others.shuffled(random).sortedBy { abs(it.value - fact.value) }.take(CHOICE_COUNT - 1)
        return TriviaQuestion.WhichCard(fact, (near + fact).shuffled(random))
    }

    /**
     * "Whose card is this?": [fact]'s hero among [CHOICE_COUNT] heroes of the round. Only in a round
     * over that many heroes (in a one-hero round every card is that hero's), and never beside a hero
     * who has a card of the same name.
     */
    private fun whoseCard(session: TriviaSession, fact: TriviaFact, random: Random): TriviaQuestion? {
        val heroes = session.poolHeroes
        if (heroes.size < CHOICE_COUNT) return null
        val sameName = session.deck.heroesSharingName(fact.cardId)
        val others = heroes.filter { it != fact.heroId && it !in sameName }
        if (others.size < CHOICE_COUNT - 1) return null
        return TriviaQuestion.WhoseCard(fact, (others.shuffled(random).take(CHOICE_COUNT - 1) + fact.heroId).sorted())
    }

    /**
     * The Challenge's draw: uniform over the facts not asked yet this round (a duel's two facts
     * count as asked), avoiding the card just asked when another is left. Progress plays no part.
     * When every fact has been asked the whole pool is open again (never in a 20-question round
     * over the full catalog).
     */
    private fun pickUniform(session: TriviaSession, random: Random): TriviaQuestion {
        val used = session.results.flatMapTo(HashSet()) { r -> r.question.facts.map { it.key } }
        val fresh = session.pool.filter { it.key !in used }.ifEmpty { session.pool }
        val last = session.lastCards()
        val candidates = fresh.filter { it.cardId !in last }.ifEmpty { fresh }
        val initiative = candidates.filter { it.stat == TriviaStat.INITIATIVE }
        val canDuel = session.config.duels && initiative.map { it.cardId }.distinct().size >= 2
        if (canDuel && random.nextDouble() < DUEL_SHARE) {
            val first = initiative.random(random)
            val others = initiative.filter { it.cardId != first.cardId }
            val close = others.filter { abs(it.value - first.value) <= DUEL_CLOSE }
            val second = close.ifEmpty { others }.random(random)
            return if (random.nextBoolean()) {
                TriviaQuestion.HigherInitiative(first, second)
            } else {
                TriviaQuestion.HigherInitiative(second, first)
            }
        }
        return numberQuestion(session, candidates.random(random), random)
    }

    private fun pickWeighted(session: TriviaSession, random: Random): TriviaQuestion {
        val asked = session.results.size
        val last = session.lastCards()
        val elsewhere = session.pool.any { it.cardId !in last }
        // A due retry on the card just asked waits a question when the pool has another card.
        val due = session.retries.firstOrNull { it.dueAfter <= asked && (it.fact.cardId !in last || !elsewhere) }
        if (due != null) return numberQuestion(session, due.fact, random)
        // A duel needs two cards besides the ones just asked, so it never repeats the last card.
        val initiative = session.pool.filter { it.stat == TriviaStat.INITIATIVE && it.cardId !in last }
        val canDuel = session.config.duels && initiative.map { it.cardId }.distinct().size >= 2
        if (canDuel && random.nextDouble() < DUEL_SHARE) return duel(session, initiative, random)
        val fact = weighted(session, avoidRecent(session, session.pool), random)
        // The other kinds only with a catalog around the pool, and only for a number met before.
        val met = TriviaMastery.current(fact, session.progress[fact.key]) != null
        val other = if (session.config.duels && session.deck.facts.isNotEmpty() && met) {
            val roll = random.nextDouble()
            when {
                roll < MIX_WHICH -> whichCard(session, fact, random)
                roll < MIX_WHICH + MIX_WHOSE -> whoseCard(session, fact, random)
                else -> null
            }
        } else {
            null
        }
        return other ?: numberQuestion(session, fact, random)
    }

    private fun numberQuestion(
        session: TriviaSession,
        fact: TriviaFact,
        random: Random,
        recall: Boolean = false,
    ): TriviaQuestion.CardNumber {
        val range = (session.ranges[fact.stat].orEmpty() + fact.value).distinct().sorted()
        val style = when {
            recall -> AnswerStyle.RECALL
            session.config.answerStyle != AnswerStyle.ADAPTIVE -> session.config.answerStyle
            TriviaMastery.box(fact, session.progress[fact.key]) >= RECALL_FROM_BOX -> AnswerStyle.RECALL
            else -> AnswerStyle.CHOICES
        }
        val choices = when (style) {
            AnswerStyle.RECALL -> range

            AnswerStyle.CHOICES, AnswerStyle.ADAPTIVE -> {
                // A run of neighbouring values with the answer at a random place in it. (The nearest
                // values alone would keep an inner answer off both ends: a tell.)
                val count = CHOICE_COUNT.coerceAtMost(range.size)
                val at = range.indexOf(fact.value)
                val from = random.nextInt((at - count + 1).coerceAtLeast(0), at.coerceAtMost(range.size - count) + 1)
                range.subList(from, from + count).toList()
            }
        }
        return TriviaQuestion.CardNumber(fact, choices)
    }

    private fun duel(session: TriviaSession, initiative: List<TriviaFact>, random: Random): TriviaQuestion {
        val first = weighted(session, avoidRecent(session, initiative), random)
        val others = avoidRecent(session, initiative.filter { it.cardId != first.cardId })
        val close = others.filter { abs(it.value - first.value) <= DUEL_CLOSE }
        val second = (close.ifEmpty { others }).random(random)
        return if (random.nextBoolean()) {
            TriviaQuestion.HigherInitiative(first, second)
        } else {
            TriviaQuestion.HigherInitiative(second, first)
        }
    }

    /** Cards of the question just answered. */
    private fun TriviaSession.lastCards(): Set<String> = results.lastOrNull()?.question?.cardIds?.toSet().orEmpty()

    /** Heroes the round's numbers come from. */
    private val TriviaSession.poolHeroes: List<String> get() = pool.map { it.heroId }.distinct()

    /**
     * [facts] not on the cards of the last [RECENT_CARDS] questions. When that leaves none the
     * window shrinks, so even a small pool never repeats the card just asked if it has another.
     */
    private fun avoidRecent(session: TriviaSession, facts: List<TriviaFact>): List<TriviaFact> {
        for (window in RECENT_CARDS downTo 1) {
            val recent = session.results.takeLast(window).flatMap { r -> r.question.cardIds }.toSet()
            val fresh = facts.filter { it.cardId !in recent }
            if (fresh.isNotEmpty()) return fresh
        }
        return facts
    }

    /** Weighted towards facts the player missed, hasn't seen, or is still learning. */
    private fun weighted(session: TriviaSession, facts: List<TriviaFact>, random: Random): TriviaFact {
        val weights = facts.map { weight(it, session.progress[it.key], session.at) }
        var roll = random.nextDouble() * weights.sum()
        facts.forEachIndexed { i, fact ->
            roll -= weights[i]
            if (roll < 0) return fact
        }
        return facts.last()
    }

    /**
     * How much a fact is favoured in a weighted draw at [now]: missed most, then a number whose rest
     * is over ([TriviaSchedule]), then new ones, then the rest by how far they are from learned.
     */
    internal fun weight(fact: TriviaFact, progress: FactProgress?, now: Long = 0): Double {
        val p = TriviaMastery.current(fact, progress) ?: return WEIGHT_UNSEEN
        val byBox = when (p.box) {
            0 -> WEIGHT_MISSED
            1 -> 4.0
            2 -> 2.0
            3 -> 1.0
            4 -> 0.5
            else -> 0.25
        }
        return if (p.box > 0 && now >= TriviaSchedule.dueAt(p)) maxOf(byBox, WEIGHT_DUE) else byBox
    }

    private const val WEIGHT_DUE = 5.0

    private const val WEIGHT_UNSEEN = 3.0
    private const val WEIGHT_MISSED = 6.0
}
