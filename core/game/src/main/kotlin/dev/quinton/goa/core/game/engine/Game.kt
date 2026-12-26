package dev.quinton.goa.core.game.engine

import dev.quinton.goa.core.domain.board.BoardGeometry
import dev.quinton.goa.core.domain.board.zoneName
import dev.quinton.goa.core.game.Choice
import dev.quinton.goa.core.game.Decision
import dev.quinton.goa.core.game.DecisionContext
import dev.quinton.goa.core.game.DecisionKind
import dev.quinton.goa.core.game.GameEvent
import dev.quinton.goa.core.game.effects.Behavior
import dev.quinton.goa.core.game.effects.Src
import dev.quinton.goa.core.game.effects.SrcKind
import dev.quinton.goa.core.model.board.Hex
import dev.quinton.goa.core.model.board.MinionType
import dev.quinton.goa.core.model.catalog.Card
import dev.quinton.goa.core.model.match.Team
import kotlin.random.Random

/**
 * Control flow of a run (ENGINE.md "Re-execution"). Stack traces are off on the JVM: these are
 * not errors (src/jvmMain, ADR-043).
 */
expect open class ControlSignal(message: String? = null) : RuntimeException

/** A decision has no answer yet: the run stops here and the decision is pending. */
class Suspend(val decision: Decision) : ControlSignal()

/** A win condition was met (p.8, p.13); the game ended mid-step. */
class GameEnded : ControlSignal()

/**
 * A mandatory step of the card text cannot be done (p.10 "Mandatory and Optional Steps": "stop
 * performing the action at that step, and skip any remaining steps").
 */
class Fizzle(
    reason: String,
    /** Where the reason comes from when it is not p.10 / the FAQ (a ruling: "designer, BGG 3491113"). */
    val source: String? = null,
) : ControlSignal(reason)

/** Probe runs (is a Primary action possible at all?) stop at the first question. */
internal class ProbeHit : ControlSignal()

internal enum class RunMode { NORMAL, PROBE }

/**
 * One run of the rules over [state] (ENGINE.md). Card scripts and the flow call its primitives;
 * decisions come from [answers] in order, and the first one without an answer suspends the run.
 * Extension functions in this package add the rules by topic (Board, Cards, Combat, Units, Flow).
 */
class Game internal constructor(
    val data: EngineData,
    val state: GameState,
    private val answers: List<Choice>,
    internal val mode: RunMode = RunMode.NORMAL,
    /** In a determinized copy, answers that are no longer options are replaced by a sampled one. */
    private val lenient: Random? = null,
    /**
     * False in the AI's search copies: a question's explanations for the player (the reasons an
     * action is unavailable, what the Primary will do, ADR-041) are left out; options are the same.
     */
    internal val explain: Boolean = true,
    /**
     * The first [trusted] [answers] are known to be options where they are replayed (each was accepted on
     * this run's start state, with the same answers before it, and runs are deterministic): [askAlways]
     * replays them without building the options, as it does without [lenient]. The session keeps the count.
     */
    private val trusted: Int = 0,
) {
    val geo: BoardGeometry = data.geometry(state.mapId)

    /** Events of this run, oldest first. */
    val events: MutableList<GameEvent> = ArrayList()

    /** Decisions asked (and answered) in this run. */
    var asked: Int = 0
        private set

    /** The heroes performing actions now, innermost last (an attack's defender is pushed on top). */
    internal val actors: ArrayList<String> = ArrayList()

    /** The hero performing the innermost action, if any. */
    val actor: String? get() = actors.lastOrNull()

    /** The actions being performed, innermost last (an Ultimate's hook may ask what is being done). */
    internal val actions: ArrayList<ActionScope> = ArrayList()

    /** The innermost action being performed (its card, type, targets so far), if any. */
    fun currentAction(): ActionScope? = actions.lastOrNull()

    // ---- what a probe saw (the action panel's preview, [primaryCheck]) ----------------------

    /** PROBE: the hero whose action is probed; any other hero's hand or deck is hidden from it (p.4). */
    internal var probeFor: String? = null

    /** PROBE: the run read hidden cards ([readsHiddenOf]): what it did after that can't be told. */
    internal var readHidden: Boolean = false
        private set

    /** PROBE: the first unit or token [probeFor] had to choose with one option only, before anything hidden. */
    internal var forcedTarget: String? = null
        private set

    /** PROBE: why the action does nothing, in the script's words ([ActionScope.nothing]). */
    internal var nothingReason: String? = null

    /** A script reads [heroId]'s hand or deck: hidden information (p.4) unless [heroId] is the probed hero. */
    internal fun readsHiddenOf(heroId: String) {
        if (mode == RunMode.PROBE && heroId != probeFor) readHidden = true
    }

    private fun forced(seat: String, kind: DecisionKind, choice: Choice) {
        if (forcedTarget != null || readHidden || seat != probeFor || kind != DecisionKind.CHOOSE_UNIT) return
        forcedTarget = when (choice) {
            is Choice.Unit -> choice.unitId
            is Choice.Token -> choice.tokenId
            else -> null
        }
    }

    /**
     * Run [block] as an action of [heroId] (effects "while an enemy hero is performing an action" see
     * it as the actor): e.g. Whisper's "that hero performs a movement action on the card they defended with".
     */
    fun <T> asActor(heroId: String, block: () -> T): T {
        actors += heroId
        try {
            return block()
        } finally {
            actors.removeAt(actors.lastIndex)
        }
    }

    // ---- decisions ---------------------------------------------------------------------------

    /**
     * Ask [seat]'s controller. With [auto] and a single option, the answer is that option and no
     * decision is asked (nothing to decide). [options] must be non-empty and stable for the same
     * state (sorted canonically) so re-runs ask the same question.
     */
    @Suppress("LongParameterList")
    fun ask(
        seat: String,
        kind: DecisionKind,
        prompt: String,
        options: List<Choice>,
        sourceCardId: String? = null,
        context: DecisionContext = DecisionContext(),
        auto: Boolean = true,
        teamDecision: Boolean = false,
    ): Choice {
        check(options.isNotEmpty()) { "Decision without options: $prompt" }
        if (auto && options.size == 1) {
            if (mode == RunMode.PROBE) forced(seat, kind, options.single())
            return options.single()
        }
        if (mode == RunMode.PROBE) throw ProbeHit()
        val asker = controllerOf(seat)
        val index = asked
        if (index < answers.size) {
            asked++
            val given = answers[index]
            if (lenient != null && given !in options) return options[lenient.nextInt(options.size)]
            return given
        }
        val team = teamOf(asker) ?: Team.RED
        // An effect that hands the seat's choices to someone else (Hanu's Ultimate) makes it that hero's own.
        val forTeam = teamDecision && asker == seat
        val id = state.decisions + index
        throw Suspend(Decision(id, asker, team, kind, prompt, sourceCardId, options, context, forTeam))
    }

    /** The hero who makes [seat]'s choices now: itself, unless an effect says otherwise (Hanu's Ultimate). */
    fun controllerOf(seat: String): String {
        if (state.hero(seat) == null) return seat
        for ((b, s) in sources()) b.controls(this, s, seat)?.let { return it }
        return seat
    }

    /**
     * [ask] for a question that is always asked (never answered automatically), whose options and
     * context are costly (probes, defense previews): they are computed only when the question is
     * really pending, not when a re-run replays its known answer. Probe runs stop here.
     */
    @Suppress("LongParameterList")
    fun askAlways(
        seat: String,
        kind: DecisionKind,
        prompt: String,
        sourceCardId: String? = null,
        context: () -> DecisionContext = { DecisionContext() },
        options: () -> List<Choice>,
    ): Choice {
        if (mode == RunMode.PROBE) throw ProbeHit()
        val index = asked
        if (index < answers.size && (lenient == null || index < trusted)) {
            asked++
            return answers[index]
        }
        return ask(seat, kind, prompt, options(), sourceCardId, context(), auto = false)
    }

    fun emit(event: GameEvent) {
        if (mode == RunMode.PROBE) return
        events += event
    }

    fun note(text: String) = emit(GameEvent.Note(text))

    /** Stop the current action: a mandatory step can't be done (p.10). */
    fun fizzle(reason: String, source: String? = null): Nothing = throw Fizzle(reason, source)

    // ---- lookups -----------------------------------------------------------------------------

    fun card(cardId: String): Card = data.card(cardId)

    fun hero(id: String): HeroState = state.hero(id) ?: error("No hero $id")

    fun heroOrNull(id: String): HeroState? = state.hero(id)

    fun heroName(id: String): String = data.heroName(id)

    /** The Zone [hex] is in, for event text: "the Red Throne Zone", "Lane Zone 2". */
    fun spaceName(hex: Hex): String {
        val name = data.maps[state.mapId]?.zoneName(geo.zoneOf(hex)) ?: return "a space"
        return if (name.endsWith("Throne Zone")) "the $name" else name
    }

    /** Readable name of any unit, token or hero for event text. */
    fun name(id: String): String {
        state.hero(id)?.let { return heroName(it.id) }
        state.minion(id)?.let { return "${teamName(it.team)} ${minionName(it.type)} minion" }
        state.piece(id)?.let { piece ->
            piece.heroBody?.let { return heroName(it) }
            // A facedown token's kind is hidden from the other team (p.4), and the log is everyone's.
            return if (piece.faceDown) "A facedown token" else piece.label
        }
        return id
    }

    fun cardName(cardId: String): String = data.cardOrNull(cardId)?.name ?: cardId

    /** The hero whose body this unit is (a hero, or a piece that is "the same hero", e.g. Razzle's doubles). */
    fun heroBodyOf(id: String): String? = state.hero(id)?.id ?: state.piece(id)?.heroBody

    fun isHero(id: String): Boolean = heroBodyOf(id) != null

    fun isMinion(id: String): Boolean = state.minion(id) != null

    fun isToken(id: String): Boolean = state.piece(id)?.token == true

    /** A unit: a hero, a minion, or a piece that is one (p.19 "Unit": "heroes and minions"). */
    fun isUnit(id: String): Boolean = isHero(id) || isMinion(id) || state.piece(id)?.unit == true

    fun teamOf(id: String): Team? =
        state.hero(id)?.team ?: state.minion(id)?.team ?: state.piece(id)?.let { p ->
            p.team ?: p.heroBody?.let { state.hero(it)?.team }
        }

    fun posOf(id: String): Hex? = state.hero(id)?.at ?: state.minion(id)?.at ?: state.piece(id)?.at

    /** Spaces between two spaces, obstacles included (p.17 "Farther", p.18 "Nearest"). */
    fun distance(a: Hex, b: Hex): Int = dev.quinton.goa.core.domain.board.HexGrid.distance(a, b)

    /** p.17 "Friendly": "another unit on your team. It never includes you." */
    fun isFriendly(a: String, b: String): Boolean {
        if (a == b) return false
        val bodyA = heroBodyOf(a)
        if (bodyA != null && bodyA == heroBodyOf(b)) return false
        val ta = teamOf(a) ?: return false
        return ta == teamOf(b)
    }

    fun isEnemy(a: String, b: String): Boolean {
        val ta = teamOf(a) ?: return false
        val tb = teamOf(b) ?: return false
        return ta != tb
    }

    fun teamHeroes(team: Team): List<HeroState> = state.heroes.filter { it.team == team }

    /** The first hero of [team] in seat order: the seat that answers team decisions. */
    fun teamSeat(team: Team): String = state.heroes.first { it.team == team }.id

    // ---- occupancy ---------------------------------------------------------------------------

    /** What stands on each hex, by its number on the board ([BoardGeometry.number]). */
    private var occupancyCache: Array<String?>? = null

    /** What stands on hexes that are no part of the board (none in a legal position); mostly null. */
    private var offBoard: HashMap<Hex, String>? = null
    private var sourcesCache: List<Pair<Behavior, Src>>? = null

    /** Call after any change of a position, piece, effect, marker or Ultimate (primitives do). */
    fun touch() {
        occupancyCache = null
        sourcesCache = null
        state.stamp++
    }

    /** What occupies each space: hero ids, minion ids, piece ids (p.18: one obstacle per space). */
    fun occupancy(): Array<String?> {
        occupancyCache?.let { return it }
        val map = arrayOfNulls<String>(geo.size)
        offBoard = null
        fun put(hex: Hex, id: String) {
            val i = geo.number(hex)
            val was = if (i == BoardGeometry.OFF_BOARD) {
                (offBoard ?: HashMap<Hex, String>().also { offBoard = it }).put(hex, id)
            } else {
                map[i].also { map[i] = id }
            }
            check(was == null) { "Two obstacles in $hex" }
        }
        for (h in state.heroes) h.at?.let { put(it, h.id) }
        for (m in state.minions) m.at?.let { put(it, m.id) }
        for (p in state.pieces) p.at?.let { put(it, p.id) }
        occupancyCache = map
        return map
    }

    fun occupant(hex: Hex): String? {
        val map = occupancy()
        val i = geo.number(hex)
        return if (i == BoardGeometry.OFF_BOARD) offBoard?.get(hex) else map[i]
    }

    // ---- behaviours in force -----------------------------------------------------------------

    /** Every behaviour in force with its source, in a stable order (coin team first, then seat). */
    fun sources(): List<Pair<Behavior, Src>> {
        sourcesCache?.let { return it }
        val reg = data.registry
        val out = ArrayList<Pair<Behavior, Src>>()
        for (h in orderedHeroes()) {
            reg.heroRule(h.id)?.let { out += it to Src(SrcKind.HERO, h.id, h.id) }
            if (h.at != null || hasBodyOnBoard(h.id)) {
                for (c in h.cards) {
                    if (c.zone == Zone.ULTIMATE) {
                        reg.behavior(c.id)?.let { out += it to Src(SrcKind.ULTIMATE, c.id, h.id, cardId = c.id) }
                    }
                }
            }
            for (e in state.effects) {
                if (e.owner == h.id && inForce(e)) {
                    reg.behavior(e.key ?: e.cardId)?.let {
                        out += it to Src(SrcKind.EFFECT, e.key ?: e.cardId, e.owner, cardId = e.cardId, effect = e)
                    }
                }
            }
            for (m in h.markers) {
                reg.behavior(m.kind)?.let {
                    out += it to Src(SrcKind.MARKER, m.kind, m.from, marker = m, holder = h.id)
                }
            }
        }
        for (p in state.pieces) {
            if (p.at == null) continue
            reg.behavior(p.kind)?.let { out += it to Src(SrcKind.PIECE, p.kind, p.owner, piece = p) }
        }
        sourcesCache = out
        return out
    }

    private fun hasBodyOnBoard(heroId: String): Boolean = state.pieces.any { it.heroBody == heroId && it.at != null }

    /** Heroes ordered for simultaneous effects (p.17): the team on the coin first, then seat order. */
    fun orderedHeroes(): List<HeroState> =
        state.heroes.filter { it.team == state.tieBreaker } + state.heroes.filter { it.team != state.tieBreaker }

    /** p.17–19: is this Active effect in force right now? */
    fun inForce(e: ActiveEffect): Boolean {
        if (e.spent) return false
        return when (e.timing) {
            Timing.THIS_TURN -> e.round == state.round && e.turn == state.turn
            Timing.THIS_ROUND -> e.round == state.round
            Timing.NEXT_TURN -> e.round == state.round && state.turn == e.turn + 1
            Timing.UNTIL_CANCELLED -> true
            Timing.NEXT_TURN_AFTER_PLAYING, Timing.END_OF_TURN, Timing.END_OF_ROUND -> false
        }
    }

    // ---- small helpers -----------------------------------------------------------------------

    internal fun stamp(): Long = ++state.stamp

    companion object {
        fun teamName(team: Team): String = if (team == Team.RED) "Red" else "Blue"

        fun minionName(type: MinionType): String = when (type) {
            MinionType.MELEE -> "melee"
            MinionType.RANGED -> "ranged"
            MinionType.HEAVY -> "heavy"
        }
    }
}
