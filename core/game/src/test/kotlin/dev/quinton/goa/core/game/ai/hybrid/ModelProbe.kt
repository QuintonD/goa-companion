package dev.quinton.goa.core.game.ai.hybrid

import dev.quinton.goa.core.game.AnswerResult
import dev.quinton.goa.core.game.Choice
import dev.quinton.goa.core.game.DecisionKind
import dev.quinton.goa.core.game.TestData
import dev.quinton.goa.core.game.ai.heuristic.NetLook
import dev.quinton.goa.core.game.ai.learned.Learned
import dev.quinton.goa.core.game.engine.EngineSession
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.exp
import kotlin.math.ln

/**
 * The opponent model offline (ladder climb, 2026-12-02): how well [BookPolicy.playWeights] predicts the card a strong
 * player really played. Replays recorded games (`Learned.GameRecord` lines) and, at every card play of a seat whose
 * team's spec starts with the target prefix, asks each model variant for its values over the hand and scores the card
 * played: mean log-likelihood at several softmax temperatures (with the search's 15% uniform share) and top-1 hits.
 *
 * `java -cp <test classpath> …ModelProbeKt <games.jsonl> <max games> <target prefix> <threads> <variant>...`;
 * a variant is `m<model>` with `+knob=value` book knobs, `nl=<nets>` giving the book the learned looks.
 */
internal object ModelProbe {
    val TAUS = doubleArrayOf(2.0, 4.0, 6.0, 8.0, 12.0, 16.0, 32.0)
    private const val UNIFORM = 0.15

    class Variant(val text: String) {
        private val parts = text.split("+")
        val model = parts[0].drop(1).toInt()
        val knobs: Map<String, Double> = parts.drop(1).associate {
            it.substringBefore("=") to it.substringAfter("=").toDouble()
        }

        fun policy(): BookPolicy =
            BookPolicy(1L, knobs - "nl", lookScore = NetLook.of(knobs["nl"]?.toInt() ?: 0))
    }

    class Tally(n: Int) {
        val ll = Array(n) { DoubleArray(TAUS.size) }
        val top = IntArray(n)
        val ms = DoubleArray(n)
        var count = 0
        var uniform = 0.0

        fun add(o: Tally) {
            uniform += o.uniform
            for (i in ll.indices) {
                for (t in TAUS.indices) ll[i][t] += o.ll[i][t]
                top[i] += o.top[i]
                ms[i] += o.ms[i]
            }
            count += o.count
        }
    }

    fun probs(v: DoubleArray, tau: Double): DoubleArray {
        val best = v.max()
        val e = DoubleArray(v.size) { exp((v[it] - best) / tau) }
        val sum = e.sum()
        return DoubleArray(v.size) { UNIFORM / v.size + (1 - UNIFORM) * e[it] / sum }
    }

    fun game(rec: Learned.GameRecord, prefix: String, variants: List<Variant>): Tally {
        val tally = Tally(variants.size)
        val policies = variants.map { it.policy() }
        val target = buildSet {
            if (rec.red.startsWith(prefix)) add("RED")
            if (rec.blue.startsWith(prefix)) add("BLUE")
        }
        val s = TestData.engine.newGame(rec.setup) as EngineSession
        for (a in rec.answers) {
            val d = s.pending ?: break
            if (d.kind == DecisionKind.PLAY_CARD && d.options.size > 1 && d.team.name in target && a is Choice.Card) {
                val pool = d.options.map { (it as Choice.Card).cardId }
                val actual = pool.indexOf(a.cardId)
                if (actual >= 0) {
                    tally.count++
                    tally.uniform -= ln(pool.size.toDouble())
                    for ((i, p) in policies.withIndex()) {
                        val t0 = System.nanoTime()
                        val v = p.modelValues(
                            s.engineData,
                            s.setup,
                            s.state,
                            d.seat,
                            pool,
                            variants[i].model,
                        ) { emptyMap() } ?: DoubleArray(pool.size)
                        tally.ms[i] += (System.nanoTime() - t0) / 1e6
                        for ((t, tau) in TAUS.withIndex()) tally.ll[i][t] += ln(probs(v, tau)[actual])
                        if (v.indices.maxBy { v[it] } == actual) tally.top[i]++
                    }
                }
            }
            if (s.answer(d.id, a) !is AnswerResult.Accepted) break
        }
        return tally
    }
}

fun main(args: Array<String>) {
    val games = Learned.readGames(listOf(File(args[0]))).take(args[1].toInt())
    val prefix = args[2]
    val threads = args[3].toInt()
    val variants = args.drop(4).map { ModelProbe.Variant(it) }
    TestData.engine.playableHeroes.size
    val pool = Executors.newFixedThreadPool(threads)
    val jobs = games.map { g -> Callable { ModelProbe.game(g, prefix, variants) } }
    val total = ModelProbe.Tally(variants.size)
    for (f in pool.invokeAll(jobs)) total.add(f.get())
    pool.shutdown()
    println(
        "PROBE ${args[0].substringAfterLast('/')} games ${games.size} target $prefix plays ${total.count}" +
            " uniform ll/play ${"%.3f".format(total.uniform / total.count)}",
    )
    println("taus " + ModelProbe.TAUS.joinToString(" ") { "%6.1f".format(it) })
    for ((i, v) in variants.withIndex()) {
        val n = total.count.toDouble()
        println(
            "%-36s ll/play ".format(v.text) + total.ll[i].joinToString(" ") { "%6.3f".format(it / n) } +
                "  top1 %.1f%%  ms %.1f".format(100.0 * total.top[i] / n, total.ms[i] / n),
        )
    }
}
