package dev.quinton.goa.core.data.trivia

import dev.quinton.goa.core.data.CatalogRepository
import dev.quinton.goa.core.data.EditClock
import dev.quinton.goa.core.data.GroupRepository
import dev.quinton.goa.core.data.PlayerRepository
import dev.quinton.goa.core.data.SettingsRepository
import dev.quinton.goa.core.data.TriviaProgressRepository
import dev.quinton.goa.core.data.TriviaRoundRepository
import dev.quinton.goa.core.domain.trivia.AnswerStyle
import dev.quinton.goa.core.domain.trivia.DailyGoal
import dev.quinton.goa.core.domain.trivia.DuelPick
import dev.quinton.goa.core.domain.trivia.FactProgress
import dev.quinton.goa.core.domain.trivia.HeroMedal
import dev.quinton.goa.core.domain.trivia.LeaderboardPeriod
import dev.quinton.goa.core.domain.trivia.TriviaAnswer
import dev.quinton.goa.core.domain.trivia.TriviaChallenge
import dev.quinton.goa.core.domain.trivia.TriviaConfig
import dev.quinton.goa.core.domain.trivia.TriviaDaily
import dev.quinton.goa.core.domain.trivia.TriviaDeck
import dev.quinton.goa.core.domain.trivia.TriviaDraw
import dev.quinton.goa.core.domain.trivia.TriviaEngine
import dev.quinton.goa.core.domain.trivia.TriviaFact
import dev.quinton.goa.core.domain.trivia.TriviaFacts
import dev.quinton.goa.core.domain.trivia.TriviaLeaderboard
import dev.quinton.goa.core.domain.trivia.TriviaMastery
import dev.quinton.goa.core.domain.trivia.TriviaPlanner
import dev.quinton.goa.core.domain.trivia.TriviaQuestion
import dev.quinton.goa.core.domain.trivia.TriviaResult
import dev.quinton.goa.core.domain.trivia.TriviaRounds
import dev.quinton.goa.core.domain.trivia.TriviaScore
import dev.quinton.goa.core.domain.trivia.TriviaSession
import dev.quinton.goa.core.domain.trivia.TriviaStat
import dev.quinton.goa.core.domain.trivia.TriviaStats
import dev.quinton.goa.core.model.catalog.CardColor
import dev.quinton.goa.core.model.catalog.Catalog
import dev.quinton.goa.core.model.settings.AppSettings
import dev.quinton.goa.core.model.trivia.TriviaRound
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random
import kotlin.time.TimeSource
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Monotonic milliseconds for answer times (not the wall clock: it can jump). */
fun interface QuizTicker {
    fun millis(): Long

    companion object {
        private val origin = TimeSource.Monotonic.markNow()

        /** Milliseconds since the app started, on the platform's monotonic clock. */
        val System = QuizTicker { origin.elapsedNow().inWholeMilliseconds }
    }
}

/**
 * A quiz round (ADR-028) or the Challenge (ADR-032), run by the phone's `TriviaQuizViewModel` and the
 * web app's quiz screen in their own [scope]. The round is played as the home's "Playing as"
 * pick; when its summary appears it is recorded once as a [dev.quinton.goa.core.model.trivia.TriviaRound]
 * (not for Guest, not for an unfinished Challenge, never on Leave). Answer time runs from a question
 * appearing to its answer and pauses while the screen isn't visible ([onVisible]).
 */
@Suppress("TooManyFunctions", "LongParameterList")
class TriviaQuizModel(
    private val scope: CoroutineScope,
    private val route: TriviaQuizRequest,
    private val catalogRepository: CatalogRepository,
    private val settingsRepository: SettingsRepository,
    private val progressRepository: TriviaProgressRepository,
    private val playerRepository: PlayerRepository,
    private val groupRepository: GroupRepository,
    private val roundRepository: TriviaRoundRepository,
    private val clock: EditClock,
    /** Seeded in tests so a round is reproducible. */
    private val random: Random = Random.Default,
    private val ticker: QuizTicker = QuizTicker.System,
    private val newId: () -> String = { Uuid.random().toString() },
    /** Works out the summary's place off the main thread; a test dispatcher in tests. */
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    /**
     * How long a right answer stays before the round moves on by itself, when the setup asks for
     * that ([TriviaConfig.autoNext]); 0 = never (tests and screenshots, which look at the answer).
     */
    private val autoNextMillis: Long = AUTO_NEXT_MILLIS,
    /** Survival's clock runs; false in tests that don't time anything. */
    private val timed: Boolean = true,
    /** The local calendar day of a moment, for the daily goal. */
    private val dayOf: (Long) -> Int = ::triviaDay,
) {
    private val mode: QuizMode = when {
        route.challenge -> QuizMode.CHALLENGE

        // "Practise the missed ones" is always a plain round on those numbers.
        route.factKeys.isNotEmpty() -> QuizMode.PRACTICE

        route.mode == TriviaQuizRequest.MODE_TODAY -> QuizMode.TODAY

        route.mode == TriviaQuizRequest.MODE_SURVIVAL -> QuizMode.SURVIVAL

        else -> QuizMode.PRACTICE
    }

    /** The setup the route carries; [TriviaSession.config] is what the round really runs on. */
    private val config: TriviaConfig = if (route.challenge) TriviaChallenge.CONFIG else TriviaText.decode(route.config)

    private val state = MutableStateFlow<TriviaQuizUiState>(TriviaQuizUiState.Loading)
    val uiState: StateFlow<TriviaQuizUiState> = state.asStateFlow()

    private var session: TriviaSession? = null
    private var settings = AppSettings()
    private var catalog = Catalog.EMPTY
    private var deck = TriviaDeck.EMPTY
    private var heroFacts: Map<String, List<TriviaFact>> = emptyMap()
    private var present = QuizPresenter.EMPTY
    private var catalogVersion = 0

    /** This device's habit and records as this round sees them: read once, then moved along with every answer. */
    private var stats = TriviaStats()
    private var statsAtStart = TriviaStats()

    /** Move on by itself after a right answer: the setup's switch, off while a screen reader is on. */
    private var autoNext = true
    private var assisted = false
    private var autoJob: Job? = null
    private var timerJob: Job? = null

    /** Who this round is played as, read once when the quiz opens. */
    private var playing = PlayingAsState.GUEST_ONLY

    /** Progress when the round began: what "learned this round" is measured against. */
    private var startProgress: Map<String, FactProgress> = emptyMap()

    // The round being played: its id and start, and the summed answer time.
    private var roundId = ""
    private var startedAt = 0L
    private var answerMillis = 0L

    /** Time spent on the open question while visible so far, and when the visible stretch began. */
    private var questionMillis = 0L
    private var shownAt: Long? = null
    private var visible = true

    /** Rounds already recorded: each at most once, whatever calls [publish] again. */
    private val recorded = mutableSetOf<String>()
    private var standingJob: Job? = null

    init {
        scope.launch { load() }
    }

    private suspend fun load() {
        catalog = catalogRepository.catalog.catch { emit(Catalog.EMPTY) }.first()
        settings = runCatching { settingsRepository.settings.first() }.getOrDefault(AppSettings())
        val progress = runCatching { progressRepository.progress.first() }.getOrDefault(emptyMap())
        playing = runCatching { currentPlayingAs(playerRepository, groupRepository, progressRepository) }
            .getOrDefault(PlayingAsState.GUEST_ONLY)
        stats = runCatching { progressRepository.stats.first() }.getOrDefault(TriviaStats())
        // A round on the player's own setup carries the switch; the fixed rounds follow the last setup saved.
        autoNext = if (mode == QuizMode.PRACTICE) {
            config.autoNext
        } else {
            runCatching { progressRepository.lastConfig.first() }.getOrNull()?.autoNext ?: true
        }
        catalogVersion = catalog.dataVersion
        deck = TriviaDeck.of(catalog)
        heroFacts = deck.facts.groupBy { it.heroId }
        val cards =
            catalog.heroes.flatMap { hero -> hero.cards.map { TriviaCardUi.of(hero, it) } }.associateBy { it.cardId }
        present = QuizPresenter(catalog, cards, heroFacts)
        begin(newSession(progress))
    }

    /** A fresh round of this screen's kind on [progress]. */
    private fun newSession(progress: Map<String, FactProgress>): TriviaSession {
        val ranges = TriviaFacts.valueRange(catalog)
        val now = clock.now()
        return when (mode) {
            QuizMode.CHALLENGE -> TriviaChallenge.start(catalog, progress, random)

            QuizMode.SURVIVAL -> TriviaEngine.start(
                TriviaFacts.of(catalog, scopeHeroes(emptyList())),
                ranges,
                progress,
                SURVIVAL_CONFIG,
                random,
                TriviaDraw.SURVIVAL,
                deck,
                now,
            )

            QuizMode.TODAY -> {
                val heroes = scopeHeroes(config.heroIds).map { it to heroFacts[it].orEmpty() }
                val plan = TriviaPlanner.plan(heroes, progress, now)
                if (plan.facts.isEmpty()) {
                    // Everything learned and nothing due: a weighted round over the same heroes keeps it fresh.
                    val all = heroes.flatMap { it.second }
                    TriviaEngine.start(all, ranges, progress, TODAY_CONFIG, random, TriviaDraw.WEIGHTED, deck, now)
                } else {
                    val planned = TODAY_CONFIG.copy(length = plan.size)
                    TriviaEngine.start(plan.facts, ranges, progress, planned, random, TriviaDraw.PLANNED, deck, now)
                }
            }

            QuizMode.PRACTICE ->
                TriviaEngine.start(pool(), ranges, progress, config, random, TriviaDraw.WEIGHTED, deck, now)
        }
    }

    /** [chosen] heroes that exist, or every hero of the owned products. */
    private fun scopeHeroes(chosen: List<String>): List<String> {
        val owned = settings.ownedProducts
        return chosen.filter { catalog.hero(it) != null }.ifEmpty {
            catalog.heroes.filter { owned.isEmpty() || it.product in owned }.map { it.id }
        }
    }

    private fun pool(): List<TriviaFact> {
        if (route.factKeys.isNotEmpty()) {
            // "Practise the missed ones": exactly those numbers, wherever they are.
            val keys = route.factKeys.toSet()
            return TriviaFacts.of(catalog, catalog.heroes.map { it.id }).filter { it.key in keys }
        }
        return TriviaFacts.of(catalog, scopeHeroes(config.heroIds), config.stats, config.groups)
    }

    private fun begin(next: TriviaSession) {
        startProgress = next.progress
        statsAtStart = stats
        roundId = newId()
        startedAt = clock.now()
        answerMillis = 0
        standingJob?.cancel()
        autoJob?.cancel()
        publish(next)
        startTiming(next)
    }

    fun answer(answer: TriviaAnswer) {
        val current = session ?: return
        if (current.finished || current.answered) return
        val taken = stopTiming()
        val outcome = TriviaEngine.answer(current, answer, clock.now(), taken)
        if (outcome.session === current) return
        answerMillis += taken
        if (outcome.correct && playing.movesProgress) {
            // The day's goal counts right answers of this phone's own player, as mastery does.
            val today = dayOf(clock.now())
            stats = TriviaDaily.add(stats, today, 1)
            scope.launch {
                withContext(NonCancellable) {
                    runCatching { progressRepository.updateStats { TriviaDaily.add(it, today, 1) } }
                }
            }
        }
        // Stored right away: leaving mid-round keeps what was learned. NonCancellable, so clearing the
        // view model straight after an answer (Back, End → Done) can't drop the write. Only for this
        // phone's "You" (or anyone while no "You" is set): passing the phone round keeps the owner's
        // mastery theirs (ADR-032).
        if (outcome.updates.isNotEmpty() && playing.movesProgress) {
            scope.launch { withContext(NonCancellable) { progressRepository.record(outcome.updates) } }
        }
        publish(outcome.session)
        val wait = autoNextWait(outcome.session, outcome.correct)
        if (wait != null) {
            autoJob = scope.launch {
                delay(wait)
                next()
            }
        }
    }

    /** How long the answer just given stays before the round moves on by itself; null = it waits for Next. */
    private fun autoNextWait(session: TriviaSession, correct: Boolean): Long? = when {
        !correct || !autoNext || assisted || autoNextMillis <= 0 -> null
        levelUp(session) -> autoNextMillis * LEVEL_UP_BEATS
        else -> autoNextMillis
    }

    /** The answer just given cleared a Survival level. */
    private fun levelUp(session: TriviaSession): Boolean = session.lives != null &&
        session.results.lastOrNull()?.correct == true &&
        session.correctCount % TriviaEngine.SURVIVAL_LEVEL_UP == 0

    fun next() {
        autoJob?.cancel()
        val current = session ?: return
        if (current.finished || !current.answered) return
        val next = TriviaEngine.next(current, random)
        publish(next)
        startTiming(next)
    }

    /** Ends the round now and shows the summary. */
    fun stop() {
        val current = session ?: return
        if (current.finished) return
        autoJob?.cancel()
        stopTiming()
        publish(TriviaEngine.stop(current))
    }

    /** A new round of the same kind (a Challenge: a new draw; the day's session: planned again). */
    fun playAgain() {
        val current = session ?: return
        begin(
            if (mode == QuizMode.PRACTICE) {
                TriviaEngine.start(
                    current.pool,
                    current.ranges,
                    current.progress,
                    config,
                    random,
                    current.draw,
                    deck,
                    clock.now(),
                )
            } else {
                newSession(current.progress)
            },
        )
    }

    /**
     * A screen reader is on ([active]): nothing moves on by itself and Survival's clock doesn't
     * run, so every answer can be heard out.
     */
    fun onScreenReader(active: Boolean) {
        if (assisted == active) return
        assisted = active
        if (active) {
            autoJob?.cancel()
            timerJob?.cancel()
        }
        session?.let { if (!it.finished) state.value = playing(it) }
    }

    /** Survival's time for the question on screen; null when this round has no clock. */
    private fun timeLimit(session: TriviaSession): Long? {
        if (mode != QuizMode.SURVIVAL || !timed || assisted) return null
        val recall = (session.current as? TriviaQuestion.CardNumber)?.let {
            it.choices.size > TriviaEngine.CHOICE_COUNT
        }
        val base = (SURVIVAL_SECONDS - (session.level - 1)).coerceAtLeast(SURVIVAL_MIN_SECONDS)
        return (base + if (recall == true) SURVIVAL_RECALL_SECONDS else 0) * MILLIS_PER_SECOND
    }

    /** Starts (or restarts) the clock for what is left of the open question's time. */
    private fun runTimer() {
        timerJob?.cancel()
        val current = session ?: return
        val limit = timeLimit(current) ?: return
        if (shownAt == null) return
        val left = (limit - questionMillis).coerceAtLeast(0)
        timerJob = scope.launch {
            delay(left)
            answer(TriviaAnswer.TimeUp)
        }
    }

    /**
     * The quiz screen is in view ([visible] true) or not (the app went to the background, the screen
     * was left): answer time only runs while a question is in view and unanswered.
     */
    fun onVisible(visible: Boolean) {
        if (this.visible == visible) return
        this.visible = visible
        val open = session?.let { !it.finished && !it.answered } == true
        if (!visible) {
            shownAt?.let { questionMillis += ticker.millis() - it }
            shownAt = null
            timerJob?.cancel()
        } else if (open) {
            shownAt = ticker.millis()
            runTimer()
        }
        // The clock on screen stops and starts with it.
        session?.let { if (open && timeLimit(it) != null) state.value = playing(it) }
    }

    /** A new question is on screen: its time starts now (if the screen is in view). */
    private fun startTiming(session: TriviaSession) {
        questionMillis = 0
        shownAt = if (visible && !session.finished && !session.answered) ticker.millis() else null
        runTimer()
    }

    /** The open question was answered (or the round ended): its time, and the clock stops. */
    private fun stopTiming(): Long {
        timerJob?.cancel()
        val total = questionMillis + (shownAt?.let { ticker.millis() - it } ?: 0)
        questionMillis = 0
        shownAt = null
        return total.coerceAtLeast(0)
    }

    /**
     * Records the round once, when its summary first appears: played as a player, with at least one
     * answer, and for a Challenge only with every question answered. A finished Challenge then
     * follows the player's place on the board.
     */
    @Suppress("SwallowedException") // a failed write becomes the summary's "couldn't be saved"
    private fun record(finished: TriviaSession) {
        val id = roundId
        if (!recorded.add(id)) return
        if (mode == QuizMode.SURVIVAL && playing.movesProgress && finished.results.isNotEmpty()) {
            val score = finished.score
            val right = finished.correctCount
            stats = TriviaDaily.survival(stats, score, right)
            scope.launch {
                withContext(NonCancellable) {
                    runCatching { progressRepository.updateStats { TriviaDaily.survival(it, score, right) } }
                }
            }
        }
        val player = playing.player ?: return
        val round = TriviaRounds.of(
            finished,
            id = id,
            playerId = player.id,
            challenge = route.challenge,
            playedAt = startedAt,
            answerMillis = answerMillis,
            catalogVersion = catalogVersion,
        ) ?: return
        standingJob = scope.launch {
            val saved = withContext(NonCancellable) {
                try {
                    roundRepository.add(round)
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (@Suppress("TooGenericExceptionCaught") e: Throwable) {
                    // A full disk or a database error: the round is lost, the summary says so.
                    false
                }
            }
            if (!saved) {
                state.update { current ->
                    if (current is TriviaQuizUiState.Summary) current.copy(saveFailed = true) else current
                }
            } else if (route.challenge) {
                try {
                    follow(round)
                } catch (e: CancellationException) {
                    throw e
                } catch (@Suppress("TooGenericExceptionCaught") e: Throwable) {
                    // The board can't be read (storage error): the summary just shows no place.
                }
            }
        }
    }

    private suspend fun follow(round: TriviaRound) {
        combine(roundRepository.observeRounds(), playerRepository.observePlayers(includeArchived = true)) {
                rounds,
                all,
            ->
            if (rounds.none { it.id == round.id }) {
                null
            } else {
                val board = TriviaLeaderboard.build(rounds, all, null, clock.now(), LeaderboardPeriod.ALL_TIME)
                TriviaLeaderboard.standing(board, round.playerId)
            }
        }.filterNotNull().distinctUntilChanged().flowOn(computeDispatcher).collect { standing ->
            state.update { current ->
                val summary = current as? TriviaQuizUiState.Summary
                val result = summary?.challenge?.takeIf { it.roundId == round.id }
                if (result == null) current else summary.copy(challenge = result.copy(standing = standing))
            }
        }
    }

    /**
     * The round of only the numbers missed in this one: no duels, each number about twice
     * ([TriviaConfig.forPractice]); null when nothing was missed.
     */
    fun practiseRoute(): TriviaQuizRequest? {
        val missed = session?.missedFacts.orEmpty()
        if (missed.isEmpty()) return null
        val setup = if (mode == QuizMode.PRACTICE) config else TriviaConfig(autoNext = autoNext)
        return TriviaQuizRequest(TriviaText.encode(setup.forPractice(missed.size)), missed.map { it.key })
    }

    /** True when [other] would replay this very round (same setup and facts). */
    fun isSameRound(other: TriviaQuizRequest): Boolean = other == route

    private fun publish(next: TriviaSession) {
        session = next
        state.value = when {
            next.pool.isEmpty() -> TriviaQuizUiState.Empty
            next.finished -> summary(next)
            else -> playing(next)
        }
        // After the summary is on screen: what the save and the board say updates it in place.
        if (next.pool.isNotEmpty() && next.finished) record(next)
    }

    private fun playing(session: TriviaSession): TriviaQuizUiState.Playing {
        val question = requireNotNull(session.current)
        val result = session.results.lastOrNull()?.takeIf { session.answered }
        return TriviaQuizUiState.Playing(
            number = session.results.size + if (session.answered) 0 else 1,
            length = session.length,
            correctCount = session.correctCount,
            streak = session.streak,
            question = present.questionUi(question),
            answer = session.answer,
            correct = result?.correct,
            feedback = result?.let { present.feedback(it) },
            lastQuestion = session.answered && TriviaEngine.isLast(session),
            hapticsEnabled = settings.hapticsEnabled,
            challenge = route.challenge,
            playerName = playing.player?.name,
            mode = mode,
            score = session.score,
            points = if (result != null) session.lastPoints else 0,
            // Answered: the multiplier that answer got; open: the one the next right answer gets.
            combo = if (result?.correct == true) TriviaScore.combo(session.streak) else session.combo,
            lives = session.lives,
            level = session.level.takeIf { session.lives != null },
            levelUp = session.answered && levelUp(session),
            timer = if (session.answered) {
                null
            } else {
                timeLimit(session)?.let { limit ->
                    val spent = questionMillis + (shownAt?.let { ticker.millis() - it } ?: 0)
                    QuizTimerUi(limit, (limit - spent).coerceIn(0, limit), running = shownAt != null)
                }
            },
            autoNextMillis = result?.let { autoNextWait(session, it.correct) },
            reveal = if (session.answered) present.reveal(question) else emptyList(),
        )
    }

    private fun summary(session: TriviaSession): TriviaQuizUiState.Summary {
        val learned = if (!playing.movesProgress) {
            0
        } else {
            session.results.mapNotNull { (it.question as? TriviaQuestion.CardNumber)?.fact }
                .distinctBy { it.key }
                .count { fact ->
                    TriviaMastery.isMastered(fact, session.progress[fact.key]) &&
                        !TriviaMastery.isMastered(fact, startProgress[fact.key])
                }
        }
        return TriviaQuizUiState.Summary(
            correct = session.correctCount,
            asked = session.results.size,
            bestStreak = session.bestStreak,
            learned = learned,
            misses = misses(session),
            progressSaved = playing.movesProgress,
            playerName = playing.player?.name,
            mode = mode,
            score = session.score,
            gains = if (playing.movesProgress) gains(session) else emptyList(),
            daily = daily(session),
            goalMet = playing.movesProgress && stats.goalDay != statsAtStart.goalDay,
            survival = if (mode == QuizMode.SURVIVAL && session.results.isNotEmpty()) {
                val best = maxOf(stats.bestSurvivalScore, session.score)
                SurvivalResultUi(
                    level = session.level,
                    best = best,
                    newBest = playing.movesProgress && session.score > statsAtStart.bestSurvivalScore,
                )
            } else {
                null
            },
            challenge = if (route.challenge) {
                ChallengeResultUi(
                    finished = TriviaChallenge.isFinished(session),
                    answerMillis = answerMillis,
                    roundId = roundId,
                )
            } else {
                null
            },
        )
    }

    /** The day's goal with this round in it; null when the round didn't count (another player's, or nothing right). */
    private fun daily(session: TriviaSession): DailyGoal? =
        if (playing.movesProgress && session.correctCount > 0) TriviaDaily.view(stats, dayOf(clock.now())) else null

    /** Each question missed once, with how often ([MissUi.times]), in the order first missed. */
    private fun misses(session: TriviaSession): List<MissUi> =
        session.results.filterNot { it.correct }.groupBy { it.question }.values
            .map { same -> present.miss(same.last()).copy(times = same.size) }

    /** The heroes whose learned numbers moved most this round, medals first. */
    private fun gains(session: TriviaSession): List<HeroGainUi> {
        val touched = session.results.flatMap { r -> r.question.facts.map { it.heroId } }.distinct()
        return touched.mapNotNull { heroId ->
            val hero = catalog.hero(heroId) ?: return@mapNotNull null
            val facts = heroFacts[heroId].orEmpty()
            val before = TriviaMastery.summary(facts, startProgress)
            val after = TriviaMastery.summary(facts, session.progress)
            if (after.mastered == before.mastered) return@mapNotNull null
            val medal = HeroMedal.of(after)
            HeroGainUi(
                heroId = heroId,
                name = hero.name,
                portrait = hero.portrait,
                before = before.mastered,
                after = after.mastered,
                total = after.total,
                medal = medal,
                medalWon = medal > HeroMedal.of(before),
            )
        }.sortedWith(compareByDescending<HeroGainUi> { it.medalWon }.thenByDescending { it.after - it.before })
            .take(MAX_GAINS)
    }

    companion object {
        /** A right answer stays this long before the round moves on by itself. */
        const val AUTO_NEXT_MILLIS = 1_100L

        /** A cleared level stays this many times longer. */
        private const val LEVEL_UP_BEATS = 2

        /** Survival's clock: this long at level 1, a second less per level down to the least; recall gets more. */
        private const val SURVIVAL_SECONDS = 15L
        private const val SURVIVAL_MIN_SECONDS = 8L
        private const val SURVIVAL_RECALL_SECONDS = 5L
        private const val MILLIS_PER_SECOND = 1_000L

        private const val MAX_GAINS = 3

        /** Survival: every number on every card of the owned heroes, four choices, the other kinds mixed in. */
        private val SURVIVAL_CONFIG = TriviaConfig(length = TriviaConfig.ENDLESS, answerStyle = AnswerStyle.CHOICES)

        /** The day's session: recognise a new number, recall one half learned; its length is the plan's. */
        private val TODAY_CONFIG = TriviaConfig(length = TriviaPlanner.SIZE, answerStyle = AnswerStyle.ADAPTIVE)
    }
}
