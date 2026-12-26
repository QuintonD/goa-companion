package dev.quinton.goa.core.game.ai.hybrid

import dev.quinton.goa.core.game.AnswerResult
import dev.quinton.goa.core.game.Choice
import dev.quinton.goa.core.game.Controller
import dev.quinton.goa.core.game.GameLength
import dev.quinton.goa.core.game.GameSetup
import dev.quinton.goa.core.game.RandomPlayer
import dev.quinton.goa.core.game.SeatSetup
import dev.quinton.goa.core.game.TestData
import dev.quinton.goa.core.game.ai.AiHarness
import dev.quinton.goa.core.game.ai.AiPlayers
import dev.quinton.goa.core.game.ai.heuristic.HeuristicAi
import dev.quinton.goa.core.game.engine.EngineSession
import dev.quinton.goa.core.game.engine.GameState
import dev.quinton.goa.core.model.match.Team
import java.lang.management.ManagementFactory
import kotlinx.serialization.json.Json

/**
 * The gate for a speed-up that must not change a single answer (ADR-086's bar), outside Gradle:
 * `java -cp <test classpath> …SameMovesBenchKt <engine|book|search> <first line-up> <line-ups>`. Run it on the
 * baseline and on the change: every `SAME` line must be equal, and the `CPU` line says what the change saved.
 *
 * - `engine`: random games over every hero (2v2 and 3v3, every map in turn); each line is a digest of every
 *   question as asked (options, their order, context), of the state after every tenth answer, and of the log.
 * - `book`: a game per line-up between the books of strengths 1 to 9 (the strength goes round with the line-up);
 *   a digest of every answer.
 * - `search`: every [EVERY]th question of a book game asked of strengths 10 and 11; a digest of every
 *   candidate's exact score bits and of the search's work.
 *
 * It plays the games it checks, so unlike the stored games of [DecisionSetTest] it cannot go stale when a
 * rules fix changes what a recorded answer meant. CPU time is the playing thread's own: the compiler's and the
 * collector's threads are not in it.
 */
object SameMovesBench {
    private const val EVERY = 29
    private const val SEED = 20_261_226L
    private const val PRIME = 1099511628211L

    private class Digest {
        var h = 1469598103934665603L
            private set

        fun add(s: String) {
            for (c in s) h = (h xor c.code.toLong()) * PRIME
        }

        fun add(v: Long) {
            h = (h xor v) * PRIME
        }

        override fun toString(): String = h.toULong().toString(16)
    }

    private fun newGame(i: Int, size: Int): EngineSession {
        val (red, blue) = AiHarness.mixedLineups(i + 1, SEED, size)[i]
        val maps = TestData.maps.filter { size == 3 || it.lanes.size == 1 }
        val seats = listOf(Team.RED to red, Team.BLUE to blue)
            .flatMap { (team, heroes) -> heroes.map { SeatSetup(it, team, Controller.Ai(9)) } }
        val setup = GameSetup(
            maps[i % maps.size].id,
            seats,
            length = GameLength.QUICK,
            tieBreaker = if (i % 2 == 0) Team.RED else Team.BLUE,
        )
        return TestData.engine.newGame(setup) as EngineSession
    }

    private fun play(s: EngineSession, d: Digest, choose: (EngineSession, Int) -> Choice) {
        var n = 0
        while (n < 20_000) {
            val q = s.pending ?: break
            val c = choose(s, n)
            d.add(c.toString())
            check(s.answer(q.id, c) is AnswerResult.Accepted)
            n++
        }
        d.add("${s.state.winner} ${s.state.round}")
        for (e in s.events) d.add(e.toString())
    }

    fun engine(i: Int): String {
        val d = Digest()
        val s = newGame(i, if (i % 3 == 2) 3 else 2)
        val random = RandomPlayer(SEED + i)
        val json = Json { allowStructuredMapKeys = true }
        play(s, d) { g, n ->
            d.add(g.pending.toString())
            if (n % 10 == 0) d.add(json.encodeToString(GameState.serializer(), g.state))
            random.choose(g.pending!!)
        }
        return d.toString()
    }

    private fun books(i: Int) = Team.entries.associateWith { HeuristicAi(1 + (i + it.ordinal) % 9, SEED + i) }

    fun book(i: Int): String {
        val d = Digest()
        val books = books(i)
        play(newGame(i, if (i % 4 == 3) 3 else 2), d) { g, _ ->
            val q = g.pending!!
            books.getValue(q.team).choose(g, q)
        }
        return d.toString()
    }

    fun search(i: Int): String {
        val d = Digest()
        val books = Team.entries.associateWith { HeuristicAi(7, SEED + i) }
        play(newGame(i, if (i % 4 == 3) 3 else 2), d) { g, n ->
            val q = g.pending!!
            if (n % EVERY == 0 && q.options.size > 1) {
                for (strength in 10..11) {
                    val ai = HybridAi(SEED + n, AiPlayers.knobsFor(strength))
                    ai.scored = { _, scores, _ ->
                        for ((c, v) in scores) {
                            d.add(c.toString())
                            d.add(v.toRawBits())
                        }
                    }
                    d.add(ai.choose(g.forkSession(), q).toString())
                    d.add(ai.work)
                }
            }
            books.getValue(q.team).choose(g, q)
        }
        return d.toString()
    }
}

fun main(args: Array<String>) {
    val first = args[1].toInt()
    val threads = ManagementFactory.getThreadMXBean()
    TestData.engine.playableHeroes.size
    var total = 0.0
    for (i in first until first + args[2].toInt()) {
        val t0 = threads.currentThreadCpuTime
        val digest = when (args[0]) {
            "engine" -> SameMovesBench.engine(i)
            "book" -> SameMovesBench.book(i)
            else -> SameMovesBench.search(i)
        }
        val s = (threads.currentThreadCpuTime - t0) / 1e9
        total += s
        println("SAME ${args[0]} $i $digest")
        System.err.println("  %.2f s".format(s))
    }
    println("CPU ${args[0]} %.1f s".format(total))
}
