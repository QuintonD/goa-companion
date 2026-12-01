package dev.quinton.goa.core.game.ai.hybrid

import dev.quinton.goa.core.game.DecisionKind

/**
 * How far a hybrid playout runs (REVIEW-2-search.md). Every horizon also stops at the end of the game.
 */
enum class HybridHorizon(
    /** Turn ends a playout runs through (0: it stops on something else). */
    val turns: Int,
) {
    /** The card's (or the current) action only. */
    ACTION(0),

    /** The end of this turn (after turn 4: through the end of the round). */
    TURN(1),

    /** The end of the next turn. */
    TWO_TURNS(2),

    /** The end of this round: the new round's first card play is the leaf. */
    ROUND(0),

    /** The end of this round and the next round's first turn. */
    ROUND_PLUS(0),
    ;

    /** A playout to this horizon from a position is the same from any start in its turn (the memo). */
    val memoable: Boolean get() = turns > 0

    companion object {
        fun of(code: Int): HybridHorizon = entries[code.coerceIn(0, entries.lastIndex)]
    }
}

/** What scores a playout's end. */
enum class HybridLeaf {
    /** The heuristic book's own position value ([dev.quinton.goa.core.game.ai.heuristic.HEval]). */
    HEVAL,

    /** The old search's hand evaluation with the net's knobs ([dev.quinton.goa.core.game.ai.Evaluator]). */
    OLD,

    /** The old strength 10's learned ensemble ([dev.quinton.goa.core.game.ai.NetEvaluator]). */
    NET,

    /** [NET]'s three nets and three fine-tuned on the book's and the search's games, averaged (Track E, `leaf=3`). */
    NET6,
    ;

    companion object {
        fun of(code: Int): HybridLeaf = entries[code.coerceIn(0, entries.lastIndex)]
    }
}

/** Which version of the book answers inside a playout ([BookPolicy]). */
enum class PolicyMode {
    /** Static scores; one-ply looks only where the text is opaque (a bullet, a token). Card plays static. */
    STATIC,

    /** The book as h10 plays it: card plays through [dev.quinton.goa.core.game.ai.heuristic.CardSim], looks. */
    FULL,
    ;

    companion object {
        fun of(code: Int): PolicyMode = entries[code.coerceIn(0, entries.lastIndex)]
    }
}

/**
 * The hybrid search's knobs (strength 10's are `AiPlayers.SEARCH_10`). A tournament spec
 * `x10+K=8+hz=1+leaf=0` sets them by name ([fromKnobs]); every other `name=value` is passed to the
 * book as a [dev.quinton.goa.core.game.ai.heuristic.HeuristicProfile.tune] knob.
 */
data class HybridConfig(
    /** Determinizations per card play. */
    val samples: Int = 8,
    /** Determinizations per other searched decision. */
    val otherSamples: Int = 4,
    /** Candidates for a non-card decision: the book's best this many by static score, plus its own answer. */
    val top: Int = 4,
    val horizon: HybridHorizon = HybridHorizon.TURN,
    val otherHorizon: HybridHorizon = HybridHorizon.TURN,
    val leaf: HybridLeaf = HybridLeaf.HEVAL,
    /** Our own team's playout policy. */
    val ownPolicy: PolicyMode = PolicyMode.STATIC,
    /** The enemy team's playout policy (the opponent model inside a playout). */
    val enemyPolicy: PolicyMode = PolicyMode.STATIC,
    /** 1: card plays only (every other answer is h10's); 2: card plays and the hero's own action choices; 3: all. */
    val scope: Int = 1,
    /** The unrevealed enemy card: 0 uniform, 1 softmax of the book's static card scores, 2 of its card looks. */
    val model: Int = 1,
    /** Softmax temperature of the opponent model, coin-equivalents. */
    val tau: Double = 2.0,
    /** Weight of the book's own card value in the final card-play value (0 = search only). */
    val prior: Double = 0.0,
    /** mean − risk · sd over the samples. */
    val risk: Double = 0.0,
    /** Safety cap on one playout's answers. */
    val maxSteps: Int = 600,
    /** Samples that deal the same position are played once, with their weight (same answers, less work). */
    val dedupe: Boolean = true,
    /** The transposition memo: a playout's value is remembered for every position it passed, one real turn. */
    val memo: Boolean = false,
    /** The kill extension: 0 off, 1 a playout runs on through a next-turn team kill of either side, 2 ours only. */
    val kill: Int = 0,
    /** Card plays: cards the book's card look scores more than this below its best are not searched (0 off; 3 kept). */
    val prune: Double = 0.0,
    /** Card-play horizon on a given turn of the round (1–4), overriding [horizon]. */
    val playHorizonByTurn: Map<Int, HybridHorizon> = emptyMap(),
    /** The other decisions' horizon on a given turn, overriding [otherHorizon]. */
    val otherHorizonByTurn: Map<Int, HybridHorizon> = emptyMap(),
    /** Candidates for a space (movement end, push, placement), else [top]. */
    val topSpace: Int? = null,
    /** Candidates for a unit (attack target and other units), else [top]. */
    val topUnit: Int? = null,
    /**
     * Enemy replies at a card play: each sample is played this many times while an enemy still has to
     * choose its card, once with the book's own reply and the rest with the enemy's card drawn from the
     * opponent model ([replyModel], [replyTau]), so the search is not tuned to one deterministic reply.
     */
    val replies: Int = 1,
    /** The drawn replies' model: 1 the book's static card scores, 2 its card looks. */
    val replyModel: Int = 1,
    /** Softmax temperature of the drawn replies, coin-equivalents. */
    val replyTau: Double = 2.0,
    /**
     * The leaf averaged over the playout: the leaf at every turn end it passes and at its end, equally
     * weighted (a longer horizon judged by several positions, not the last one). Off for the memo.
     */
    val leafAverage: Boolean = false,
    /**
     * Robustness at card plays with several enemy replies ([replies]): a sample's value is
     * (1 − this) × its mean over the replies + this × its worst reply.
     */
    val worstReply: Double = 0.0,
    /**
     * The tree after the reveal (Wave 3 Track C): at a searched question that is not a card play, each
     * candidate is followed by a minimax over the rest of the turn this many choices deep (0 = off: one
     * book playout). A choice is a later question with more than one option, ours (max) or the enemy's
     * (min, [treeEnemy]); forced answers are free. Past the depth, or at a node the budget no longer
     * covers, the book plays out to the horizon and the leaf scores it.
     */
    val treeDepth: Int = 0,
    /**
     * The tree under a card play's candidates: after our card (and the column's enemy replies), a minimax
     * this many choices deep over the rest of the turn once the cards are revealed (0 = off: one playout).
     */
    val treeCard: Int = 0,
    /** Options per tree node: the book's own answer plus its best by static score, this many in all. */
    val treeWidth: Int = 3,
    /** Enemy nodes in the tree: 1 the enemy takes its worst-for-us option (minimax), 0 the book answers. */
    val treeEnemy: Int = 1,
    /** Tree nodes, ours or theirs, of these kinds only (empty = every kind). */
    val treeKinds: Set<DecisionKind> = emptySet(),
    /**
     * The last push (Wave 3 Track C2): while a lane has [lastWaves] or fewer Wave counters left (the next push
     * there may end the game), card plays look this far instead (null: as on any other turn), so the push
     * that decides the game is played, not judged by the leaf.
     */
    val lastWaveHorizon: HybridHorizon? = null,
    /** The same for the other searched questions (null: as on any other turn). */
    val lastWaveOtherHorizon: HybridHorizon? = null,
    /** Wave counters left on a lane that make it the last wave for [lastWaveHorizon]. */
    val lastWaves: Int = 1,
    /**
     * The last push at the round's end (Wave 4 Track P, `lpx`): on a lane with [lastWaves] or fewer Wave counters,
     * a playout (or the post-reveal tree) that would stop at the start of turn 4 plays turn 4 and the round end
     * instead: the Minion Battle and the push decide the game there (p.8), so they are played, not judged by the
     * leaf. Turn 4 searches already reach the round end; turns 1 and 2 are unchanged.
     */
    val lastPushExtension: Boolean = false,
    /**
     * At most this many columns (distinct samples × enemy replies) at a card play (0: no cap): past it the
     * replies per sample shrink (to one), then only the heaviest samples are played. Bounds the slowest
     * card plays (many distinct deals early in a round, six seats) and leaves the usual ones alone.
     */
    val columnCap: Int = 0,
    /**
     * Wave 4 Track F (review-3 V2 §2.4): the leaf is a win probability ([dev.quinton.goa.core.game.ai.LeafChance])
     * and the columns' mean is an expected chance to win; false: the leaf's coin scale, where a finished game's
     * ±1000 swamps the mean (the old behaviour, knob `lp=0`, for measurement only).
     */
    val chanceLeaf: Boolean = true,
    /**
     * Wave 4 Track F (review-3 V2 §1.3): a seat choosing its card in a playout, and the opponent model, see the
     * other team's facedown cards back in hand ([HiddenCards]); false: the old clairvoyant model (`hide=0`).
     */
    val hide: Boolean = true,
    /**
     * Wave 4 Track F (review-3 V2 §2.2–2.3): at a card play, every enemy whose card this turn we cannot see
     * (played facedown, or still to choose) is dealt from the opponent model ([model], [tau]) by enumeration:
     * each sample is played with the most likely joint deals, at most this many, until they cover [dealMass]
     * of the model, each weighted by its exact probability. The same model for every seat colour (enemies
     * before or after us in seat order), and no drawn replies: a seed changes nothing in it. 0: off (the
     * samples deal played cards at random, [replies] models the enemies still to play).
     */
    val deals: Int = 0,
    /** The share of the opponent model's joint probability the [deals] cover before they stop. */
    val dealMass: Double = 0.95,
    /**
     * Wave 4 Track F (review-3 V2 §6.2): a wall-clock budget per searched answer, ms (0: none). Past it the
     * search stops inside its playouts and answers with the columns every candidate finished (the book's own
     * answer when none did). Answers then depend on the device's speed; tests and tournaments leave it 0.
     */
    val budgetMs: Long = 0,
    /**
     * Wave 4 Track G: 1 plays a card as a matrix game ([CardEquilibrium], [CardEquilibriumSearch]): our cards
     * (the search's candidates) against the enemy's joint card plays (the search's own enumerated [deals],
     * merged over the samples), each cell the win chance the search found ([chanceLeaf]), solved exactly; a
     * pure saddle point is played as it is, else a card sampled from the equilibrium. Needs [deals] and
     * [chanceLeaf] (without them it does nothing). 0 (default): the search's best reply to the opponent model.
     */
    val equilibrium: Int = 0,
    /** Same-team initiative ties (ACT_FIRST) are searched too (`act`). */
    val actFirst: Boolean = false,
    /**
     * The team's cards together (`joint`): at a card play with a computer teammate still to choose, every card is
     * played with each of the teammates' best this many cards by static score, and is worth its best pairing.
     * 0: the book chooses for the teammates.
     */
    val joint: Int = 0,
    /** Candidates kept for [joint], the best by their first playouts (0: all). */
    val jointRows: Int = 0,
    /** The best rows of a card play searched again under a tree [stageDepth] deep (0 or 1: off). */
    val stageRows: Int = 0,
    val stageDepth: Int = 0,
    /** [treeEnemy] for the [stageRows] tree. */
    val stageEnemy: Int = 1,
    /** The playout book's rest-of-turn looks are scored by this many of the learned nets (0: [HEval]). */
    val netLook: Int = 0,
    /**
     * The best rows of a card play judged by the next turn too (`nt`, 0 or 1: off): from the end of this turn the
     * enemies' most likely next cards ([nextDeals] joint deals of the opponent model), our team's best joint answer
     * to each (each hero's best [nextWidth] cards by static score), played to the end of that turn. Within one round
     * and across a round's end alike. The row's value is (1 − [nextBlend]) of its own and [nextBlend] of this.
     */
    val nextRows: Int = 0,
    val nextDeals: Int = 2,
    val nextWidth: Int = 3,
    val nextBlend: Double = 1.0,
    /** The post-reveal tree's root window (`rw`): same answers, less work; off only for exact scores of every row. */
    val rootWindow: Boolean = true,
    /** Enemy nodes of the tree: the share given to the book's answer, the rest to the worst for us (0: minimax). */
    val treeMix: Double = 0.0,
) {
    /** How many of the book's best by static score are searched at [kind] (beside its own answer). */
    fun topFor(kind: DecisionKind): Int = when (kind) {
        DecisionKind.CHOOSE_SPACE -> topSpace ?: top
        DecisionKind.CHOOSE_UNIT -> topUnit ?: top
        else -> top
    }

    companion object {
        private val DEFENSE_KINDS = setOf(DecisionKind.DEFEND, DecisionKind.CHOOSE_CARD)

        /**
         * `tk` as bits: 1 spaces (moves, pushes, placements), 2 units (targets), 4 defenses and discards
         * (the card a hero gives up), 8 actions; 0 every kind.
         */
        fun treeKindsOf(bits: Int): Set<DecisionKind> {
            if (bits == 0) return emptySet()
            val out = HashSet<DecisionKind>()
            if (bits and 1 != 0) out += DecisionKind.CHOOSE_SPACE
            if (bits and 2 != 0) out += DecisionKind.CHOOSE_UNIT
            if (bits and 4 != 0) out += DEFENSE_KINDS
            if (bits and 8 != 0) out += DecisionKind.CHOOSE_ACTION
            return out
        }

        /** Knob names [fromKnobs] reads; the rest go to the book. */
        val NAMES: Set<String> = setOf(
            "K", "Ko", "top", "hz", "hzo", "leaf", "pol", "polE", "scope", "model", "tau", "prior", "risk",
            "dd", "tt", "kill", "prune", "hz1", "hz2", "hz3", "hz4", "hzo1", "hzo2", "hzo3", "hzo4", "topS", "topU",
            "rep", "repM", "repT", "lavg", "mm",
            "td", "tw", "te", "tk", "tc", "lw", "lwo", "lwn", "lpx", "cap", "lp", "hide", "deal", "dealP", "ms", "eq",
            "act", "joint", "jr", "st", "std", "ste", "nl", "nt", "ntd", "ntw", "ntb", "rw", "tm",
        )

        private fun byTurn(k: Map<String, Double>, prefix: String): Map<Int, HybridHorizon> =
            (1..4).mapNotNull { t -> k["$prefix$t"]?.let { t to HybridHorizon.of(it.toInt()) } }.toMap()

        @Suppress("CyclomaticComplexMethod")
        fun fromKnobs(k: Map<String, Double>): HybridConfig {
            val d = HybridConfig()
            val pol = k["pol"]?.toInt()?.let(PolicyMode::of)
            return HybridConfig(
                samples = k["K"]?.toInt() ?: d.samples,
                otherSamples = k["Ko"]?.toInt() ?: d.otherSamples,
                top = k["top"]?.toInt() ?: d.top,
                horizon = k["hz"]?.toInt()?.let(HybridHorizon::of) ?: d.horizon,
                otherHorizon = k["hzo"]?.toInt()?.let(HybridHorizon::of) ?: d.otherHorizon,
                leaf = k["leaf"]?.toInt()?.let(HybridLeaf::of) ?: d.leaf,
                ownPolicy = pol ?: d.ownPolicy,
                enemyPolicy = k["polE"]?.toInt()?.let(PolicyMode::of) ?: pol ?: d.enemyPolicy,
                scope = k["scope"]?.toInt() ?: d.scope,
                model = k["model"]?.toInt() ?: d.model,
                tau = k["tau"] ?: d.tau,
                prior = k["prior"] ?: d.prior,
                risk = k["risk"] ?: d.risk,
                dedupe = k["dd"]?.let { it != 0.0 } ?: d.dedupe,
                memo = k["tt"]?.let { it != 0.0 } ?: d.memo,
                kill = k["kill"]?.toInt() ?: d.kill,
                prune = k["prune"] ?: d.prune,
                playHorizonByTurn = byTurn(k, "hz"),
                otherHorizonByTurn = byTurn(k, "hzo"),
                topSpace = k["topS"]?.toInt(),
                topUnit = k["topU"]?.toInt(),
                replies = k["rep"]?.toInt() ?: d.replies,
                replyModel = k["repM"]?.toInt() ?: d.replyModel,
                replyTau = k["repT"] ?: d.replyTau,
                leafAverage = k["lavg"]?.let { it != 0.0 } ?: d.leafAverage,
                worstReply = k["mm"] ?: d.worstReply,
                treeDepth = k["td"]?.toInt() ?: d.treeDepth,
                treeWidth = k["tw"]?.toInt() ?: d.treeWidth,
                treeCard = k["tc"]?.toInt() ?: d.treeCard,
                treeEnemy = k["te"]?.toInt() ?: d.treeEnemy,
                treeKinds = k["tk"]?.let { treeKindsOf(it.toInt()) } ?: d.treeKinds,
                lastWaveHorizon = k["lw"]?.toInt()?.let(HybridHorizon::of),
                lastWaveOtherHorizon = k["lwo"]?.toInt()?.let(HybridHorizon::of),
                lastWaves = k["lwn"]?.toInt() ?: d.lastWaves,
                lastPushExtension = k["lpx"]?.let { it != 0.0 } ?: d.lastPushExtension,
                columnCap = k["cap"]?.toInt() ?: d.columnCap,
                chanceLeaf = k["lp"]?.let { it != 0.0 } ?: d.chanceLeaf,
                hide = k["hide"]?.let { it != 0.0 } ?: d.hide,
                deals = k["deal"]?.toInt() ?: d.deals,
                dealMass = k["dealP"] ?: d.dealMass,
                budgetMs = k["ms"]?.toLong() ?: d.budgetMs,
                equilibrium = k["eq"]?.toInt() ?: d.equilibrium,
                actFirst = k["act"]?.let { it != 0.0 } ?: d.actFirst,
                joint = k["joint"]?.toInt() ?: d.joint,
                jointRows = k["jr"]?.toInt() ?: d.jointRows,
                stageRows = k["st"]?.toInt() ?: d.stageRows,
                stageDepth = k["std"]?.toInt() ?: d.stageDepth,
                rootWindow = k["rw"]?.let { it != 0.0 } ?: d.rootWindow,
                treeMix = k["tm"] ?: d.treeMix,
                nextRows = k["nt"]?.toInt() ?: d.nextRows,
                nextDeals = k["ntd"]?.toInt() ?: d.nextDeals,
                nextWidth = k["ntw"]?.toInt() ?: d.nextWidth,
                nextBlend = k["ntb"] ?: d.nextBlend,
                netLook = k["nl"]?.toInt() ?: d.netLook,
                stageEnemy = k["ste"]?.toInt() ?: d.stageEnemy,
            )
        }
    }
}
