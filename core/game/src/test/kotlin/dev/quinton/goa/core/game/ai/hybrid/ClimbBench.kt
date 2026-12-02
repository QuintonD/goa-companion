package dev.quinton.goa.core.game.ai.hybrid

import dev.quinton.goa.core.game.AiPlayer
import dev.quinton.goa.core.game.AnswerResult
import dev.quinton.goa.core.game.Controller
import dev.quinton.goa.core.game.DecisionKind
import dev.quinton.goa.core.game.GameLength
import dev.quinton.goa.core.game.GameSetup
import dev.quinton.goa.core.game.SeatSetup
import dev.quinton.goa.core.game.TestData
import dev.quinton.goa.core.game.ai.AiHarness
import dev.quinton.goa.core.game.ai.AiPlayers
import dev.quinton.goa.core.game.ai.LearnedNet
import dev.quinton.goa.core.game.ai.NetEvaluator
import dev.quinton.goa.core.game.ai.heuristic.HeuristicAi
import dev.quinton.goa.core.game.ai.heuristic.LookScore
import dev.quinton.goa.core.game.ai.learned.Learned
import dev.quinton.goa.core.game.ai.learned.Learned.answers
import dev.quinton.goa.core.game.engine.EngineData
import dev.quinton.goa.core.game.engine.EngineSession
import dev.quinton.goa.core.model.match.Team
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.sqrt

/**
 * The hill climb's bench (2026-12-01): whole games of one candidate against one yardstick, outside Gradle
 * (`java -cp <test classpath> …ClimbBenchKt <candidate> <opponent> <first line-up> <line-ups> <threads> [size]`).
 *
 * A player is `s11`, `s10`, `h9` or `o10` (the old search), with `+name=value` knobs over the shipped ones for
 * `s10`/`s11`. Each line-up is played twice, the candidate on each side, same coin. A candidate of strength 11
 * facing a lower strength is asked for its cards last ([GameSetup.allSeeingLast]). Deterministic unless a spec
 * sets `ms`. Prints one line per game (so two runs can be paired by line) and the totals.
 */
object ClimbBench {
    class Spec(val text: String) {
        private val parts = text.split("+")
        val name = parts[0]
        val knobs: Map<String, Double> = parts.drop(1).associate {
            it.substringBefore("=") to it.substringAfter("=").toDouble()
        }

        val strength: Int get() = name.drop(1).toInt()

        fun player(seed: Long): AiPlayer = when (name[0]) {
            's' -> HybridAi(
                seed,
                AiPlayers.knobsFor(strength) + (knobs - "set"),
                budgetMs = knobs["ms"]?.toLong(),
            ).also { ai ->
                knobs["set"]?.let { k -> ai.leafOverride = { data -> NetEvaluator(data, netsOf(k.toInt())) } }
            }

            // The book with the learned leaf in its rest-of-turn looks (`n10+nl=1`).
            'n' -> HeuristicAi(
                strength,
                seed,
                tune = mapOf("temp" to 0.0, "mix" to 0.0) + knobs,
                profileEdit = { it.copy(lookScore = score(netsOf(knobs["set"]?.toInt() ?: 0))) },
            )

            'h' -> HeuristicAi(strength, seed, tune = knobs)

            'o' -> AiPlayers.searchDeterministic(strength, seed)

            else -> error("player $text")
        }
    }

    /** `CLIMB_SETS=cur1,cur2|g1,g2,g3`: the net sets that `set=<index>` names; index 0 without it is NET6. */
    private val SETS: List<List<LearnedNet>> by lazy {
        System.getenv("CLIMB_SETS")?.split("|")?.map { l -> l.split(",").map { Learned.net(it) } }
            ?: listOf(LearnedNet.ENSEMBLE_6)
    }

    private fun netsOf(i: Int): List<LearnedNet> = SETS[i]

    private fun score(nets: List<LearnedNet>): LookScore {
        var cache: Pair<EngineData, NetEvaluator>? = null
        return LookScore { data, state, team ->
            val e = cache?.takeIf { it.first === data }?.second
                ?: NetEvaluator(data, nets).also { cache = data to it }
            e.evaluate(state, team)
        }
    }

    class Game(
        val won: Boolean,
        val line: String,
        val ms: DoubleArray,
        val ans: DoubleArray,
        val fallbacks: Map<String, Long>,
    )

    @Suppress("LongParameterList")
    fun play(
        a: Spec,
        b: Spec,
        label: String,
        red: List<String>,
        blue: List<String>,
        side: Team,
        coin: Team,
        map: String,
    ): Game {
        fun spec(t: Team) = if (t == side) a else b
        val players = Team.entries.associateWith { spec(it).player(SEED + label.hashCode()) }
        val setup = GameSetup(
            map,
            red.map { SeatSetup(it, Team.RED, Controller.Ai(spec(Team.RED).strength)) } +
                blue.map { SeatSetup(it, Team.BLUE, Controller.Ai(spec(Team.BLUE).strength)) },
            length = GameLength.QUICK,
            tieBreaker = coin,
        )
        val s = TestData.engine.newGame(setup) as EngineSession
        val card = ArrayList<Double>()
        val all = ArrayList<Double>()
        var theirs = 0.0
        var hash = 0L
        var n = 0
        // Diagnostics: what our last card play of a turn expected the turn's end to be worth, and what it was.
        val net = NetEvaluator(s.engineData, LearnedNet.ENSEMBLE_6)
        var expected = Double.NaN
        var atTurn = -1
        var startV = Double.NaN
        val diag = StringBuilder()
        (players.getValue(side) as? HybridAi)?.scored = { q, m, _ ->
            if (q.kind == DecisionKind.PLAY_CARD) expected = m.values.max()
        }
        while (n++ < 8000) {
            val d = s.pending ?: break
            val ti = HybridAi.turnIndex(s.state)
            if (ti != atTurn) {
                val v = net.chance(s.state, side)
                if (atTurn >= 0) {
                    diag.append(" %d.%d:%.2f>%.2f>%.2f".format(atTurn / 8, atTurn % 8, startV, expected, v))
                }
                atTurn = ti
                startV = v
                expected = Double.NaN
            }
            val t0 = System.nanoTime()
            val c = players.getValue(d.team).choose(s, d)
            val ms = (System.nanoTime() - t0) / 1e6
            if (d.options.size > 1) {
                val key = (if (d.team == side) "our " else "their ") + d.kind
                synchronized(KINDS) {
                    val row = KINDS.getOrPut(key) { DoubleArray(2) }
                    row[0] += 1.0
                    row[1] += ms
                }
            }
            if (d.team == side) {
                if (d.options.size > 1) all += ms
                if (d.kind == DecisionKind.PLAY_CARD && d.options.size > 1) card += ms
            } else {
                theirs += ms
            }
            hash = hash * 31 + c.toString().hashCode()
            check(s.answer(d.id, c) is AnswerResult.Accepted)
        }
        val won = s.state.winner == side
        // `CLIMB_OUT=<games.jsonl>`: the game as a training record (its `game` is the line-up × 2, + 1 on Blue's side).
        System.getenv("CLIMB_OUT")?.let { out ->
            val id = label.toInt() * 2 + side.ordinal
            val rec = Learned.GameRecord(
                id, red.size, label.toInt(), 77L, spec(Team.RED).text, spec(Team.BLUE).text, s.state.winner?.name,
                s.state.round, s.state.winReason?.name ?: "UNFINISHED", setup, s.answers(),
            )
            val line = Learned.JSON.encodeToString(Learned.GameRecord.serializer(), rec)
            synchronized(KINDS) { java.io.File(out).appendText(line + "\n") }
        }
        val fb = (players.getValue(side) as? HybridAi)?.fallbacks.orEmpty()
        val line = "GAME $label ${side.name[0]} ${red.joinToString(",")} v ${blue.joinToString(",")} " +
            "${if (won) "W" else "L"} rounds=${s.state.round} ourS=${"%.1f".format(all.sum() / 1000)} " +
            "theirS=${"%.1f".format(
                theirs / 1000,
            )} ${s.state.winReason} life=${s.state.lifeCounters} DIAG$diag #${(hash ushr 24).toString(16)}"
        return Game(won, line, card.toDoubleArray(), all.toDoubleArray(), fb)
    }

    fun wilson(w: Int, n: Int): Pair<Double, Double> {
        val z = 1.96
        val p = w.toDouble() / n
        val d = 1 + z * z / n
        val m = p + z * z / (2 * n)
        val r = z * sqrt(p * (1 - p) / n + z * z / (4.0 * n * n))
        return (m - r) / d * 100 to (m + r) / d * 100
    }

    /** Per side and question: how many, and their total ms. */
    val KINDS = java.util.TreeMap<String, DoubleArray>()

    private const val SEED = 0xC11B_2026L
}

fun main(args: Array<String>) {
    val a = ClimbBench.Spec(args[0])
    val b = ClimbBench.Spec(args[1])
    val first = args[2].toInt()
    val count = args[3].toInt()
    val threads = args[4].toInt()
    val size = args.getOrNull(5)?.toInt() ?: 2
    val lineups = AiHarness.mixedLineups(first + count, seed = 20_261_201L, size = size).drop(first)
    val jobs = ArrayList<Callable<ClimbBench.Game>>()
    for ((i, l) in lineups.withIndex()) {
        for (side in Team.entries) {
            val coin = if ((first + i) % 2 == 0) Team.RED else Team.BLUE
            jobs += Callable {
                val g = ClimbBench.play(a, b, "${first + i}", l.first, l.second, side, coin, TestData.FOREST)
                println(g.line)
                g
            }
        }
    }
    TestData.engine.playableHeroes.size
    val pool = Executors.newFixedThreadPool(threads)
    val t0 = System.nanoTime()
    val games = pool.invokeAll(jobs).map { it.get() }
    pool.shutdown()
    val w = games.count { it.won }
    val (lo, hi) = ClimbBench.wilson(w, games.size)
    fun p(v: DoubleArray, q: Double): Double = if (v.isEmpty()) 0.0 else v.sorted()[((v.size - 1) * q).toInt()]
    val card = games.flatMap { it.ms.toList() }.toDoubleArray()
    val all = games.flatMap { it.ans.toList() }.toDoubleArray()
    for ((k, v) in ClimbBench.KINDS) {
        println("KIND %-24s n %6.0f mean %7.1f ms total %7.1f s".format(k, v[0], v[1] / v[0], v[1] / 1000))
    }
    val fb = LinkedHashMap<String, Long>()
    for (g in games) for ((k, v) in g.fallbacks) fb[k] = (fb[k] ?: 0) + v
    println(
        "TOTAL ${a.text} v ${b.text} [$first+$count ${size}v$size]: $w/${games.size} = " +
            "%.1f%% [%.1f-%.1f]".format(100.0 * w / games.size, lo, hi) +
            " card ms mean %.0f p95 %.0f max %.0f;".format(card.average(), p(card, 0.95), p(card, 1.0)) +
            " all mean %.0f p95 %.0f max %.0f;".format(all.average(), p(all, 0.95), p(all, 1.0)) +
            " s/game %.1f; fallbacks $fb; wall %.0fs".format(
                games.sumOf { it.ans.sum() } / 1000 / games.size,
                (System.nanoTime() - t0) / 1e9,
            ),
    )
}
