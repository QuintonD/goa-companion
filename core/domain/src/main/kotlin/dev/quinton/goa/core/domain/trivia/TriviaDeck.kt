package dev.quinton.goa.core.domain.trivia

import dev.quinton.goa.core.model.catalog.Catalog

/**
 * What a round knows beyond the numbers it asks (ADR-091): every fact in the catalog with each
 * card's name and tier, so a question can offer other cards of the same hero or other heroes as
 * wrong answers and Survival can open with the low tiers. Built once per catalog; everything in it
 * is read from the catalog.
 */
class TriviaDeck(
    val facts: List<TriviaFact>,
    private val cardNames: Map<String, String> = emptyMap(),
    private val cardGroups: Map<String, CardGroup> = emptyMap(),
) {
    /** Hero ids in catalog order. */
    val heroIds: List<String> = facts.map { it.heroId }.distinct()

    private val byHeroStat: Map<Pair<String, TriviaStat>, List<TriviaFact>> = facts.groupBy { it.heroId to it.stat }

    private val heroesByName: Map<String, Set<String>> = facts.distinctBy { it.cardId }
        .mapNotNull { fact -> cardNames[fact.cardId]?.let { it to fact.heroId } }
        .groupBy({ it.first }, { it.second })
        .mapValues { it.value.toSet() }

    /** [stat] on every card of [heroId] that prints it, in deck order. */
    fun of(heroId: String, stat: TriviaStat): List<TriviaFact> = byHeroStat[heroId to stat].orEmpty()

    /** The tier of [cardId], or null for a card this deck doesn't know. */
    fun group(cardId: String): CardGroup? = cardGroups[cardId]

    /** Every hero with a card named as [cardId] is (two heroes print a "High Ground"). */
    fun heroesSharingName(cardId: String): Set<String> = cardNames[cardId]?.let(heroesByName::get).orEmpty()

    companion object {
        val EMPTY = TriviaDeck(emptyList())

        fun of(catalog: Catalog): TriviaDeck {
            val cards = catalog.heroes.flatMap { it.cards }
            return TriviaDeck(
                facts = catalog.heroes.flatMap { TriviaFacts.of(it) },
                cardNames = cards.associate { it.id to it.name },
                cardGroups = cards.mapNotNull { card -> CardGroup.of(card)?.let { card.id to it } }.toMap(),
            )
        }
    }
}
