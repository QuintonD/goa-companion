package dev.quinton.goa.core.data.trivia

import dev.quinton.goa.core.domain.trivia.DuelPick
import dev.quinton.goa.core.domain.trivia.TriviaAnswer
import dev.quinton.goa.core.domain.trivia.TriviaEngine
import dev.quinton.goa.core.domain.trivia.TriviaFact
import dev.quinton.goa.core.domain.trivia.TriviaQuestion
import dev.quinton.goa.core.domain.trivia.TriviaResult
import dev.quinton.goa.core.domain.trivia.TriviaStat
import dev.quinton.goa.core.model.catalog.CardColor
import dev.quinton.goa.core.model.catalog.Catalog

/**
 * How a quiz's questions, answers and misses read on screen ([TriviaQuizModel]): the cards and heroes they name, the
 * feedback sentence and every number of the card answered about. Built once the catalog is read.
 */
internal class QuizPresenter(
    private val catalog: Catalog,
    private val cards: Map<String, TriviaCardUi>,
    private val heroFacts: Map<String, List<TriviaFact>>,
) {
    /** Every number the card answered about prints, the one asked marked. */
    fun reveal(question: TriviaQuestion): List<CardStatUi> {
        val fact = when (question) {
            is TriviaQuestion.CardNumber -> question.fact
            is TriviaQuestion.WhichCard -> question.fact
            is TriviaQuestion.WhoseCard -> question.fact
            is TriviaQuestion.HigherInitiative -> return emptyList()
        }
        val asked = fact.stat.takeIf { question !is TriviaQuestion.WhoseCard }
        return heroFacts[fact.heroId].orEmpty().filter { it.cardId == fact.cardId }
            .map { CardStatUi(it.stat, it.value, it.plus, asked = it.stat == asked) }
    }

    fun card(fact: TriviaFact): TriviaCardUi = cards[fact.cardId] ?: TriviaCardUi(
        heroId = fact.heroId,
        heroName = "Unknown hero",
        portrait = null,
        cardId = fact.cardId,
        name = fact.cardId,
        color = CardColor.OTHER,
        label = "",
        primary = null,
        image = null,
        heroVerified = false,
    )

    fun questionUi(question: TriviaQuestion): QuizQuestionUi = when (question) {
        is TriviaQuestion.CardNumber -> QuizQuestionUi.Number(
            card = card(question.fact),
            stat = question.fact.stat,
            value = question.fact.value,
            plus = question.fact.plus,
            choices = question.choices,
        )

        is TriviaQuestion.HigherInitiative -> QuizQuestionUi.Duel(
            first = card(question.first),
            second = card(question.second),
            firstValue = question.first.value,
            secondValue = question.second.value,
            right = TriviaEngine.duelAnswer(question),
        )

        is TriviaQuestion.WhichCard -> QuizQuestionUi.WhichCard(
            hero = hero(question.fact.heroId),
            stat = question.fact.stat,
            value = question.fact.value,
            plus = question.fact.plus,
            options = question.options.map { CardOptionUi(card(it), it.value, it.plus) },
            rightCardId = question.fact.cardId,
        )

        is TriviaQuestion.WhoseCard -> QuizQuestionUi.WhoseCard(
            card = card(question.fact),
            heroes = question.heroIds.map(::hero).sortedBy { it.name },
            rightHeroId = question.fact.heroId,
        )
    }

    fun hero(heroId: String): HeroOption = catalog.hero(heroId)
        ?.let { HeroOption(it.id, it.name, it.title, it.portrait, it.verified) }
        ?: HeroOption(heroId, "Unknown hero", null, null, verified = false)

    fun feedback(result: TriviaResult): String {
        val fact = when (val q = result.question) {
            is TriviaQuestion.CardNumber -> statement(q.fact)
            is TriviaQuestion.HigherInitiative -> duelStatement(q)
            is TriviaQuestion.WhichCard -> statement(q.fact)
            is TriviaQuestion.WhoseCard -> "${card(q.fact).name} is ${hero(q.fact.heroId).name}'s."
        }
        return when {
            result.correct -> "Right! $fact"
            result.answer == TriviaAnswer.TimeUp -> "Time's up. $fact"
            else -> "Not quite. $fact"
        }
    }

    /** "Mad Dash is initiative 7." / "Mad Dash has Attack 4+." */
    private fun statement(fact: TriviaFact): String {
        val name = card(fact).name
        val value = TriviaText.value(fact.value, fact.plus)
        return if (fact.stat == TriviaStat.INITIATIVE) {
            "$name is initiative $value."
        } else {
            "$name has ${TriviaText.stat(fact.stat)} $value."
        }
    }

    private fun duelStatement(q: TriviaQuestion.HigherInitiative): String {
        val a = card(q.first).name
        val b = card(q.second).name
        return when (TriviaEngine.duelAnswer(q)) {
            DuelPick.FIRST -> "$a (${q.first.value}) is higher than $b (${q.second.value})."
            DuelPick.SECOND -> "$b (${q.second.value}) is higher than $a (${q.first.value})."
            DuelPick.TIE -> "Both are initiative ${q.first.value}."
        }
    }

    fun miss(result: TriviaResult): MissUi = when (val q = result.question) {
        is TriviaQuestion.CardNumber -> MissUi(
            card = card(q.fact),
            title = TriviaText.stat(q.fact.stat),
            yours = (result.answer as? TriviaAnswer.Number)?.value?.let { TriviaText.value(it, q.fact.plus) } ?: "–",
            right = TriviaText.value(q.fact.value, q.fact.plus),
        )

        is TriviaQuestion.HigherInitiative -> {
            val first = card(q.first)
            val second = card(q.second)
            fun pick(p: DuelPick?) = when (p) {
                DuelPick.FIRST -> first.name
                DuelPick.SECOND -> second.name
                DuelPick.TIE -> "Same initiative"
                null -> "–"
            }
            MissUi(
                card = first,
                other = second,
                title = "Higher initiative",
                yours = pick((result.answer as? TriviaAnswer.Duel)?.pick),
                right = "${pick(TriviaEngine.duelAnswer(q))} (${q.first.value} vs ${q.second.value})",
            )
        }

        is TriviaQuestion.WhichCard -> MissUi(
            card = card(q.fact),
            title = "${TriviaText.stat(q.fact.stat)} ${TriviaText.value(q.fact.value, q.fact.plus)}",
            yours = (result.answer as? TriviaAnswer.Card)?.cardId?.let { cards[it]?.name } ?: "–",
            right = card(q.fact).name,
        )

        is TriviaQuestion.WhoseCard -> MissUi(
            card = card(q.fact),
            title = "Whose card",
            yours = (result.answer as? TriviaAnswer.Hero)?.heroId?.let { hero(it).name } ?: "–",
            right = hero(q.fact.heroId).name,
        )
    }

    companion object {
        val EMPTY = QuizPresenter(Catalog.EMPTY, emptyMap(), emptyMap())
    }
}
