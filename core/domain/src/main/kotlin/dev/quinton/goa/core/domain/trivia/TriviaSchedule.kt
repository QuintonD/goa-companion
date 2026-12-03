package dev.quinton.goa.core.domain.trivia

/**
 * When a number is asked again (ADR-091). The box a fact sits in ([TriviaMastery]) sets how long it
 * rests after its last answer; once that has passed the fact is *due*: the home counts it, the day's
 * session asks it first and every weighted draw favours it. Nothing new is stored: the due time
 * follows from the box and `lastSeenAt` the progress already records, so progress saved by earlier
 * versions is scheduled as it stands.
 */
object TriviaSchedule {
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR

    /** Rest per box: a miss comes back at once, a learned number after days, then weeks. */
    private val REST = longArrayOf(0, 4 * HOUR, DAY, 3 * DAY, 7 * DAY, 21 * DAY)

    fun rest(box: Int): Long = REST[box.coerceIn(0, REST.lastIndex)]

    /** When [progress] is due again (epoch ms). */
    fun dueAt(progress: FactProgress): Long = progress.lastSeenAt + rest(progress.box)

    /** True when [fact] has been answered before and its rest is over at [now]. A new fact is never due. */
    fun isDue(fact: TriviaFact, progress: FactProgress?, now: Long): Boolean =
        TriviaMastery.current(fact, progress)?.let { now >= dueAt(it) } ?: false

    /** The due ones of [facts] at [now], the longest overdue first (ties in the order given). */
    fun due(facts: Collection<TriviaFact>, progress: Map<String, FactProgress>, now: Long): List<TriviaFact> =
        facts.mapNotNull { fact ->
            val p = TriviaMastery.current(fact, progress[fact.key]) ?: return@mapNotNull null
            val at = dueAt(p)
            if (now >= at) fact to at else null
        }.sortedBy { it.second }.map { it.first }
}

/** What the day's session asks: [facts] in asking order, [due] of them reviews, [fresh] of them new. */
data class TriviaPlan(
    val facts: List<TriviaFact>,
    val due: Int,
    val fresh: Int,
    /** The hero the new numbers come from; null when the plan has none. */
    val focusHeroId: String?,
) {
    val size: Int get() = facts.size
}

/**
 * The day's session (ADR-091): the numbers whose rest is over, then new ones from one hero at a time
 * in deck order (Basic cards first), so a deck is learned card by card instead of 2,150 numbers at
 * random. Pure: the same progress and time give the same plan.
 */
object TriviaPlanner {
    /** Numbers in one session. */
    const val SIZE = 12

    /** Of those, new ones kept room for when there are any (reviews fill the rest). */
    const val FRESH_ROOM = 4

    /**
     * [heroes] are the heroes in play, each with every fact of its deck in deck order. The focus
     * hero is [focusHeroId] if it has new numbers left, else the hero already started with the most
     * numbers seen, else the first hero with any left.
     */
    fun plan(
        heroes: List<Pair<String, List<TriviaFact>>>,
        progress: Map<String, FactProgress>,
        now: Long,
        focusHeroId: String? = null,
        size: Int = SIZE,
    ): TriviaPlan {
        fun seen(fact: TriviaFact) = TriviaMastery.current(fact, progress[fact.key]) != null
        val open = heroes.filter { (_, facts) -> facts.any { !seen(it) } }
        val focus = open.firstOrNull { it.first == focusHeroId }
            ?: open.filter { (_, facts) -> facts.any(::seen) }.maxByOrNull { (_, facts) -> facts.count(::seen) }
            ?: open.firstOrNull()
        val fresh = focus?.second.orEmpty().filterNot(::seen)
        val due = TriviaSchedule.due(heroes.flatMap { it.second }, progress, now)
        val freshCount = minOf(fresh.size, maxOf(FRESH_ROOM.coerceAtMost(size), size - due.size))
        val reviews = due.take(size - freshCount)
        val picked = fresh.take(freshCount)
        return TriviaPlan(
            facts = interleave(reviews, picked),
            due = reviews.size,
            fresh = picked.size,
            focusHeroId = focus?.first?.takeIf { picked.isNotEmpty() },
        )
    }

    /** Reviews and new numbers alternating while both last, so a session never opens on a wall of unknowns. */
    private fun interleave(reviews: List<TriviaFact>, fresh: List<TriviaFact>): List<TriviaFact> = buildList {
        val a = reviews.iterator()
        val b = fresh.iterator()
        while (a.hasNext() || b.hasNext()) {
            if (a.hasNext()) add(a.next())
            if (b.hasNext()) add(b.next())
        }
    }
}
