package dev.quinton.goa.core.game.engine

import dev.quinton.goa.core.game.AnswerResult
import dev.quinton.goa.core.game.Choice
import dev.quinton.goa.core.game.Controller
import dev.quinton.goa.core.game.Decision
import dev.quinton.goa.core.game.GameEvent
import dev.quinton.goa.core.game.GameSession
import dev.quinton.goa.core.game.GameSetup
import dev.quinton.goa.core.game.GameView
import dev.quinton.goa.core.game.HeroView
import dev.quinton.goa.core.game.SavedGame
import dev.quinton.goa.core.game.TurnReview
import dev.quinton.goa.core.model.match.Team
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** An answer as recorded in the game's history. */
@Serializable
data class AnswerRecord(val decisionId: Long, val seat: String, val choice: Choice)

/** A persistent (shared-tail) list, newest first: forks share history and events for free. */
internal class Chain<T>(val head: T, val tail: Chain<T>?, val size: Int) {
    companion object {
        fun <T> push(c: Chain<T>?, v: T): Chain<T> = Chain(v, c, (c?.size ?: 0) + 1)

        fun <T> toList(c: Chain<T>?): List<T> {
            val out = ArrayList<T>(c?.size ?: 0)
            var at = c
            while (at != null) {
                out += at.head
                at = at.tail
            }
            out.reverse()
            return out
        }
    }
}

@Serializable
internal class SavedPayload(
    val initial: GameState,
    val answers: List<AnswerRecord>,
)

/**
 * A game in progress (ENGINE.md "Re-execution"): [checkpoint] is the state at the start of the current
 * step; [segment] the answers given since. Every answer re-runs the step from the checkpoint; a run
 * that reaches an unanswered decision stops there and its partly applied copy is what [view] shows.
 */
class EngineSession private constructor(
    private val data: EngineData,
    override val setup: GameSetup,
    /** The state the game (or position) started from; never mutated. */
    private val initial: GameState,
    private val lenient: Random?,
    /** A fork's state comes from the session it copies: no copy of [initial] to start from. */
    fork: Boolean,
) : GameSession {
    internal constructor(
        data: EngineData,
        setup: GameSetup,
        initial: GameState,
        lenient: Random? = null,
    ) : this(data, setup, initial, lenient, fork = false)

    private var checkpoint: GameState = if (fork) initial else initial.copy()
    private var segment: ArrayList<Choice> = ArrayList()

    /**
     * How many of [segment]'s answers are known to replay as given on [checkpoint] ([Game]'s `trusted`): each
     * was accepted from a run on this checkpoint with every answer before it trusted. A determinization starts
     * at 0 under the real step's answers (a [lenient] run may have to replace one of those), so it trusts no
     * answer until that step ends; an edited view ([viewWith]) is [NEVER] (its pending question was asked on the
     * unedited start). A new step starts at 0.
     */
    private var trusted: Int = 0
    private var display: GameState = checkpoint
    private var pendingDecision: Decision? = null
    private var history: Chain<AnswerRecord>? = null
    private var committed: Chain<GameEvent>? = null
    private var partial: List<GameEvent> = emptyList()
    private var eventsCache: List<GameEvent>? = null

    /** States kept at turn boundaries for [review] and [positionAt] (ADR-037), newest first. */
    private var marks: Chain<Mark>? = null

    override val pending: Decision? get() = pendingDecision

    override val events: List<GameEvent>
        get() = eventsCache ?: (Chain.toList(committed) + partial).also { eventsCache = it }

    private val eventCount: Int get() = (committed?.size ?: 0) + partial.size

    /** The state shown now (tests, the AI's evaluation, puzzles). Treat as read-only. */
    val state: GameState get() = display

    /** The engine data this session runs on (the AI's evaluation reads card data and maps from it). */
    internal val engineData: EngineData get() = data

    /** The state at the start of the current step (puzzle solver's transposition key). Read-only. */
    internal val checkpointState: GameState get() = checkpoint

    /** The answers given in the current step so far (with [checkpointState] they fix the position). */
    internal val stepAnswers: List<Choice> get() = segment

    /**
     * Stops the game before a step whose start state matches (a puzzle's deadline): [pending] becomes
     * null as at the end of a game. Checked only between steps; copied by [forkSession].
     */
    internal var haltWhen: ((GameState) -> Boolean)? = null

    /**
     * A search copy (the AI's determinized games and their forks): questions carry no explanations
     * for a player ([Game.explain]); the options, answers and outcomes are the same. Copied by forks.
     */
    internal var quiet: Boolean = false

    internal fun start(): EngineSession {
        for (m in Mark.initial(checkpoint)) marks = Chain.push(marks, m)
        advance()
        return this
    }

    private fun advance() {
        eventsCache = null
        var steps = 0
        while (true) {
            // A round has well under a thousand steps without a question; more means a flow bug.
            check(++steps < MAX_STEPS_WITHOUT_DECISION) { "The game made no progress (step ${checkpoint.step})" }
            if (segment.isEmpty() && haltWhen?.invoke(checkpoint) == true) {
                display = checkpoint
                pendingDecision = null
                return
            }
            val work = checkpoint.copy()
            val g = Game(data, work, segment, RunMode.NORMAL, lenient, explain = !quiet, trusted = trusted)
            try {
                g.runStep()
                commit(work, g)
                if (work.step == Step.GAME_OVER) {
                    pendingDecision = null
                    return
                }
            } catch (s: Suspend) {
                display = work
                partial = ArrayList(g.events)
                pendingDecision = s.decision
                return
            } catch (_: GameEnded) {
                commit(work, g)
                pendingDecision = null
                return
            }
        }
    }

    private fun commit(work: GameState, g: Game) {
        val from = checkpoint.step
        work.decisions += g.asked
        checkpoint = work
        display = work
        for (e in g.events) committed = Chain.push(committed, e)
        partial = emptyList()
        segment = ArrayList()
        trusted = 0
        Mark.after(from, work, committed?.size ?: 0)?.let { marks = Chain.push(marks, it) }
    }

    override fun view(seat: String?): GameView = Views.build(data, setup, display, seat)

    /** [seat]'s own hero in [view] for [seat], without the rest of the table (a forecast needs nothing else). */
    fun ownHero(seat: String): HeroView = Views.ownHero(data, setup, display, seat)

    override fun review(viewers: Set<String>): List<TurnReview> =
        Review.turns(data, setup, Chain.toList(marks), events, display, viewers)

    override fun positionAt(round: Int, turn: Int, viewers: Set<String>): GameView? =
        Review.start(Chain.toList(marks), round, turn)?.let { Views.merged(data, setup, it, viewers) }

    override fun answer(decisionId: Long, choice: Choice): AnswerResult {
        val p = pendingDecision ?: return AnswerResult.Rejected("The game is over")
        if (decisionId != p.id) return AnswerResult.Rejected("Stale decision $decisionId (pending ${p.id})")
        if (choice !in p.options) return AnswerResult.Rejected("Not one of the options")
        val before = eventCount
        // An answer to a question asked on trusted answers replays as given (the run is deterministic).
        val extend = trusted == segment.size
        segment.add(choice)
        if (extend) trusted = segment.size
        history = Chain.push(history, AnswerRecord(decisionId, p.seat, choice))
        advance()
        return AnswerResult.Accepted(eventsAfter(before))
    }

    /**
     * [events] without the first [count], read from the end of the log: [answer] returns what one answer added,
     * and building the whole log for it made every answer cost as much as the game was long.
     */
    private fun eventsAfter(count: Int): List<GameEvent> {
        val done = committed?.size ?: 0
        if (count >= done) return partial.drop(count - done)
        val out = ArrayList<GameEvent>(done - count + partial.size)
        var at = committed
        repeat(done - count) {
            at?.let { out += it.head }
            at = at?.tail
        }
        out.reverse()
        out += partial
        return out
    }

    override fun save(): SavedGame = SavedGame(
        engineVersion = GameEngine.ENGINE_VERSION,
        setup = setup,
        payload = JSON.encodeToString(SavedPayload.serializer(), SavedPayload(initial, Chain.toList(history))),
    )

    override fun fork(): GameSession = forkSession()

    /** A copy with its own future; shares the immutable history and event chains. */
    fun forkSession(): EngineSession {
        val f = EngineSession(data, setup, initial, lenient, fork = true)
        f.checkpoint = checkpoint
        f.segment = ArrayList(segment)
        f.trusted = trusted
        f.display = if (display === checkpoint) f.checkpoint else display.copy()
        f.pendingDecision = pendingDecision
        f.history = history
        f.committed = committed
        f.partial = partial
        f.marks = marks
        f.haltWhen = haltWhen
        f.quiet = quiet
        // The checkpoint is never mutated in place (each run works on a copy), so sharing it is safe.
        return f
    }

    /**
     * A fork that stops before a step whose start state matches [stop], as at the end of a game ([pending]
     * null). The game server forecasts simultaneous questions on these (ADR-056): the last seat's answer
     * must not run on into the reveal or the next round, with placeholders for everyone else's cards.
     */
    fun forkHalting(stop: (GameState) -> Boolean): EngineSession = forkSession().also { it.haltWhen = stop }

    /**
     * A copy of this position as someone else sees it (the AI's opponent model): [edit] changes a copy of the
     * step's start and of the shown state alike (e.g. a facedown card back into its hand), and the pending
     * question stays, so answers on the copy re-run the step from the edited start. Only for edits that leave
     * the step's answers so far valid (hand and played-card zones); an AI never answers the real game on it.
     */
    internal fun viewWith(edit: (GameState) -> Unit): EngineSession {
        val f = forkSession()
        val cp = checkpoint.copy()
        edit(cp)
        f.checkpoint = cp
        f.trusted = NEVER
        f.display = if (display === checkpoint) {
            cp
        } else {
            display.copy().also(edit)
        }
        return f
    }

    /**
     * A fork that is answered at once (the puzzle solver): like [forkSession] but shares the displayed
     * state instead of copying it, since the next answer replaces it. Don't read its state before answering.
     */
    internal fun forkForAnswer(): EngineSession {
        val f = EngineSession(data, setup, initial, lenient, fork = true)
        f.checkpoint = checkpoint
        f.segment = ArrayList(segment)
        f.trusted = trusted
        f.display = display
        f.pendingDecision = pendingDecision
        f.history = history
        f.committed = committed
        f.partial = partial
        f.marks = marks
        f.haltWhen = haltWhen
        f.quiet = quiet
        return f
    }

    override fun determinize(viewer: Team, seed: Long): GameSession = determinizeWith(
        viewer,
        seed,
        Determinizer.Options(),
    )

    /**
     * [determinize] with the AI's refinements ([Determinizer.Options]: public card memory, an opponent
     * model for unrevealed played cards, human teammates' facedown cards). Same no-leak guarantee.
     */
    fun determinizeWith(
        viewer: Team,
        seed: Long,
        options: Determinizer.Options,
        quiet: Boolean = false,
    ): EngineSession {
        val rng = Random(seed)
        val base = Determinizer.sample(data, checkpoint, viewer, rng, options)
        val f = EngineSession(data, setup, base, Random(seed xor 0x5DEECE66DL))
        f.quiet = quiet
        f.segment = ArrayList(segment)
        f.advance()
        return f
    }

    override fun canTakeBack(): Boolean {
        val humans = setup.seats.filter { it.controller == Controller.Human }.map { it.heroId }.toSet()
        return Chain.toList(history).any { it.seat in humans }
    }

    override fun undoToLastHumanDecision(): Boolean {
        val records = Chain.toList(history)
        val humans = setup.seats.filter { it.controller == Controller.Human }.map { it.heroId }.toSet()
        val index = records.indexOfLast { it.seat in humans }
        if (index < 0) return false
        val replay = replay(data, setup, initial, records.subList(0, index))
        checkpoint = replay.checkpoint
        segment = replay.segment
        trusted = replay.trusted
        display = replay.display
        pendingDecision = replay.pendingDecision
        history = replay.history
        committed = replay.committed
        partial = replay.partial
        marks = replay.marks
        eventsCache = null
        return true
    }

    companion object {
        private const val MAX_STEPS_WITHOUT_DECISION = 10_000

        /** [trusted] for a session whose pending question was not asked on its own checkpoint: trust nothing. */
        private const val NEVER = -1

        internal val JSON = Json {
            ignoreUnknownKeys = true
            allowStructuredMapKeys = true
        }

        internal fun replay(
            data: EngineData,
            setup: GameSetup,
            initial: GameState,
            answers: List<AnswerRecord>,
        ): EngineSession {
            val s = EngineSession(data, setup, initial).start()
            for (a in answers) {
                val r = s.answer(a.decisionId, a.choice)
                check(r is AnswerResult.Accepted) { "Saved answer ${a.decisionId} no longer fits: $r" }
            }
            return s
        }
    }
}
