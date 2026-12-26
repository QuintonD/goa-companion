package dev.quinton.goa.core.game.engine

import dev.quinton.goa.core.game.CardView
import dev.quinton.goa.core.game.Controller
import dev.quinton.goa.core.game.ExtraPlaceView
import dev.quinton.goa.core.game.GamePhase
import dev.quinton.goa.core.game.GameSetup
import dev.quinton.goa.core.game.GameView
import dev.quinton.goa.core.game.HeroView
import dev.quinton.goa.core.game.MarkerView
import dev.quinton.goa.core.game.MinionView
import dev.quinton.goa.core.game.PieceView

/**
 * What one seat sees (p.4 "Hidden Information"): "You can always ask another player to read any of
 * their unresolved cards, resolved cards, and discarded cards, as well as visible information on their
 * dashboards. Everything else is hidden information, including: Cards in the deck. Cards in hand. …
 * Any facedown cards." Played cards stay facedown until the reveal (p.7). Teammates' hands are hidden
 * too. A spectator (null) sees no hand.
 */
object Views {
    fun build(data: EngineData, setup: GameSetup, state: GameState, viewer: String?): GameView {
        val g = Game(data, state, emptyList(), RunMode.PROBE)
        val heroes = state.heroes.map { h -> heroView(g, setup, state, h, viewer) }
        val minions = state.minions.mapNotNull { m ->
            m.at?.let { MinionView(m.id, m.team, m.type, it, m.lane, immune = g.heavyImmune(m.id)) }
        }
        val pieces = state.pieces.mapNotNull { p ->
            val at = p.at ?: return@mapNotNull null
            val hidden = p.faceDown && (viewer == null || g.teamOf(viewer) != p.team)
            PieceView(
                id = p.id,
                kind = if (hidden) "facedown_token" else p.kind,
                label = if (hidden) "Facedown token" else p.label,
                at = at,
                ownerHeroId = p.owner,
                team = p.team,
                isUnit = p.unit || p.heroBody != null,
            )
        }
        val phase = when (state.step) {
            Step.TURN_START, Step.PLAY -> GamePhase.PLAY_CARDS
            Step.REVEAL, Step.RESOLVE, Step.END_OF_TURN -> GamePhase.RESOLVE
            Step.GAME_OVER -> GamePhase.GAME_OVER
            else -> GamePhase.END_OF_ROUND
        }
        return GameView(
            mapId = state.mapId,
            viewer = viewer,
            round = state.round,
            turn = state.turn,
            phase = phase,
            heroes = heroes,
            minions = minions,
            pieces = pieces,
            battleZones = LinkedHashMap(state.battleZones),
            wavesLeft = LinkedHashMap(state.wavesLeft),
            lifeCounters = LinkedHashMap(state.lifeCounters),
            tieBreaker = state.tieBreaker,
            initiativeOrder = if (state.revealed) g.initiativeOrder() else emptyList(),
            acting = state.acting,
            winner = state.winner,
            winReason = state.winReason,
            actedThisTurn = if (state.revealed) {
                state.turnRecord.resolved.filter { id -> state.hero(id) != null }.distinct()
            } else {
                emptyList()
            },
        )
    }

    /** [seat]'s own hero as it sees itself: that hero of [build] for [seat], without building the others. */
    fun ownHero(data: EngineData, setup: GameSetup, state: GameState, seat: String): HeroView {
        val g = Game(data, state, emptyList(), RunMode.PROBE)
        return heroView(g, setup, state, state.heroes.first { it.id == seat }, seat)
    }

    /**
     * What several seats played by one person see together: each of [viewers] as it sees itself, every
     * other hero as the first of [viewers] (in seat order) sees it. No seated viewer = a spectator.
     */
    fun merged(data: EngineData, setup: GameSetup, state: GameState, viewers: Set<String>): GameView {
        val seats = setup.seats.map { it.heroId }.filter { it in viewers }
        val first = seats.firstOrNull() ?: return build(data, setup, state, null)
        val base = build(data, setup, state, first)
        if (seats.size == 1) return base
        val own = seats.drop(1).associateWith { seat -> ownHero(data, setup, state, seat) }
        return base.copy(heroes = base.heroes.map { hero -> own[hero.heroId] ?: hero })
    }

    private fun heroView(g: Game, setup: GameSetup, state: GameState, h: HeroState, viewer: String?): HeroView {
        val own = viewer == h.id
        val active = g.activeCards(h.id).toSet()
        fun view(c: CardInst): CardView = CardView(
            cardId = if (c.faceDown && !own) null else c.id,
            facedown = c.faceDown,
            active = c.id in active,
            slot = if (c.zone == Zone.RESOLVED) c.slot else null,
        )
        val playedCards = h.cards.filter { it.zone == Zone.PLAYED }.map { c ->
            if (own || state.revealed) view(c) else CardView(null, facedown = true)
        }
        val played = playedCards.firstOrNull()
        return HeroView(
            heroId = h.id,
            team = h.team,
            controller = setup.seats.firstOrNull { it.heroId == h.id }?.controller ?: Controller.Human,
            at = h.at,
            level = h.level,
            coins = h.coins,
            hand = if (own) h.cards.filter { it.zone == Zone.HAND }.map { it.id } else null,
            handCount = h.cards.count { it.zone == Zone.HAND },
            played = played,
            alsoPlayed = playedCards.drop(1),
            resolved = h.cards.filter { it.zone == Zone.RESOLVED }.sortedBy { it.slot }.map(::view),
            discard = h.cards.filter { it.zone == Zone.DISCARD }.sortedBy { it.stamp }.map(::view),
            items = if (own) h.cards.filter { it.zone == Zone.ITEM }.map { it.id } else emptyList(),
            // Sorted: the deck order of the tucked cards would tell which colour each item came from.
            itemStats = (h.cards.filter { it.zone == Zone.ITEM }.mapNotNull { g.card(it.id).item } + h.spareItems)
                .sortedBy { it.ordinal },
            ultimate = h.cards.any { it.zone == Zone.ULTIMATE },
            markers = h.markers.map { MarkerView(it.kind, it.from, it.data[Marker.SLOT]?.toIntOrNull()) },
            activeEffects = active.toList(),
            counters = LinkedHashMap(h.counters),
            initiative = if (state.revealed) g.initiativeOf(h.id) else null,
            extras = extras(g, h, own),
        )
    }

    /**
     * The hero's extra cards by place ([dev.quinton.goa.core.game.effects.ExtraPlace]): every place the
     * hero declares (also when empty), then any other tag in use. Ids in the hero JSON's `extras` order;
     * a place that is not open names its cards to the hero's own seat only (Gydion's spellbook:
     * "Only Gydion can look at the cards in the spellbook"), everyone else sees the count.
     */
    private fun extras(g: Game, h: HeroState, own: Boolean): List<ExtraPlaceView> {
        val cards = h.cards.filter { it.zone == Zone.EXTRA }
        if (cards.isEmpty()) return emptyList()
        val declared = g.data.registry.extraPlaces(h.id)
        val order = g.data.catalog.hero(h.id)?.extras.orEmpty().withIndex().associate { (i, c) -> c.id to i }
        val declaredTags = declared.map { it.tag }
        val tags = declaredTags + (cards.map { it.tag.orEmpty() }.distinct() - declaredTags.toSet())
        return tags.map { tag ->
            val open = declared.firstOrNull { it.tag == tag }?.open == true
            val ids = cards.filter { it.tag.orEmpty() == tag }.map { it.id }.sortedBy { order[it] ?: Int.MAX_VALUE }
            ExtraPlaceView(place = tag, count = ids.size, cardIds = ids.takeIf { open || own }, open = open)
        }
    }
}
