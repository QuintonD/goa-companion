package dev.quinton.goa.web.trivia

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.quinton.goa.core.data.trivia.CardStatUi
import dev.quinton.goa.core.data.trivia.HeroGainUi
import dev.quinton.goa.core.data.trivia.MissUi
import dev.quinton.goa.core.data.trivia.QuizMode
import dev.quinton.goa.core.data.trivia.QuizQuestionUi
import dev.quinton.goa.core.data.trivia.QuizTimerUi
import dev.quinton.goa.core.data.trivia.TriviaCardUi
import dev.quinton.goa.core.data.trivia.TriviaQuizModel
import dev.quinton.goa.core.data.trivia.TriviaQuizRequest
import dev.quinton.goa.core.data.trivia.TriviaQuizUiState
import dev.quinton.goa.core.data.trivia.TriviaText
import dev.quinton.goa.core.domain.trivia.DuelPick
import dev.quinton.goa.core.domain.trivia.TriviaAnswer
import dev.quinton.goa.core.domain.trivia.TriviaEngine
import dev.quinton.goa.core.domain.trivia.TriviaStat
import dev.quinton.goa.web.LocalServices
import dev.quinton.goa.web.nav.Route
import dev.quinton.goa.web.ui.AlertDialog
import dev.quinton.goa.web.ui.ButtonKind
import dev.quinton.goa.web.ui.EmptyState
import dev.quinton.goa.web.ui.GoaButton
import dev.quinton.goa.web.ui.GoaCard
import dev.quinton.goa.web.ui.Icon
import dev.quinton.goa.web.ui.IconSize
import dev.quinton.goa.web.ui.LinearProgress
import dev.quinton.goa.web.ui.LoadingState
import dev.quinton.goa.web.ui.Screen
import dev.quinton.goa.web.ui.ScrollToTopOnStep
import dev.quinton.goa.web.ui.SectionHeader
import kotlinx.browser.document
import kotlinx.browser.window
import org.jetbrains.compose.web.attributes.ButtonType
import org.jetbrains.compose.web.attributes.disabled
import org.jetbrains.compose.web.attributes.type
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.H2
import org.jetbrains.compose.web.dom.Img
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLImageElement
import org.w3c.dom.events.Event

/** How an answer button looks once the question is answered. Never colour alone: icons too. */
private enum class Mark(val css: String) { OPEN("open"), RIGHT("right"), WRONG("wrong"), OTHER("other") }

/**
 * A quiz round or the Challenge (ADR-028, ADR-032), run by the shared [TriviaQuizModel]: one
 * question at a time, then the round's summary. End shows the summary at any point; Back once a
 * question is answered asks first (the answers are saved, the round's results would go).
 */
@Composable
fun TriviaQuizScreen(route: Route.TriviaQuiz) {
    val services = LocalServices.current
    val content = services.data.content
    val group = rememberTriviaGroup()
    val scope = rememberScreenScope()
    val request = TriviaQuizRequest(route.config, route.factKeys, route.challenge, route.mode)
    val model = remember {
        TriviaQuizModel(
            scope,
            request,
            content.catalog,
            content.settings,
            content.triviaProgress,
            group.players,
            group.groups,
            group.rounds,
            services.data.clock,
        )
    }
    val state by model.uiState.collectAsState()
    var confirmLeave by remember { mutableStateOf(false) }
    val playing = state as? TriviaQuizUiState.Playing
    val askFirst = playing?.started == true
    AnswerTimeFollowsVisibility(model)
    // The results replace the last question in place: start at the score, not part way down.
    ScrollToTopOnStep(state is TriviaQuizUiState.Summary)

    Screen(
        title = when {
            state is TriviaQuizUiState.Summary -> "Round over"
            playing?.challenge == true -> "Challenge"
            playing?.mode == QuizMode.SURVIVAL -> "Survival"
            else -> "Card trivia"
        },
        showBack = true,
        onBack = { if (askFirst) confirmLeave = true else services.router.back() },
        actions = {
            if (playing != null) {
                Button({
                    type(ButtonType.Button)
                    classes("goa-trivia-end", "t-label-large")
                    attr("aria-label", "End round")
                    onClick { model.stop() }
                }) { Text("End") }
            }
        },
    ) {
        when (val current = state) {
            TriviaQuizUiState.Loading -> LoadingState("Loading quiz")

            TriviaQuizUiState.Empty -> EmptyState(
                "trivia",
                "Nothing to ask",
                "None of the chosen cards print these numbers. Go back and add a number or more cards.",
            ) { GoaButton("Back to setup", { services.router.back() }, ButtonKind.OUTLINED) }

            is TriviaQuizUiState.Playing -> QuizPlaying(current, model::answer, model::next)

            is TriviaQuizUiState.Summary -> SummaryContent(
                state = current,
                onPractise = {
                    val practise = model.practiseRoute()
                    when {
                        practise == null -> Unit

                        // The same facts and setup again (practising a practice round): restart in place.
                        practise == request -> model.playAgain()

                        else -> services.router.navigate(practise.toRoute(), replace = true)
                    }
                },
                onPlayAgain = model::playAgain,
                onDone = { services.router.back() },
                onLeaderboard = { services.router.navigate(Route.TriviaLeaderboard, replace = true) },
            )
        }
    }
    if (confirmLeave && askFirst) {
        AlertDialog("Leave this round?", onDismiss = { confirmLeave = false }, buttons = {
            GoaButton("Leave", {
                confirmLeave = false
                services.router.back()
            }, ButtonKind.TEXT)
            GoaButton("See results", {
                confirmLeave = false
                model.stop()
            })
        }) { Text("Your answers are saved. The round's results won't be.") }
    }
}

/**
 * Answer time only runs while the quiz is in view: the page hidden (another app, the phone locked)
 * or the screen left pauses it, as Android's lifecycle does.
 */
@Composable
private fun AnswerTimeFollowsVisibility(model: TriviaQuizModel) {
    DisposableEffect(model) {
        val listener: (Event) -> Unit = { model.onVisible(document.asDynamic().visibilityState == "visible") }
        model.onVisible(document.asDynamic().visibilityState == "visible")
        document.addEventListener("visibilitychange", listener)
        onDispose {
            document.removeEventListener("visibilitychange", listener)
            model.onVisible(false)
        }
    }
}

@Composable
private fun QuizPlaying(state: TriviaQuizUiState.Playing, onAnswer: (TriviaAnswer) -> Unit, onNext: () -> Unit) {
    AnswerFeel(state)
    Div({ classes("goa-trivia-quiz") }) {
        Div({ classes("goa-trivia-quiz-question") }) {
            QuizHeader(state)
            QuestionPanel(state.question)
        }
        Div({ classes("goa-trivia-quiz-answers") }) {
            AnswerArea(state, onAnswer)
            Reveal(state)
        }
    }
    if (state.answered) {
        Div({ classes("goa-trivia-nextbar", "goa-plate", "no-brackets") }) {
            // A right answer moves on by itself: the hairline fills while it waits.
            state.autoNextMillis?.let { wait ->
                key(state.number) {
                    Div({
                        classes("goa-trivia-autonext")
                        attr("aria-hidden", "true")
                    }) { Div({ style { property("animation-duration", "${wait}ms") } }) }
                }
            }
            GoaButton(if (state.lastQuestion) "See results" else "Next", onNext, block = true)
        }
    }
}

/**
 * A short buzz for a right or wrong answer where the browser can (Android Chrome); iPhones have no
 * vibration for the web, the tick or cross and the words carry it. Once per answer.
 */
@Composable
private fun AnswerFeel(state: TriviaQuizUiState.Playing) {
    LaunchedEffect(state.number, state.correct) {
        val correct = state.correct ?: return@LaunchedEffect
        val navigator = window.navigator.asDynamic()
        if (state.hapticsEnabled && navigator.vibrate != null) {
            navigator.vibrate(if (correct) RIGHT_BUZZ else WRONG_BUZZ)
        }
    }
}

/**
 * Where the round is: the question's number (or Survival's lives and level) on the left, the points with the combo
 * on the right (a Challenge's right answers instead); under them the round's progress, or Survival's clock.
 */
@Composable
private fun QuizHeader(state: TriviaQuizUiState.Playing) {
    val length = state.length
    val lives = state.lives
    val spoken = buildString {
        if (lives != null) append("Level ${state.level ?: 1}, ${TriviaText.count(lives, "life", "lives")} left, ")
        append(if (length != null) "question ${state.number} of $length" else "question ${state.number}")
        if (state.showsScore) {
            append(", ${TriviaText.count(state.score, "point")}")
            if (state.combo > 1) append(", combo times ${state.combo}")
        } else {
            append(", ${state.correctCount} right")
        }
        state.playerName?.let { append(", as $it") }
    }
    Div({ classes("goa-trivia-quiz-header") }) {
        Div({
            classes("goa-trivia-quiz-count")
            attr("role", "group")
            attr("aria-label", spoken)
        }) {
            Span({
                classes("goa-trivia-quiz-where")
                attr("aria-hidden", "true")
            }) {
                if (lives != null) {
                    Lives(lives)
                    Span({ classes("t-title-small") }) { Text("Level ${state.level ?: 1}") }
                } else {
                    Span({ classes("t-numeric", "goa-trivia-quiz-number") }) {
                        Text(if (length != null) "${state.number} / $length" else "${state.number}")
                    }
                    state.playerName?.let { name ->
                        Span({ classes("t-label-medium", "c-variant", "goa-trivia-quiz-player") }) { Text(name) }
                    }
                }
            }
            Span({
                classes("goa-trivia-score-readout")
                attr("aria-hidden", "true")
            }) {
                if (state.showsScore) {
                    if (state.answered && state.points > 0) {
                        key(state.number) {
                            Span({ classes("goa-trivia-points-flash", "t-numeric") }) {
                                Text("+${TriviaText.number(state.points)}")
                            }
                        }
                    }
                    if (state.combo > 1) Span({ classes("goa-trivia-combo", "t-numeric") }) { Text("×${state.combo}") }
                    Span({ classes("goa-trivia-points", "t-numeric") }) { Text(TriviaText.number(state.score)) }
                } else {
                    Span({ classes("t-numeric", "c-variant") }) { Text("${state.correctCount} right") }
                }
            }
        }
        val timer = state.timer
        when {
            timer != null -> TimerBar(timer, state.number)

            // Survival's clock stopped by the answer: its track stays, so nothing under it moves.
            lives != null -> Div({
                classes("goa-progress")
                attr("aria-hidden", "true")
            })

            length != null -> {
                val done = state.number - if (state.answered) 0 else 1
                LinearProgress(done.toDouble() / length, "$done of $length answered")
            }
        }
    }
}

/** Survival's lives: a heart each, the lost ones hollow. */
@Composable
private fun Lives(lives: Int) {
    Span({ classes("goa-trivia-lives") }) {
        repeat(TriviaEngine.SURVIVAL_LIVES) { i ->
            val left = i < lives
            Span({ classes("goa-trivia-life", if (left) "left" else "lost") }) {
                Icon(if (left) "heart" else "heart_outline", IconSize.SMALL)
            }
        }
    }
}

/** Survival's clock: a bar that empties over what is left of the question's time; still while the round holds it. */
@Composable
private fun TimerBar(timer: QuizTimerUi, question: Int) {
    val start = if (timer.limitMillis <= 0) 0.0 else timer.leftMillis.toDouble() / timer.limitMillis
    key(question, timer.leftMillis, timer.running) {
        Div({
            classes("goa-progress", "goa-trivia-timer")
            attr("role", "timer")
            attr("aria-label", "Time left")
        }) {
            Div({
                style {
                    property("width", "${start * 100}%")
                    if (timer.running) {
                        property("animation", "goa-trivia-drain ${timer.leftMillis}ms linear forwards")
                    }
                }
            })
        }
    }
}

@Composable
private fun QuestionPanel(question: QuizQuestionUi) {
    when (question) {
        is QuizQuestionUi.Number -> CardQuestion(
            question.card,
            "What is its ${TriviaText.stat(question.stat)}?",
            "${TriviaText.stat(question.stat)}?",
            showHero = true,
        )

        // Whose it is is the question: the hero line would give it away.
        is QuizQuestionUi.WhoseCard -> CardQuestion(
            question.card,
            "Whose card is this?",
            "Whose card?",
            showHero = false,
        )

        is QuizQuestionUi.Duel -> Div({ classes("goa-trivia-duel-ask") }) {
            H2({ classes("goa-title-plate") }) { Text("Which has the higher initiative?") }
        }

        is QuizQuestionUi.WhichCard -> Div({ classes("goa-trivia-duel-ask") }) {
            Div({ classes("goa-trivia-heroline") }) {
                HeroMedallion(question.hero.portrait)
                Span({ classes("t-title-medium") }) { Text(question.hero.name) }
                if (!question.hero.verified) UnverifiedBadge()
            }
            H2({ classes("goa-title-plate") }) { Text(whichCardAsk(question)) }
        }
    }
}

/** A question about one card: its name, kind and (unless that is the question) whose it is, then the ask. */
@Composable
private fun CardQuestion(card: TriviaCardUi, spoken: String, shown: String, showHero: Boolean) {
    GoaCard {
        if (showHero) HeroLine(card)
        P({ classes("goa-trivia-card-name", "t-headline-small") }) { Text(card.name) }
        CardKindLine(card)
    }
    H2({
        classes("goa-trivia-ask", "goa-title-plate")
        attr("aria-label", spoken)
    }) { Text(shown) }
}

/** "Which card is initiative 8?" / "Which card has Attack 4+?" */
private fun whichCardAsk(q: QuizQuestionUi.WhichCard): String {
    val value = TriviaText.value(q.value, q.plus)
    return if (q.stat == TriviaStat.INITIATIVE) {
        "Which card is initiative $value?"
    } else {
        "Which card has ${TriviaText.stat(q.stat)} $value?"
    }
}

@Composable
private fun AnswerArea(state: TriviaQuizUiState.Playing, onAnswer: (TriviaAnswer) -> Unit) {
    when (val q = state.question) {
        is QuizQuestionUi.Number -> NumberChoices(q, state.answer as? TriviaAnswer.Number, onAnswer)
        is QuizQuestionUi.Duel -> DuelChoices(q, state.answer as? TriviaAnswer.Duel, onAnswer)
        is QuizQuestionUi.WhichCard -> CardChoices(q, state.answer, onAnswer)
        is QuizQuestionUi.WhoseCard -> HeroChoices(q, state.answer, onAnswer)
    }
}

@Composable
private fun NumberChoices(q: QuizQuestionUi.Number, answer: TriviaAnswer.Number?, onAnswer: (TriviaAnswer) -> Unit) {
    val recall = q.choices.size > CHOICE_GRID
    Div({
        classes("goa-trivia-choices", if (recall) "recall" else "four")
        attr("role", "group")
        attr("aria-label", "Answers")
    }) {
        q.choices.forEach { value ->
            val mark = when {
                answer == null -> Mark.OPEN
                value == q.value -> Mark.RIGHT
                value == answer.value -> Mark.WRONG
                else -> Mark.OTHER
            }
            ChoiceButton(
                text = TriviaText.value(value, q.plus),
                spoken = TriviaText.spokenValue(value, q.plus),
                mark = mark,
                extraClass = "number",
                onClick = { onAnswer(TriviaAnswer.Number(value)) },
            )
        }
    }
}

/** Four of the hero's cards two by two; once answered each shows its number. */
@Composable
private fun CardChoices(q: QuizQuestionUi.WhichCard, answer: TriviaAnswer?, onAnswer: (TriviaAnswer) -> Unit) {
    val picked = (answer as? TriviaAnswer.Card)?.cardId
    Div({
        classes("goa-trivia-duel", "cards")
        attr("role", "group")
        attr("aria-label", "Answers")
    }) {
        q.options.forEach { option ->
            val mark = when {
                answer == null -> Mark.OPEN
                option.card.cardId == q.rightCardId -> Mark.RIGHT
                option.card.cardId == picked -> Mark.WRONG
                else -> Mark.OTHER
            }
            val revealed = if (answer == null) {
                null
            } else {
                "${TriviaText.stat(q.stat)} ${TriviaText.value(option.value, option.plus)}"
            }
            DuelTile(option.card, revealed, mark, showHero = false, art = true) {
                onAnswer(TriviaAnswer.Card(option.card.cardId))
            }
        }
    }
}

/** Four heroes two by two, each with their portrait. */
@Composable
private fun HeroChoices(q: QuizQuestionUi.WhoseCard, answer: TriviaAnswer?, onAnswer: (TriviaAnswer) -> Unit) {
    val picked = (answer as? TriviaAnswer.Hero)?.heroId
    Div({
        classes("goa-trivia-choices", "four", "heroes")
        attr("role", "group")
        attr("aria-label", "Answers")
    }) {
        q.heroes.forEach { hero ->
            val mark = when {
                answer == null -> Mark.OPEN
                hero.heroId == q.rightHeroId -> Mark.RIGHT
                hero.heroId == picked -> Mark.WRONG
                else -> Mark.OTHER
            }
            ChoiceButton(
                text = hero.name,
                spoken = hero.name + TriviaText.spokenUnverified(hero.verified),
                mark = mark,
                extraClass = "hero",
                onClick = { onAnswer(TriviaAnswer.Hero(hero.heroId)) },
            ) { HeroMedallion(hero.portrait) }
        }
    }
}

/**
 * An answer button. Once answered, the right/wrong mark sits as a small badge in its corner; a
 * screen reader hears "6, right answer" or "3, your answer, wrong".
 */
@Composable
private fun ChoiceButton(
    text: String,
    spoken: String,
    mark: Mark,
    extraClass: String,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    Button({
        type(ButtonType.Button)
        classes("goa-trivia-choice", "goa-plate", "no-brackets", extraClass, mark.css)
        attr("aria-label", withMark(spoken, mark))
        if (mark != Mark.OPEN) disabled()
        onClick { onClick() }
    }) {
        leading?.invoke()
        Span { Text(text) }
        MarkBadge(mark)
    }
}

@Composable
private fun MarkBadge(mark: Mark) {
    val icon = when (mark) {
        Mark.RIGHT -> "check"
        Mark.WRONG -> "close"
        else -> return
    }
    Span({
        classes("goa-trivia-badge", mark.css)
        attr("aria-hidden", "true")
    }) { Icon(icon, IconSize.SMALL) }
}

@Composable
private fun DuelChoices(q: QuizQuestionUi.Duel, answer: TriviaAnswer.Duel?, onAnswer: (TriviaAnswer) -> Unit) {
    fun mark(pick: DuelPick) = when {
        answer == null -> Mark.OPEN
        pick == q.right -> Mark.RIGHT
        pick == answer.pick -> Mark.WRONG
        else -> Mark.OTHER
    }
    fun value(v: Int) = if (answer == null) null else "Initiative $v"
    Div({ classes("goa-trivia-duel") }) {
        DuelTile(q.first, value(q.firstValue), mark(DuelPick.FIRST)) {
            onAnswer(TriviaAnswer.Duel(DuelPick.FIRST))
        }
        DuelTile(q.second, value(q.secondValue), mark(DuelPick.SECOND)) {
            onAnswer(TriviaAnswer.Duel(DuelPick.SECOND))
        }
    }
    ChoiceButton("Same initiative", "Same initiative", mark(DuelPick.TIE), "tie", onClick = {
        onAnswer(TriviaAnswer.Duel(DuelPick.TIE))
    })
}

/** A card to tap: whose it is ([showHero]), its name and kind, and once answered [revealed] ("Initiative 8"). */
@Composable
private fun DuelTile(
    card: TriviaCardUi,
    revealed: String?,
    mark: Mark,
    showHero: Boolean = true,
    art: Boolean = false,
    onClick: () -> Unit,
) {
    val spoken = buildString {
        append(if (showHero) TriviaText.spokenCard(card) else card.name)
        if (revealed != null) append(", $revealed")
    }
    Button({
        type(ButtonType.Button)
        classes("goa-trivia-duel-tile", "goa-plate", "no-brackets", mark.css)
        if (!showHero) classes("compact")
        attr("aria-label", withMark(spoken, mark))
        if (mark != Mark.OPEN) disabled()
        onClick { onClick() }
    }) {
        if (showHero) HeroLine(card, small = true)
        if (art) TileArt(card)
        Span({ classes("goa-trivia-card-name", "t-title-large") }) { Text(card.name) }
        CardKindLine(card, showPrimary = false)
        if (revealed != null) {
            Span({ classes("goa-trivia-duel-value", "t-title-medium") }) {
                MarkIcon(mark)
                Text(revealed)
            }
        }
    }
}

/**
 * The card's painting: the window of a portrait scan above its printed numbers (as on the phone). A missing scan or
 * a landscape one (a spellbook page, whose window would show something else) leaves no band. Decorative: the tile
 * names the card.
 */
@Composable
private fun TileArt(card: TriviaCardUi) {
    val image = card.image ?: return
    Span({
        classes("goa-trivia-tile-art")
        attr("aria-hidden", "true")
    }) {
        Img(image, alt = "") {
            attr("decoding", "async")
            addEventListener("load") {
                val img = it.nativeEvent.target as HTMLImageElement
                if (img.naturalWidth > img.naturalHeight) hideBand(img)
            }
            addEventListener("error") { hideBand(it.nativeEvent.target as HTMLElement) }
        }
    }
}

private fun hideBand(img: HTMLElement) {
    (img.parentElement as? HTMLElement)?.style?.display = "none"
}

/**
 * The feedback line and, once answered, the card's numbers and the official card scan(s): the proof of the answer.
 * The feedback is a polite live region that is there before the answer, so a screen reader announces it when it
 * fills in. After an answer the page scrolls the scans into view; a right answer that moves on by itself shows the
 * verdict and the numbers only.
 */
@Composable
private fun Reveal(state: TriviaQuizUiState.Playing) {
    val quick = state.autoNextMillis != null
    Div({ classes("goa-trivia-reveal") }) {
        P({
            classes("goa-trivia-feedback", "t-title-medium")
            attr("aria-live", "polite")
        }) {
            val feedback = state.feedback
            if (feedback != null) {
                Span({
                    classes("goa-trivia-feedback-mark", if (state.correct == true) "right" else "wrong")
                    attr("aria-hidden", "true")
                }) { Icon(if (state.correct == true) "check" else "close", IconSize.SMALL) }
                Text(feedback)
            }
        }
        if (state.answered && state.levelUp) {
            Span({ classes("goa-trivia-levelup", "t-title-small") }) {
                Icon("arrow_up", IconSize.SMALL)
                Text("Level ${state.level ?: 1}")
            }
        }
        if (state.answered && state.reveal.isNotEmpty()) CardNumbers(state.reveal)
        if (state.answered && !quick) {
            val cards = when (val q = state.question) {
                is QuizQuestionUi.Number -> listOf(q.card)
                is QuizQuestionUi.WhoseCard -> listOf(q.card)
                is QuizQuestionUi.WhichCard -> q.options.filter { it.card.cardId == q.rightCardId }.map { it.card }
                is QuizQuestionUi.Duel -> listOf(q.first, q.second)
            }.filter { it.image != null }
            if (cards.isNotEmpty()) {
                Div({
                    classes("goa-trivia-scans")
                    if (cards.size > 1) classes("two")
                    ref { element ->
                        // The scan is the proof of the answer: bring it into view, above the Next bar.
                        window.requestAnimationFrame { scrollToEnd(element) }
                        onDispose { }
                    }
                }) {
                    cards.forEach { card ->
                        Img(card.image!!, alt = "Card image: ${card.name}") {
                            classes("goa-trivia-scan")
                            attr("decoding", "async")
                            // The page grows when a scan loads: bring it into view again; a missing one goes.
                            addEventListener("load") { scrollToEnd(it.nativeEvent.target as HTMLElement) }
                            addEventListener("error") { (it.nativeEvent.target as HTMLElement).style.display = "none" }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Every number the card prints, its stat's icon over each, the one asked ringed: the learn moment, so a miss leaves
 * the whole card in mind, not one figure.
 */
@Composable
private fun CardNumbers(numbers: List<CardStatUi>) {
    val spoken = numbers.joinToString(", ") {
        "${TriviaText.stat(it.stat)} ${TriviaText.spokenValue(it.value, it.plus)}"
    }
    Div({
        classes("goa-trivia-numbers")
        attr("role", "group")
        attr("aria-label", "On the card: $spoken")
    }) {
        numbers.forEach { n ->
            Span({
                classes("goa-trivia-number")
                if (n.asked) classes("asked")
                attr("aria-hidden", "true")
                attr("title", TriviaText.stat(n.stat))
            }) {
                Icon(statIcon(n.stat), IconSize.SMALL)
                Span({ classes("t-numeric") }) { Text(TriviaText.value(n.value, n.plus)) }
            }
        }
    }
}

private fun statIcon(stat: TriviaStat): String = when (stat) {
    TriviaStat.INITIATIVE -> "g_initiative"
    TriviaStat.ATTACK -> "g_attack"
    TriviaStat.DEFENSE -> "g_defense"
    TriviaStat.MOVEMENT -> "g_movement"
    TriviaStat.RANGE -> "g_range"
    TriviaStat.RADIUS -> "g_radius"
}

/**
 * Scrolls so the end of [element] sits above the pinned Next bar, but never so far that the
 * feedback line ("Not quite. …") goes under the top bar: on a short screen (landscape) the words
 * come first, the scan below them.
 */
private fun scrollToEnd(element: HTMLElement) {
    val bar = (document.querySelector(".goa-trivia-nextbar") as? HTMLElement)?.offsetHeight ?: 0
    val topBar = (document.querySelector(".goa-topbar") as? HTMLElement)?.offsetHeight ?: 0
    val feedback = document.querySelector(".goa-trivia-feedback") as? HTMLElement
    val bottom = element.getBoundingClientRect().bottom + window.scrollY
    val keepFeedback = feedback?.let { it.getBoundingClientRect().top + window.scrollY - topBar - SCROLL_MARGIN }
    val wanted = bottom + bar + SCROLL_MARGIN - window.innerHeight
    val target = if (keepFeedback == null) wanted else minOf(wanted, keepFeedback)
    if (target > window.scrollY) {
        val options: dynamic = js("({})")
        options.top = target
        options.behavior = "smooth"
        window.asDynamic().scrollTo(options)
    }
}

@Composable
private fun MarkIcon(mark: Mark) {
    when (mark) {
        Mark.RIGHT -> Span({ classes("goa-trivia-mark", "right") }) { Icon("check", IconSize.SMALL) }
        Mark.WRONG -> Span({ classes("goa-trivia-mark", "wrong") }) { Icon("close", IconSize.SMALL) }
        else -> Unit
    }
}

/** "6, right answer" / "3, your answer, wrong": the mark is part of what a screen reader reads. */
private fun withMark(spoken: String, mark: Mark): String = when (mark) {
    Mark.OPEN, Mark.OTHER -> spoken
    Mark.RIGHT -> "$spoken, right answer"
    Mark.WRONG -> "$spoken, your answer, wrong"
}

// ---- Summary ------------------------------------------------------------------------------------

/**
 * The end of a round: the points (a Challenge: right answers and time), the day's goal, the heroes whose decks moved,
 * the misses and what next. A Challenge's actions sit right under the score (the phone goes round the table).
 */
@Composable
private fun SummaryContent(
    state: TriviaQuizUiState.Summary,
    onPractise: () -> Unit,
    onPlayAgain: () -> Unit,
    onDone: () -> Unit,
    onLeaderboard: () -> Unit,
) {
    val onBoard = state.challenge?.finished == true && state.playerName != null
    val actionsFirst = state.challenge != null
    Div({ classes("goa-trivia-summary") }) {
        ScoreCard(state)
        if (actionsFirst) SummaryActions(state, onBoard, onPractise, onPlayAgain, onDone, onLeaderboard)
        state.daily?.let { DailyCard(it.right, it.goal, it.streak, state.goalMet) }
        if (state.gains.isNotEmpty()) {
            SectionHeader("Heroes")
            Div({ classes("goa-trivia-gains") }) { state.gains.forEach { GainRow(it) } }
        }
        if (state.misses.isNotEmpty()) {
            SectionHeader("Missed")
            Div({ classes("goa-trivia-misses") }) { state.misses.forEach { MissRow(it) } }
        }
        if (!actionsFirst) SummaryActions(state, onBoard, onPractise, onPlayAgain, onDone, onLeaderboard)
    }
}

@Composable
private fun SummaryActions(
    state: TriviaQuizUiState.Summary,
    onBoard: Boolean,
    onPractise: () -> Unit,
    onPlayAgain: () -> Unit,
    onDone: () -> Unit,
    onLeaderboard: () -> Unit,
) {
    Div({ classes("goa-trivia-actions") }) {
        if (onBoard) GoaButton("Leaderboard", onLeaderboard, icon = "trophy", block = true)
        when {
            state.canPractise -> {
                GoaButton(
                    "Practise the missed ones",
                    onPractise,
                    if (onBoard) ButtonKind.OUTLINED else ButtonKind.FILLED,
                    block = true,
                )
                GoaButton("Play again", onPlayAgain, ButtonKind.OUTLINED, block = true)
            }

            onBoard -> GoaButton("Play again", onPlayAgain, ButtonKind.OUTLINED, block = true)

            else -> GoaButton("Play again", onPlayAgain, block = true)
        }
        GoaButton("Done", onDone, ButtonKind.TEXT, block = true)
    }
}

private fun modeLabel(mode: QuizMode): String? = when (mode) {
    QuizMode.PRACTICE -> null
    QuizMode.TODAY -> "Today"
    QuizMode.SURVIVAL -> "Survival"
    QuizMode.CHALLENGE -> "Challenge"
}

@Composable
private fun ScoreCard(state: TriviaQuizUiState.Summary) {
    val challenge = state.challenge
    val survival = state.survival
    GoaCard {
        Div({ classes("goa-trivia-score") }) {
            P({ classes("t-label-large", "c-primary") }) {
                Text(
                    listOfNotNull(
                        modeLabel(state.mode),
                        TriviaText.playingAsLine(state.playerName),
                    ).joinToString(" · "),
                )
            }
            val right = if (state.asked == 0) "No questions answered" else "${state.correct} of ${state.asked} right"
            if (state.showsScore) {
                H2({
                    classes("goa-trivia-score-points")
                    attr("aria-label", "${TriviaText.count(state.score, "point")}, $right")
                }) {
                    Span({
                        classes("t-timer-small")
                        attr("aria-hidden", "true")
                    }) { Text(TriviaText.number(state.score)) }
                    Span({
                        classes("t-label-large", "c-variant")
                        attr("aria-hidden", "true")
                    }) { Text("points") }
                }
                P({ classes("t-title-medium") }) { Text(right) }
            } else {
                H2({ classes("t-headline-small") }) { Text(right) }
            }
            if (survival != null) {
                P({ classes("t-title-medium", "goa-trivia-standing") }) {
                    Text(
                        if (survival.newBest) {
                            "Level ${survival.level} · New best!"
                        } else {
                            "Level ${survival.level} · Best ${TriviaText.number(survival.best)}"
                        },
                    )
                }
            }
            P({
                classes("t-title-medium")
                if (challenge?.finished == true) classes("goa-trivia-standing")
                attr("aria-live", "polite")
            }) { TriviaText.challengeLine(state)?.let { Text(it) } }
            // Only what the score can't show: nothing answered, or progress left as it was.
            P({ classes("t-body-medium", "c-variant") }) {
                when {
                    state.asked == 0 -> "No answers to score."
                    !state.progressSaved -> "Progress not saved."
                    else -> null
                }?.let { Text(it) }
            }
            if (state.saveFailed) {
                P({
                    classes("t-body-medium", "c-error")
                    attr("role", "alert")
                }) { Text("This round couldn't be saved to the leaderboard.") }
            }
            if (state.asked > 0) {
                Div({ classes("goa-trivia-metrics") }) {
                    Metric("${state.bestStreak}", "Best streak")
                    if (challenge != null) {
                        Metric(
                            TriviaText.answerTime(challenge.answerMillis),
                            "Answer time",
                            "Answer time ${TriviaText.spokenAnswerTime(challenge.answerMillis)}",
                        )
                    }
                    if (state.progressSaved && state.learned > 0) {
                        Metric(
                            "+${state.learned}",
                            if (state.learned == 1) "number learned" else "numbers learned",
                            "${TriviaText.count(state.learned, "number")} learned this round",
                        )
                    }
                }
            }
        }
    }
}

/** The day's goal after this round: the ring, the right answers of the goal, the run of days. */
@Composable
private fun DailyCard(right: Int, goal: Int, streak: Int, goalMet: Boolean) {
    val spoken = buildString {
        append("Today: $right of $goal right answers")
        if (goalMet) append(", goal met")
        if (streak > 0) append(", ${TriviaText.count(streak, "day")} in a row")
    }
    GoaCard {
        Div({
            classes("goa-trivia-daily")
            if (goalMet) classes("met")
            attr("role", "group")
            attr("aria-label", spoken)
        }) {
            GoalRing(right, goal)
            Span({
                classes("goa-trivia-daily-text")
                attr("aria-hidden", "true")
            }) {
                Span({ classes("t-title-medium") }) { Text(if (goalMet) "Goal met" else "Today") }
                Span({ classes("t-numeric", "c-variant") }) { Text("$right / $goal") }
            }
            if (streak > 0) StreakBadge(streak)
        }
    }
}

/** A hero whose deck moved this round: learned before → after of the deck, and the medal (highlighted when new). */
@Composable
private fun GainRow(gain: HeroGainUi) {
    val medal = medalName(gain.medal)
    val spoken = buildString {
        append("${gain.name}: ${gain.before} to ${gain.after} of ${gain.total} learned")
        if (medal != null) append(if (gain.medalWon) ", $medal medal won" else ", $medal medal")
    }
    Div({
        classes("goa-trivia-gain", "goa-plate", "no-brackets")
        if (gain.medalWon) classes("won")
        attr("role", "group")
        attr("aria-label", spoken)
    }) {
        HeroMedallion(gain.portrait, MedallionSize.LARGE)
        Span({
            classes("goa-trivia-hero-body")
            attr("aria-hidden", "true")
        }) {
            Span({ classes("goa-trivia-hero-head") }) {
                Span({ classes("goa-trivia-hero-name", "t-title-medium") }) { Text(gain.name) }
                MedalIcon(gain.medal)
                if (gain.medalWon && medal != null) {
                    Span({
                        classes("goa-trivia-medal-won", "t-label-medium")
                    }) { Text(medal.replaceFirstChar { it.uppercase() }) }
                }
            }
            Span({ classes("t-numeric", "c-variant") }) {
                Text("${gain.before} → ${gain.after} / ${gain.total}")
            }
        }
    }
}

@Composable
private fun Metric(value: String, label: String, spoken: String = "$label $value") {
    Div({
        classes("goa-trivia-metric")
        attr("role", "group")
        attr("aria-label", spoken)
    }) {
        Span({
            classes("t-timer-small", "goa-trivia-metric-value")
            attr("aria-hidden", "true")
        }) { Text(value) }
        Span({
            classes("t-label-large", "c-variant")
            attr("aria-hidden", "true")
        }) { Text(label) }
    }
}

@Composable
private fun MissRow(miss: MissUi) {
    val other = miss.other
    val names = listOfNotNull(
        TriviaText.spokenOwned(miss.card),
        other?.let(TriviaText::spokenOwned),
    ).joinToString(" vs ")
    val times = if (miss.times > 1) ", missed ${miss.times} times" else ""
    GoaCard {
        Div({
            classes("goa-trivia-miss")
            attr("role", "group")
            attr("aria-label", "$names, ${miss.title}: you answered ${miss.yours}, the answer is ${miss.right}$times")
        }) {
            // Each card with its own hero: a duel's two cards are often from different heroes.
            MissCard(miss.card, showKind = other == null)
            if (other != null) {
                P({ classes("t-label-large", "c-variant") }) { Text("vs") }
                MissCard(other, showKind = false)
            }
            Div({
                classes("goa-trivia-miss-line")
                attr("aria-hidden", "true")
            }) {
                Span({ classes("t-label-large", "c-variant") }) { Text("${miss.title}:") }
                Span({ classes("goa-trivia-miss-value") }) {
                    MarkIcon(Mark.WRONG)
                    Span({ classes("t-numeric") }) { Text(miss.yours) }
                }
                Icon("arrow_forward", IconSize.SMALL)
                Span({ classes("goa-trivia-miss-value") }) {
                    MarkIcon(Mark.RIGHT)
                    Span({ classes("t-numeric") }) { Text(miss.right) }
                }
                if (miss.times > 1) Span({ classes("goa-trivia-times", "t-label-medium") }) { Text("×${miss.times}") }
            }
        }
    }
}

@Composable
private fun MissCard(card: TriviaCardUi, showKind: Boolean) {
    Div({ attr("aria-hidden", "true") }) {
        HeroLine(card, small = true)
        P({ classes("goa-trivia-card-name", "t-title-medium") }) { Text(card.name) }
        if (showKind) CardKindLine(card, showPrimary = false)
    }
}

private const val CHOICE_GRID = 4
private const val SCROLL_MARGIN = 16

private val RIGHT_BUZZ = arrayOf(20)
private val WRONG_BUZZ = arrayOf(30, 60, 30)
