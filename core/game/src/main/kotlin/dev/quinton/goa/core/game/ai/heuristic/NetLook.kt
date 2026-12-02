package dev.quinton.goa.core.game.ai.heuristic

import dev.quinton.goa.core.game.ai.LearnedNet
import dev.quinton.goa.core.game.ai.NetEvaluator
import dev.quinton.goa.core.game.engine.EngineData
import dev.quinton.goa.core.game.engine.GameState
import dev.quinton.goa.core.model.match.Team

/**
 * A position's value for one team on [HEval]'s coin scale, from the learned leaf instead of the hand-written terms
 * (ADR-089: the book that scores its looks this way beats the HEval book 64.5%). [HeuristicProfile.lookScore].
 */
fun interface LookScore {
    fun score(data: EngineData, state: GameState, team: Team): Double
}

/** The learned leaf as a [LookScore]: the first [nets] nets of NET6 averaged, one evaluator per engine data. */
internal object NetLook {
    fun of(nets: Int): LookScore? {
        if (nets <= 0) return null
        val chosen = LearnedNet.ENSEMBLE_6.take(nets)
        // One evaluator for the engine data in use (a game's); a race only builds a second, equal one.
        var cache: Pair<EngineData, NetEvaluator>? = null
        return LookScore { data, state, team ->
            val e = cache?.takeIf { it.first === data }?.second
                ?: NetEvaluator(data, chosen).also { cache = data to it }
            e.evaluate(state, team)
        }
    }

    /**
     * [heval] mixed with the learned value of [state]: weight [w] (a knob, 0 off) on the net, the rest on [heval].
     * [heval] alone when the profile has no [HeuristicProfile.lookScore].
     */
    inline fun mix(ctx: HContext, w: Double, state: () -> GameState, heval: () -> Double): Double {
        val net = ctx.profile.lookScore
        if (net == null || w <= 0.0) return heval()
        val n = net.score(ctx.session.engineData, state(), ctx.team)
        return if (w >= 1.0) n else w * n + (1.0 - w) * heval()
    }
}
