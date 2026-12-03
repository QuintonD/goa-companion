package dev.quinton.goa.core.domain.trivia

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlin.random.Random
import org.junit.Test

/**
 * The game around the numbers (ADR-091): spaced review, the day's plan, points, Survival and the other question
 * kinds.
 */
class TriviaGameTest {
    private val catalog = BundledCatalog.catalog
    private val ranges = BundledCatalog.ranges
    private val deck = TriviaDeck.of(catalog)
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val now = 1_800_000_000_000L

    private fun facts(heroId: String) = TriviaFacts.of(BundledCatalog.hero(heroId))

    private fun seen(fact: TriviaFact, box: Int, ago: Long) =
        fact.key to FactProgress(fact.value, fact.plus, box = box, seen = 1, correct = 1, lastSeenAt = now - ago)

    private fun rightAnswer(question: TriviaQuestion): TriviaAnswer = when (question) {
        is TriviaQuestion.CardNumber -> TriviaAnswer.Number(question.fact.value)
        is TriviaQuestion.HigherInitiative -> TriviaAnswer.Duel(TriviaEngine.duelAnswer(question))
        is TriviaQuestion.WhichCard -> TriviaAnswer.Card(question.fact.cardId)
        is TriviaQuestion.WhoseCard -> TriviaAnswer.Hero(question.fact.heroId)
    }

    // --- Spaced review ---

    @Test
    fun `a number rests longer the better it is known, and a miss is due at once`() {
        val fact = facts("arien").first()
        val rests = (0..TriviaMastery.MAX_BOX).map(TriviaSchedule::rest)
        assertThat(rests.first()).isEqualTo(0)
        assertThat(rests).isInStrictOrder()
        // Learned (box 3) rests three days.
        val learned = FactProgress(
            fact.value,
            fact.plus,
            box = TriviaMastery.MASTERED_BOX,
            lastSeenAt =
                now - 3 * day + 1,
        )
        assertThat(TriviaSchedule.isDue(fact, learned, now)).isFalse()
        assertThat(TriviaSchedule.isDue(fact, learned, now + 1)).isTrue()
        assertThat(
            TriviaSchedule.isDue(fact, FactProgress(fact.value, fact.plus, box = 0, lastSeenAt = now), now),
        ).isTrue()
    }

    @Test
    fun `a new number and one learned for another printed value are never due`() {
        val fact = facts("arien").first()
        assertThat(TriviaSchedule.isDue(fact, null, now)).isFalse()
        val other = FactProgress(fact.value + 1, fact.plus, box = 1, lastSeenAt = 0)
        assertThat(TriviaSchedule.isDue(fact, other, now)).isFalse()
    }

    @Test
    fun `progress saved before due times existed is scheduled from what it stores`() {
        // An older version wrote box and lastSeenAt and nothing else: that is all the schedule reads.
        val arien = facts("arien")
        val progress = mapOf(seen(arien[0], box = 3, ago = 4 * day), seen(arien[1], box = 3, ago = 2 * day))
        assertThat(TriviaSchedule.due(arien, progress, now)).containsExactly(arien[0])
    }

    @Test
    fun `due numbers come longest overdue first and a due number outweighs a resting one`() {
        val arien = facts("arien")
        val progress = mapOf(
            seen(arien[0], box = 2, ago = 2 * day),
            seen(arien[1], box = 2, ago = 6 * day),
            seen(arien[2], box = 4, ago = day),
        )
        assertThat(TriviaSchedule.due(arien, progress, now)).containsExactly(arien[1], arien[0]).inOrder()
        val due = TriviaEngine.weight(arien[1], progress[arien[1].key], now)
        val resting = TriviaEngine.weight(arien[2], progress[arien[2].key], now)
        assertThat(due).isGreaterThan(TriviaEngine.weight(arien[1], progress[arien[1].key], now - 6 * day))
        assertThat(due).isGreaterThan(resting * 5)
    }

    // --- The day's plan ---

    private fun decks(vararg heroIds: String) = heroIds.map { it to facts(it) }

    @Test
    fun `the first session of all is the first hero's first numbers in deck order`() {
        val plan = TriviaPlanner.plan(decks("arien", "brogan"), emptyMap(), now)
        assertThat(plan.facts).isEqualTo(facts("arien").take(TriviaPlanner.SIZE))
        assertThat(plan.due).isEqualTo(0)
        assertThat(plan.fresh).isEqualTo(TriviaPlanner.SIZE)
        assertThat(plan.focusHeroId).isEqualTo("arien")
    }

    @Test
    fun `reviews come first but always leave room for new numbers of the hero in progress`() {
        val arien = facts("arien")
        val brogan = facts("brogan")
        // Brogan is under way (20 seen, all overdue); Arien untouched.
        val progress = brogan.take(20).associate { seen(it, box = 2, ago = 5 * day) }
        val plan = TriviaPlanner.plan(decks("arien", "brogan"), progress, now)
        assertThat(plan.size).isEqualTo(TriviaPlanner.SIZE)
        assertThat(plan.fresh).isEqualTo(TriviaPlanner.FRESH_ROOM)
        assertThat(plan.due).isEqualTo(TriviaPlanner.SIZE - TriviaPlanner.FRESH_ROOM)
        // New numbers continue the hero already started, where the last ones stopped.
        assertThat(plan.focusHeroId).isEqualTo("brogan")
        val fresh = plan.facts.filter { it.key !in progress }
        assertThat(fresh).isEqualTo(brogan.drop(20).take(TriviaPlanner.FRESH_ROOM))
        assertThat(plan.facts.none { it in arien }).isTrue()
    }

    @Test
    fun `a chosen hero is the focus, and with nothing new left the plan is reviews only`() {
        val arien = facts("arien")
        val chosen = TriviaPlanner.plan(decks("arien", "brogan"), emptyMap(), now, focusHeroId = "brogan")
        assertThat(chosen.focusHeroId).isEqualTo("brogan")
        val all = arien.associate { seen(it, box = 3, ago = 4 * day) }
        val reviews = TriviaPlanner.plan(decks("arien"), all, now)
        assertThat(reviews.fresh).isEqualTo(0)
        assertThat(reviews.due).isEqualTo(TriviaPlanner.SIZE)
        assertThat(reviews.focusHeroId).isNull()
        val rested = arien.associate { seen(it, box = 3, ago = hour) }
        assertThat(TriviaPlanner.plan(decks("arien"), rested, now).facts).isEmpty()
    }

    @Test
    fun `a planned session asks each planned number once, and a miss comes back in a later one's place`() {
        val plan = TriviaPlanner.plan(decks("arien"), emptyMap(), now)
        val config = TriviaConfig(length = plan.size, answerStyle = AnswerStyle.ADAPTIVE)
        val random = Random(3)
        var session = TriviaEngine.start(plan.facts, ranges, emptyMap(), config, random, TriviaDraw.PLANNED, deck, now)
        val asked = mutableListOf<String>()
        var n = 0
        while (!session.finished) {
            val question = session.current as TriviaQuestion.CardNumber // nothing was met before: numbers only
            assertThat(question.choices.size).isAtMost(TriviaEngine.CHOICE_COUNT)
            asked += question.fact.key
            val answer = if (n ==
                0
            ) {
                TriviaAnswer.Number(question.choices.first { it != question.fact.value })
            } else {
                rightAnswer(question)
            }
            session = TriviaEngine.next(TriviaEngine.answer(session, answer, now).session, random)
            n++
        }
        assertThat(asked).hasSize(plan.size)
        // The first number was missed: asked twice, so one planned number waits for the next session.
        assertThat(asked.count { it == asked.first() }).isEqualTo(2)
        assertThat(asked.distinct()).hasSize(plan.size - 1)
        assertThat(plan.facts.map { it.key }).containsAtLeastElementsIn(asked.distinct())
    }

    @Test
    fun `adaptive answers offer four choices for a new number and the whole range for one half learned`() {
        val arien = facts("arien")
        val known = arien.first()
        val config = TriviaConfig(length = 2, answerStyle = AnswerStyle.ADAPTIVE, duels = false)
        val progress = mapOf(seen(known, box = TriviaEngine.RECALL_FROM_BOX, ago = 5 * day))
        var session = TriviaEngine.start(
            listOf(known, arien[1]),
            ranges,
            progress,
            config,
            Random(1),
            TriviaDraw.PLANNED,
            deck,
            now,
        )
        repeat(2) {
            val question = session.current as TriviaQuestion.CardNumber
            if (question.fact == known) {
                assertThat(question.choices).isEqualTo(ranges.getValue(known.stat))
            } else {
                assertThat(question.choices).hasSize(TriviaEngine.CHOICE_COUNT)
            }
            session = TriviaEngine.next(TriviaEngine.answer(session, rightAnswer(question), now).session, Random(1))
        }
    }

    // --- Points ---

    @Test
    fun `the combo climbs a step every three right in a row, tops out and a miss resets it`() {
        assertThat((1..16).map(TriviaScore::combo)).isEqualTo(listOf(1, 1, 2, 2, 2, 3, 3, 3, 4, 4, 4, 5, 5, 5, 5, 5))
        assertThat(TriviaScore.toNextCombo(0)).isEqualTo(3)
        assertThat(TriviaScore.toNextCombo(2)).isEqualTo(1)
        assertThat(TriviaScore.toNextCombo(20)).isEqualTo(0)
        assertThat(TriviaScore.points(1)).isEqualTo(100)
        assertThat(TriviaScore.points(3, answerMillis = 1_000)).isEqualTo(250)
        assertThat(TriviaScore.points(3, answerMillis = 60_000)).isEqualTo(200)

        val arien = facts("arien")
        val random = Random(1)
        var session = TriviaEngine.start(arien, ranges, emptyMap(), TriviaConfig(length = 6, duels = false), random)
        val scores = mutableListOf<Int>()
        listOf(true, true, true, false, true).forEach { right ->
            val question = session.current as TriviaQuestion.CardNumber
            val answer = if (right) question.fact.value else question.choices.first { it != question.fact.value }
            val outcome = TriviaEngine.answer(session, TriviaAnswer.Number(answer), now)
            scores += outcome.session.lastPoints
            session = TriviaEngine.next(outcome.session, random)
        }
        assertThat(scores).isEqualTo(listOf(100, 100, 200, 0, 100))
        assertThat(session.score).isEqualTo(500)
    }

    // --- Survival ---

    private fun survival(seed: Int, pool: List<TriviaFact> = deck.facts) = TriviaEngine.start(
        pool,
        ranges,
        emptyMap(),
        TriviaConfig(length = TriviaConfig.ENDLESS),
        Random(seed),
        TriviaDraw.SURVIVAL,
        deck,
        now,
    )

    private fun wrongAnswer(question: TriviaQuestion): TriviaAnswer = when (question) {
        is TriviaQuestion.CardNumber -> TriviaAnswer.Number(question.choices.first { it != question.fact.value })

        is TriviaQuestion.HigherInitiative ->
            TriviaAnswer.Duel(DuelPick.entries.first { it != TriviaEngine.duelAnswer(question) })

        is TriviaQuestion.WhichCard -> TriviaAnswer.Card(
            question.options.first {
                it.cardId != question.fact.cardId
            }.cardId,
        )

        is TriviaQuestion.WhoseCard -> TriviaAnswer.Hero(question.heroIds.first { it != question.fact.heroId })
    }

    @Test
    fun `survival ends on the third miss, and running out of time is a miss`() {
        val random = Random(5)
        var session = survival(5)
        assertThat(session.lives).isEqualTo(TriviaEngine.SURVIVAL_LIVES)
        var outcome = TriviaEngine.answer(session, TriviaAnswer.TimeUp, now)
        assertThat(outcome.correct).isFalse()
        assertThat(outcome.session.lives).isEqualTo(2)
        assertThat(TriviaEngine.isLast(outcome.session)).isFalse()
        session = TriviaEngine.next(outcome.session, random)
        outcome = TriviaEngine.answer(session, wrongAnswer(session.current!!), now)
        session = TriviaEngine.next(outcome.session, random)
        outcome = TriviaEngine.answer(session, wrongAnswer(session.current!!), now)
        assertThat(outcome.session.lives).isEqualTo(0)
        assertThat(TriviaEngine.isLast(outcome.session)).isTrue()
        session = TriviaEngine.next(outcome.session, random)
        assertThat(session.finished).isTrue()
        assertThat(session.results).hasSize(3)
        // A miss never comes back: the run asks nothing twice.
        assertThat(session.retries).isEmpty()
    }

    @Test
    fun `a cleared level gives a life back, never more than three`() {
        val random = Random(9)
        var session = survival(9)
        // One miss, then five right: level 2 with the life back.
        session = TriviaEngine.next(TriviaEngine.answer(session, wrongAnswer(session.current!!), now).session, random)
        assertThat(session.lives).isEqualTo(2)
        repeat(TriviaEngine.SURVIVAL_LEVEL_UP) {
            session =
                TriviaEngine.next(TriviaEngine.answer(session, rightAnswer(session.current!!), now).session, random)
        }
        assertThat(session.level).isEqualTo(2)
        assertThat(session.lives).isEqualTo(3)
        repeat(TriviaEngine.SURVIVAL_LEVEL_UP) {
            session =
                TriviaEngine.next(TriviaEngine.answer(session, rightAnswer(session.current!!), now).session, random)
        }
        assertThat(session.level).isEqualTo(3)
        assertThat(session.lives).isEqualTo(3)
    }

    @Test
    fun `survival opens with Basic and Tier I cards, widens by level and recalls from level four`() {
        repeat(40) { seed ->
            val random = Random(seed)
            var session = survival(seed)
            val used = mutableSetOf<String>()
            while (session.level <= TriviaEngine.SURVIVAL_RECALL_LEVEL) {
                val question = session.current!!
                val level = session.level
                val allowed = TriviaEngine.survivalGroups(level)
                question.cardIds.forEach { cardId ->
                    assertWithMessage("seed $seed level $level $cardId").that(deck.group(cardId)).isIn(allowed)
                }
                if (question is TriviaQuestion.CardNumber) {
                    val recall = question.choices.size > TriviaEngine.CHOICE_COUNT ||
                        question.choices == ranges.getValue(question.fact.stat)
                    if (level >= TriviaEngine.SURVIVAL_RECALL_LEVEL) {
                        assertWithMessage(
                            "seed $seed",
                        ).that(question.choices).isEqualTo(ranges.getValue(question.fact.stat))
                    } else if (ranges.getValue(question.fact.stat).size > TriviaEngine.CHOICE_COUNT) {
                        assertWithMessage("seed $seed").that(recall).isFalse()
                    }
                }
                question.facts.forEach { assertWithMessage("seed $seed asked twice").that(used.add(it.key)).isTrue() }
                session = TriviaEngine.next(TriviaEngine.answer(session, rightAnswer(question), now).session, random)
            }
        }
        assertThat(TriviaEngine.survivalGroups(1)).containsExactly(CardGroup.BASIC, CardGroup.TIER_1)
        assertThat(TriviaEngine.survivalGroups(3)).containsExactlyElementsIn(CardGroup.entries)
    }

    // --- The other kinds of question, over the real catalog ---

    @Test
    fun `every kind is asked, each with exactly one right answer`() {
        val cards = catalog.heroes.flatMap { hero -> hero.cards.map { it.id to it } }.toMap()
        val names = catalog.heroes.flatMap { hero ->
            hero.cards.map { it.name to hero.id }
        }.groupBy({ it.first }, { it.second })
        val kinds = mutableMapOf<String, Int>()
        repeat(60) { seed ->
            val random = Random(seed)
            var session = survival(seed)
            repeat(40) {
                val question = session.current!!
                kinds.merge(question::class.simpleName!!, 1, Int::plus)
                when (question) {
                    is TriviaQuestion.WhichCard -> {
                        assertThat(question.options).hasSize(TriviaEngine.CHOICE_COUNT)
                        assertThat(question.options.map { it.cardId }).containsNoDuplicates()
                        question.options.forEach { option ->
                            // Read back from the catalog: same hero, same stat, the printed value.
                            val card = cards.getValue(option.cardId)
                            assertThat(card.heroId).isEqualTo(question.fact.heroId)
                            assertThat(option.stat).isEqualTo(question.fact.stat)
                            assertThat(option.stat.valueOf(card)).isEqualTo(option.value)
                        }
                        val right = question.options.filter { it.value == question.fact.value }
                        assertWithMessage("seed $seed $question").that(right).containsExactly(question.fact)
                    }

                    is TriviaQuestion.WhoseCard -> {
                        assertThat(question.heroIds).hasSize(TriviaEngine.CHOICE_COUNT)
                        assertThat(question.heroIds).containsNoDuplicates()
                        assertThat(question.heroIds).contains(question.fact.heroId)
                        // No hero offered beside the right one has a card of that name.
                        val owners = names.getValue(cards.getValue(question.fact.cardId).name)
                        assertWithMessage("seed $seed $question").that(question.heroIds.filter { it in owners })
                            .containsExactly(question.fact.heroId)
                    }

                    is TriviaQuestion.HigherInitiative ->
                        assertThat(question.first.cardId).isNotEqualTo(question.second.cardId)

                    is TriviaQuestion.CardNumber -> assertThat(question.choices).contains(question.fact.value)
                }
                val outcome = TriviaEngine.answer(session, rightAnswer(question), now)
                assertThat(outcome.correct).isTrue()
                assertThat(TriviaEngine.isCorrect(question, wrongAnswer(question))).isFalse()
                // Only a number question moves a box.
                assertThat(outcome.updates.isNotEmpty()).isEqualTo(question is TriviaQuestion.CardNumber)
                session = TriviaEngine.next(outcome.session, random)
            }
        }
        assertThat(kinds.keys).containsExactly("CardNumber", "HigherInitiative", "WhichCard", "WhoseCard")
        // Numbers stay the bulk of a round.
        assertThat(kinds.getValue("CardNumber")).isGreaterThan(kinds.values.sum() / 2)
    }

    @Test
    fun `a one-hero round never asks whose card it is, and a setup without the mix asks numbers only`() {
        val arien = facts("arien")
        val progress = arien.associate { seen(it, box = 1, ago = day) }
        fun kinds(config: TriviaConfig): Set<String> {
            val random = Random(4)
            var session = TriviaEngine.start(arien, ranges, progress, config, random, TriviaDraw.WEIGHTED, deck, now)
            return buildSet {
                repeat(200) {
                    val question = session.current!!
                    add(question::class.simpleName!!)
                    session =
                        TriviaEngine.next(TriviaEngine.answer(session, rightAnswer(question), now).session, random)
                }
            }
        }
        assertThat(kinds(TriviaConfig(length = TriviaConfig.ENDLESS)))
            .containsExactly("CardNumber", "HigherInitiative", "WhichCard")
        assertThat(kinds(TriviaConfig(length = TriviaConfig.ENDLESS, duels = false))).containsExactly("CardNumber")
    }

    @Test
    fun `a missed which-card question brings its number back as a number question`() {
        val arien = facts("arien")
        val progress = arien.associate { seen(it, box = 1, ago = day) }
        val config = TriviaConfig(length = TriviaConfig.ENDLESS)
        val seed = (0 until 500).first { seed ->
            TriviaEngine.start(arien, ranges, progress, config, Random(seed), TriviaDraw.WEIGHTED, deck, now)
                .current is TriviaQuestion.WhichCard
        }
        val random = Random(seed)
        var session = TriviaEngine.start(arien, ranges, progress, config, random, TriviaDraw.WEIGHTED, deck, now)
        val missed = (session.current as TriviaQuestion.WhichCard).fact
        session = TriviaEngine.next(TriviaEngine.answer(session, wrongAnswer(session.current!!), now).session, random)
        assertThat(session.retries.map { it.fact }).containsExactly(missed)
        var back: TriviaQuestion? = null
        repeat(TriviaEngine.RETRY_GAP + 2) {
            val question = session.current!!
            if (question is TriviaQuestion.CardNumber && question.fact == missed) back = question
            session = TriviaEngine.next(TriviaEngine.answer(session, rightAnswer(question), now).session, random)
        }
        assertThat(back).isNotNull()
    }

    // --- The daily goal ---

    @Test
    fun `the goal counts a day's right answers and a streak needs every day`() {
        var stats = TriviaStats()
        stats = TriviaDaily.add(stats, today = 100, right = TriviaDaily.GOAL - 1)
        assertThat(TriviaDaily.view(stats, 100)).isEqualTo(DailyGoal(TriviaDaily.GOAL - 1, TriviaDaily.GOAL, 0))
        stats = TriviaDaily.add(stats, 100, 1)
        assertThat(TriviaDaily.view(stats, 100).streak).isEqualTo(1)
        assertThat(TriviaDaily.view(stats, 100).met).isTrue()
        // More answers the same day don't count the day twice.
        stats = TriviaDaily.add(stats, 100, 30)
        assertThat(stats.streak).isEqualTo(1)
        // The next day starts at none, the streak still alive until that day ends.
        assertThat(TriviaDaily.view(stats, 101)).isEqualTo(DailyGoal(0, TriviaDaily.GOAL, 1))
        stats = TriviaDaily.add(stats, 101, TriviaDaily.GOAL)
        assertThat(TriviaDaily.view(stats, 101).streak).isEqualTo(2)
        // A day skipped: the streak is over, and the next goal met starts a new one.
        assertThat(TriviaDaily.view(stats, 103).streak).isEqualTo(0)
        stats = TriviaDaily.add(stats, 103, TriviaDaily.GOAL)
        assertThat(stats.streak).isEqualTo(1)
    }

    @Test
    fun `the best survival run only ever goes up`() {
        var stats = TriviaDaily.survival(TriviaStats(), score = 900, right = 8)
        stats = TriviaDaily.survival(stats, score = 400, right = 10)
        assertThat(stats.bestSurvivalScore).isEqualTo(900)
        assertThat(stats.bestSurvivalRight).isEqualTo(10)
    }

    @Test
    fun `medals follow the share of a deck that is learned`() {
        fun medal(mastered: Int) = HeroMedal.of(MasterySummary(total = 60, mastered = mastered, learning = 0))
        assertThat(medal(0)).isEqualTo(HeroMedal.NONE)
        assertThat(medal(14)).isEqualTo(HeroMedal.NONE)
        assertThat(medal(15)).isEqualTo(HeroMedal.BRONZE)
        assertThat(medal(36)).isEqualTo(HeroMedal.SILVER)
        assertThat(medal(59)).isEqualTo(HeroMedal.SILVER)
        assertThat(medal(60)).isEqualTo(HeroMedal.GOLD)
        assertThat(HeroMedal.of(MasterySummary(0, 0, 0))).isEqualTo(HeroMedal.NONE)
    }
}
