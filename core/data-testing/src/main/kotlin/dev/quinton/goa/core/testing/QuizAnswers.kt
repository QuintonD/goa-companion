package dev.quinton.goa.core.testing

import dev.quinton.goa.core.data.trivia.QuizQuestionUi
import dev.quinton.goa.core.domain.trivia.DuelPick
import dev.quinton.goa.core.domain.trivia.TriviaAnswer

/** The right answer to the question on screen, whatever its kind. */
fun QuizQuestionUi.rightAnswer(): TriviaAnswer = when (this) {
    is QuizQuestionUi.Number -> TriviaAnswer.Number(value)
    is QuizQuestionUi.Duel -> TriviaAnswer.Duel(right)
    is QuizQuestionUi.WhichCard -> TriviaAnswer.Card(rightCardId)
    is QuizQuestionUi.WhoseCard -> TriviaAnswer.Hero(rightHeroId)
}

/** A wrong answer to the question on screen, whatever its kind. */
fun QuizQuestionUi.wrongAnswer(): TriviaAnswer = when (this) {
    is QuizQuestionUi.Number -> TriviaAnswer.Number(choices.firstOrNull { it != value } ?: (value + 1))
    is QuizQuestionUi.Duel -> TriviaAnswer.Duel(DuelPick.entries.first { it != right })
    is QuizQuestionUi.WhichCard -> TriviaAnswer.Card(options.first { it.card.cardId != rightCardId }.card.cardId)
    is QuizQuestionUi.WhoseCard -> TriviaAnswer.Hero(heroes.first { it.heroId != rightHeroId }.heroId)
}

/** The right answer, or a wrong one when [right] is false. */
fun QuizQuestionUi.answer(right: Boolean): TriviaAnswer = if (right) rightAnswer() else wrongAnswer()
