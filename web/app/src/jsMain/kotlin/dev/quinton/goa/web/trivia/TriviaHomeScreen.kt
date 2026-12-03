package dev.quinton.goa.web.trivia

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.quinton.goa.core.data.TriviaProgressRepository
import dev.quinton.goa.core.data.trivia.HeroOption
import dev.quinton.goa.core.data.trivia.HeroProgressUi
import dev.quinton.goa.core.data.trivia.PlayingAsState
import dev.quinton.goa.core.data.trivia.TodayUi
import dev.quinton.goa.core.data.trivia.TriviaChallengeStart
import dev.quinton.goa.core.data.trivia.TriviaHomeAction
import dev.quinton.goa.core.data.trivia.TriviaHomeModel
import dev.quinton.goa.core.data.trivia.TriviaHomeUiState
import dev.quinton.goa.core.data.trivia.TriviaQuizRequest
import dev.quinton.goa.core.data.trivia.TriviaText
import dev.quinton.goa.core.domain.trivia.AnswerStyle
import dev.quinton.goa.core.domain.trivia.CardGroup
import dev.quinton.goa.core.domain.trivia.TriviaChallenge
import dev.quinton.goa.core.domain.trivia.TriviaConfig
import dev.quinton.goa.core.domain.trivia.TriviaEngine
import dev.quinton.goa.core.domain.trivia.TriviaStat
import dev.quinton.goa.web.LocalServices
import dev.quinton.goa.web.nav.Route
import dev.quinton.goa.web.ui.AlertDialog
import dev.quinton.goa.web.ui.BodyText
import dev.quinton.goa.web.ui.BottomSheet
import dev.quinton.goa.web.ui.ButtonKind
import dev.quinton.goa.web.ui.Chip
import dev.quinton.goa.web.ui.ChipRow
import dev.quinton.goa.web.ui.EmptyState
import dev.quinton.goa.web.ui.GoaButton
import dev.quinton.goa.web.ui.GoaCard
import dev.quinton.goa.web.ui.GuestAvatar
import dev.quinton.goa.web.ui.Icon
import dev.quinton.goa.web.ui.IconButton
import dev.quinton.goa.web.ui.IconLink
import dev.quinton.goa.web.ui.IconSize
import dev.quinton.goa.web.ui.ListRow
import dev.quinton.goa.web.ui.Load
import dev.quinton.goa.web.ui.LoadingState
import dev.quinton.goa.web.ui.PlayerAvatar
import dev.quinton.goa.web.ui.RowList
import dev.quinton.goa.web.ui.Screen
import dev.quinton.goa.web.ui.SectionHeader
import dev.quinton.goa.web.ui.Segmented
import dev.quinton.goa.web.ui.publishHeight
import dev.quinton.goa.web.ui.rememberLoad
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.web.attributes.ButtonType
import org.jetbrains.compose.web.attributes.InputType
import org.jetbrains.compose.web.attributes.disabled
import org.jetbrains.compose.web.attributes.maxLength
import org.jetbrains.compose.web.attributes.onSubmit
import org.jetbrains.compose.web.attributes.placeholder
import org.jetbrains.compose.web.attributes.type
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Form
import org.jetbrains.compose.web.dom.H3
import org.jetbrains.compose.web.dom.Input
import org.jetbrains.compose.web.dom.Label
import org.jetbrains.compose.web.dom.Li
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Ul

/** The quiz screen for a request of the shared trivia models. */
internal fun TriviaQuizRequest.toRoute() = Route.TriviaQuiz(config, factKeys, challenge, mode)

/** Why the Playing-as picker is open. */
private enum class PlayingAsPicker {
    /** "Playing as ▾": any active player or Guest. */
    CHOOSE,

    /** Challenge tapped while playing as Guest: a named player is needed, then the Challenge opens. */
    CHALLENGE,
}

/**
 * What the home starts: the day's practice, a Survival run on three lives (ADR-091), or the fixed, ranked
 * Challenge (ADR-032).
 */
private enum class TriviaMode(val label: String) { PRACTICE("Practice"), SURVIVAL("Survival"), CHALLENGE("Challenge") }

private sealed interface HomeSheet {
    data object More : HomeSheet

    data object Heroes : HomeSheet

    data class PlayingAs(val mode: PlayingAsPicker) : HomeSheet
}

/**
 * Card trivia (ADR-028, ADR-032, ADR-091): Practice, Survival or Challenge first, then who is playing. Practice leads
 * with the day (the goal, the streak and what the next session asks), then the overall progress, a quiz of the
 * player's own making and progress per hero; Survival and Challenge show their fixed rounds. The mode's one Start is
 * pinned at the bottom, the leaderboard on the top bar. The shared [TriviaHomeModel] (the phone's too) does the
 * work; [heroId] opens it on one hero (a hero page's "Learn the numbers"), its custom quiz open.
 */
@Composable
fun TriviaHomeScreen(heroId: String?) {
    val services = LocalServices.current
    val content = services.data.content
    val group = rememberTriviaGroup()
    var attempt by remember { mutableStateOf(0) }
    val scope = rememberScreenScope { services.messages.show("Couldn't save that. Try again.") }
    val model = remember(heroId, attempt) {
        TriviaHomeModel(
            scope,
            heroId,
            content.catalog,
            content.settings,
            content.triviaProgress,
            group.players,
            group.groups,
        )
    }
    val state by model.uiState.collectAsState()
    // Whether this browser can reach the group's players (W2's store): else rounds are Guest only.
    val playersReady = rememberLoad(Unit) { group.players.observePlayers().first() }.state !is Load.Failed
    var sheet by remember { mutableStateOf<HomeSheet?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(TriviaMode.PRACTICE) }
    val ready = state as? TriviaHomeUiState.Ready

    fun open(request: TriviaQuizRequest?) {
        request?.let { services.router.navigate(it.toRoute()) }
    }

    Screen("Card trivia", actions = {
        if (ready != null) {
            IconLink("trophy", "Leaderboard", Route.TriviaLeaderboard, extraClass = "collapsible")
            IconButton("more", "More options", onClick = { sheet = HomeSheet.More })
        }
    }) {
        when (val current = state) {
            TriviaHomeUiState.Loading -> LoadingState("Loading trivia")

            TriviaHomeUiState.Unavailable -> EmptyState(
                "trivia",
                "No heroes to quiz",
                "The hero data couldn't be read, so there are no card numbers to learn. Check the connection " +
                    "and try again.",
            ) { GoaButton("Try again", { attempt++ }, ButtonKind.TONAL) }

            is TriviaHomeUiState.Ready -> HomeContent(
                state = current,
                mode = mode,
                onMode = { mode = it },
                customOpenAtFirst = heroId != null,
                onAction = model::onAction,
                onStart = { open(model.startToday()) },
                onStartCustom = { open(model.start()) },
                onSurvival = { open(model.startSurvival()) },
                onStartHero = { open(model.startHero(it)) },
                onChooseHeroes = { sheet = HomeSheet.Heroes },
                onChoosePlayer = { sheet = HomeSheet.PlayingAs(PlayingAsPicker.CHOOSE) },
                onChallenge = {
                    // A Challenge goes on the board under a name: Guest picks one first.
                    when (val start = model.startChallenge()) {
                        is TriviaChallengeStart.Open -> open(start.request)
                        TriviaChallengeStart.PickPlayer -> sheet = HomeSheet.PlayingAs(PlayingAsPicker.CHALLENGE)
                        TriviaChallengeStart.NotReady -> Unit
                    }
                },
            )
        }
    }

    if (ready != null) {
        when (val open = sheet) {
            HomeSheet.More -> BottomSheet("More", onDismiss = { sheet = null }) {
                RowList {
                    ListRow("Leaderboard", leadingIcon = "trophy", route = Route.TriviaLeaderboard)
                    if (ready.stored.mastered + ready.stored.learning > 0) {
                        ListRow("Reset progress", leadingIcon = "restart", onClick = {
                            sheet = null
                            confirmReset = true
                        })
                    } else {
                        ListRow("Reset progress", subtitle = "Nothing learned yet", leadingIcon = "restart")
                    }
                }
            }

            HomeSheet.Heroes -> BottomSheet("Heroes to quiz", onDismiss = { sheet = null }) {
                HeroPickerContent(
                    options = ready.heroOptions,
                    selected = ready.setup.heroIds,
                    ownedOnly = ready.ownedOnly,
                    ownedCount = ready.ownedHeroCount,
                    onToggle = { model.onAction(TriviaHomeAction.ToggleHero(it)) },
                    onAll = { model.onAction(TriviaHomeAction.AllHeroes) },
                    onDone = { sheet = null },
                )
            }

            is HomeSheet.PlayingAs -> {
                val challenge = open.mode == PlayingAsPicker.CHALLENGE
                BottomSheet(
                    if (challenge) "Who's taking the Challenge?" else "Who's playing?",
                    onDismiss = { sheet = null },
                ) {
                    PlayingAsContent(
                        state = ready.playingAs,
                        challenge = challenge,
                        playersReady = playersReady,
                        onPick = { id ->
                            sheet = null
                            if (challenge) model.playAsAndChallenge(id, ::open) else model.playAs(id)
                        },
                        onAdd = { name ->
                            sheet = null
                            if (challenge) model.addPlayer(name, ::open) else model.addPlayer(name)
                        },
                    )
                }
            }

            null -> Unit
        }
    }
    if (ready != null && confirmReset) {
        val learned = ready.stored.mastered
        val learning = ready.stored.learning
        AlertDialog("Reset progress?", onDismiss = { confirmReset = false }, buttons = {
            GoaButton("Cancel", { confirmReset = false }, ButtonKind.TEXT)
            GoaButton("Reset", {
                confirmReset = false
                model.resetProgress()
            }, ButtonKind.DANGER)
        }) {
            Text(
                buildString {
                    append("This forgets ")
                    append(TriviaText.count(learned, "learned number"))
                    if (learning > 0) append(" and ${TriviaText.count(learning, "number")} you're still learning")
                    append(". Every card number starts again as new. This can't be undone.")
                },
            )
        }
    }
}

@Suppress("LongParameterList")
@Composable
private fun HomeContent(
    state: TriviaHomeUiState.Ready,
    mode: TriviaMode,
    onMode: (TriviaMode) -> Unit,
    customOpenAtFirst: Boolean,
    onAction: (TriviaHomeAction) -> Unit,
    onStart: () -> Unit,
    onStartCustom: () -> Unit,
    onSurvival: () -> Unit,
    onStartHero: (String) -> Unit,
    onChooseHeroes: () -> Unit,
    onChoosePlayer: () -> Unit,
    onChallenge: () -> Unit,
) {
    var customOpen by remember { mutableStateOf(customOpenAtFirst) }
    // A size container: the pinned bar's button goes full width on a narrow screen, as on Android.
    Div({ classes("goa-trivia-home") }) {
        Segmented("Mode", TriviaMode.entries, mode, { it.label }, onMode)
        PlayingAsRow(state.playingAs, mode, onChoosePlayer)
        when (mode) {
            TriviaMode.CHALLENGE -> ChallengeCard()

            TriviaMode.SURVIVAL -> SurvivalCard(state.survivalBest)

            TriviaMode.PRACTICE -> {
                TodayPlate(state.today, onStart)
                OverallCard(state)
                CustomQuizRow(state, customOpen) { customOpen = !customOpen }
                if (customOpen) {
                    SetupBlock(state, onAction, onChooseHeroes)
                    CustomStart(state, onStartCustom)
                }
                SectionHeader("By hero")
                Ul({ classes("goa-trivia-heroes") }) {
                    state.heroes.forEach { hero ->
                        Li { HeroProgressRow(hero, onClick = { onStartHero(hero.heroId) }) }
                    }
                }
            }
        }
        val start = when (mode) {
            TriviaMode.PRACTICE -> onStart
            TriviaMode.SURVIVAL -> onSurvival
            TriviaMode.CHALLENGE -> onChallenge
        }
        StartBar(mode, start)
    }
}

/**
 * The day (ADR-091): the goal as a ring that fills with right answers, the run of days it was met, and what the
 * next session asks (numbers whose rest is over, then new ones from the hero in focus). The whole plate starts it.
 */
@Composable
private fun TodayPlate(today: TodayUi, onStart: () -> Unit) {
    val goal = today.goal
    val session = when {
        today.size == 0 -> "All caught up"
        today.due == 0 -> "${today.fresh} new"
        today.fresh == 0 -> "${today.due} to review"
        else -> "${today.due} to review · ${today.fresh} new"
    }
    val spoken = buildString {
        append("Today: ${goal.right} of ${goal.goal} right answers")
        if (goal.streak > 0) append(", ${TriviaText.count(goal.streak, "day")} in a row")
        append(". Next: $session")
        today.focus?.let { append(" from ${it.name}") }
        append(". Start")
    }
    Button({
        type(ButtonType.Button)
        classes("goa-trivia-today", "goa-plate")
        attr("aria-label", spoken)
        onClick { onStart() }
    }) {
        GoalRing(goal.right, goal.goal)
        Span({ classes("goa-trivia-today-text") }) {
            Span({ classes("t-section-head") }) { Text("Today") }
            Span({ classes("t-title-medium") }) { Text(session) }
            today.focus?.let { hero ->
                Span({ classes("goa-trivia-heroline") }) {
                    HeroMedallion(hero.portrait, MedallionSize.SMALL)
                    Span({ classes("t-body-medium", "c-variant") }) { Text(hero.name) }
                }
            }
        }
        if (goal.streak > 0) StreakBadge(goal.streak)
    }
}

/** Survival (ADR-091) as it is: three lives, and the best run on this device once there is one. */
@Composable
private fun SurvivalCard(best: Int) {
    GoaCard {
        Div({
            classes("goa-trivia-survival")
            attr("role", "group")
            attr(
                "aria-label",
                "Survival: three lives, the cards get tougher every level" +
                    if (best > 0) ". Best ${TriviaText.number(best)} points" else "",
            )
        }) {
            Span({
                classes("goa-trivia-lives", "big")
                attr("aria-hidden", "true")
            }) {
                repeat(TriviaEngine.SURVIVAL_LIVES) { Span({ classes("goa-trivia-life", "left") }) { Icon("heart") } }
            }
            P({
                classes("t-headline-small")
                attr("aria-hidden", "true")
            }) { Text("Three lives, tougher every level") }
            if (best > 0) {
                Div({
                    classes("goa-trivia-metric")
                    attr("aria-hidden", "true")
                }) {
                    Span({ classes("t-timer-small", "goa-trivia-metric-value") }) { Text(TriviaText.number(best)) }
                    Span({ classes("t-label-large", "c-variant") }) { Text("Best") }
                }
            }
        }
    }
}

/** The Challenge as it is: the same round for everyone, ranked. */
@Composable
private fun ChallengeCard() {
    GoaCard {
        Div({ classes("goa-trivia-overall") }) {
            P({ classes("t-headline-small") }) { Text("${TriviaChallenge.QUESTIONS} questions on every hero") }
        }
    }
}

/**
 * A quiz of the player's own making folded into one row: "Custom quiz" and what is set; a tap opens the setup
 * under it (and closes it again).
 */
@Composable
private fun CustomQuizRow(state: TriviaHomeUiState.Ready, open: Boolean, onToggle: () -> Unit) {
    val summary = quizSummary(state)
    Button({
        type(ButtonType.Button)
        classes("goa-trivia-scope", "goa-plate", "goa-trivia-custom")
        attr("aria-expanded", open.toString())
        attr("aria-label", "Custom quiz: $summary")
        onClick { onToggle() }
    }) {
        Span({ classes("goa-trivia-scope-text") }) {
            Span({ classes("t-title-medium") }) { Text("Custom quiz") }
            Span({ classes("t-body-small", "c-variant") }) { Text(summary) }
        }
        Span({ classes("goa-trivia-chevron") }) { Icon(if (open) "chevron_up" else "chevron_down", IconSize.SMALL) }
    }
}

/** "All heroes · all numbers · all cards · 4 choices · 10 questions": the setup in one line of words. */
private fun quizSummary(state: TriviaHomeUiState.Ready): String {
    val setup = state.setup
    val names = state.selectedHeroNames
    val heroes = when {
        names.isEmpty() -> if (state.ownedOnly) "All heroes you own" else "All heroes"
        names.size <= 2 -> names.joinToString(", ")
        else -> "${names.take(2).joinToString(", ")} +${names.size - 2}"
    }
    val numbers = if (setup.stats.size == TriviaStat.entries.size) {
        "all numbers"
    } else {
        TriviaStat.entries.filter { it in setup.stats }.joinToString(", ") { TriviaText.stat(it) }
    }
    val cards = if (setup.groups.size == CardGroup.entries.size) {
        "all cards"
    } else {
        CardGroup.entries.filter { it in setup.groups }.joinToString(", ") { TriviaText.group(it) }
    }
    val answers = when (setup.answerStyle) {
        AnswerStyle.CHOICES -> "4 choices"
        AnswerStyle.RECALL -> "recall"
        AnswerStyle.ADAPTIVE -> "adaptive"
    }
    val length = if (setup.length == TriviaConfig.ENDLESS) "endless" else "${setup.length} questions"
    return listOf(heroes, numbers, cards, answers, length).joinToString(" · ")
}

/** The custom quiz's own Start, under its setup, with the live count or why it is off. */
@Composable
private fun CustomStart(state: TriviaHomeUiState.Ready, onStart: () -> Unit) {
    val note = TriviaText.startNote(state)
    Div({ classes("goa-trivia-custom-start") }) {
        P({
            classes("t-numeric", "c-variant")
            attr("aria-live", "polite")
        }) {
            Text(
                "${TriviaText.count(state.selection.total, "number")} · " +
                    "${TriviaText.number(state.selection.mastered)} learned",
            )
        }
        if (note != null) {
            P({ classes("t-body-medium", if (state.canStart) "c-variant" else "c-error") }) { Text(note) }
        }
        GoaButton("Start custom quiz", onStart, ButtonKind.OUTLINED, enabled = state.canStart, block = true)
    }
}

/**
 * "Playing as Sam ▾" with the player's crest; the line under it says whether the rounds go on the
 * leaderboard, and a note when the player isn't this device's "You" (whose learning progress this is).
 */
@Composable
private fun PlayingAsRow(playing: PlayingAsState, mode: TriviaMode, onClick: () -> Unit) {
    val player = playing.player
    val name = player?.name ?: "Guest"
    val isMe = player != null && player.id == playing.me?.id
    val subtitle = when {
        mode == TriviaMode.CHALLENGE && playing.isGuest -> "Choose a player: a Challenge is ranked by name"
        mode == TriviaMode.CHALLENGE -> "Ranked on the Challenge leaderboard"
        playing.isGuest -> "Practice only · unranked"
        else -> "Rounds count on the Practice leaderboard"
    }
    Button({
        type(ButtonType.Button)
        classes("goa-trivia-playing", "goa-plate")
        attr("aria-label", "Playing as $name" + (if (isMe) ", you" else "") + ", $subtitle. Change who's playing")
        onClick { onClick() }
    }) {
        PlayingAvatar(player)
        Span({ classes("goa-trivia-playing-text") }) {
            Span({ classes("goa-trivia-playing-name") }) {
                Span({ classes("t-title-medium") }) {
                    Text("Playing as $name")
                    Span({ classes("goa-trivia-caret") }) { Text(" ▾") }
                }
                if (isMe) YouTag()
            }
            Span({ classes("t-body-small", "c-variant") }) { Text(subtitle) }
        }
    }
    TriviaText.playingAsNote(playing)?.let { note ->
        P({ classes("goa-trivia-note", "t-body-small", "c-variant") }) { Text(note) }
    }
}

@Composable
private fun OverallCard(state: TriviaHomeUiState.Ready) {
    val overall = state.overall
    GoaCard {
        Div({ classes("goa-trivia-overall") }) {
            P({ classes("t-headline-small") }) {
                Text("${TriviaText.number(overall.mastered)} of ${TriviaText.count(overall.total, "number")} learned")
            }
            MasteryBar(overall)
            MasteryLegend(overall)
        }
    }
}

@Composable
private fun SetupBlock(
    state: TriviaHomeUiState.Ready,
    onAction: (TriviaHomeAction) -> Unit,
    onChooseHeroes: () -> Unit,
) {
    val setup = state.setup
    Div({ classes("goa-trivia-setup") }) {
        SetupGroup("Heroes") { HeroScopeRow(state, onChooseHeroes) }
        SetupGroup("Numbers") {
            ChipRow(wrap = true) {
                TriviaStat.entries.forEach { stat ->
                    Chip(TriviaText.stat(stat), stat in setup.stats, { onAction(TriviaHomeAction.ToggleStat(stat)) })
                }
            }
        }
        SetupGroup("Cards") {
            ChipRow(wrap = true) {
                CardGroup.entries.forEach { group ->
                    Chip(
                        TriviaText.group(group),
                        group in setup.groups,
                        { onAction(TriviaHomeAction.ToggleGroup(group)) },
                    )
                }
            }
        }
        SetupGroup("Answer with") {
            ChipRow(wrap = true) {
                Chip("4 choices", setup.answerStyle == AnswerStyle.CHOICES, {
                    onAction(TriviaHomeAction.SetAnswerStyle(AnswerStyle.CHOICES))
                })
                Chip("Recall", setup.answerStyle == AnswerStyle.RECALL, {
                    onAction(TriviaHomeAction.SetAnswerStyle(AnswerStyle.RECALL))
                })
                // Four choices for a new number, recall once it is half learned.
                Chip("Adaptive", setup.answerStyle == AnswerStyle.ADAPTIVE, {
                    onAction(TriviaHomeAction.SetAnswerStyle(AnswerStyle.ADAPTIVE))
                })
            }
        }
        SetupGroup("Questions") {
            ChipRow(wrap = true) {
                TriviaConfig.LENGTHS.forEach { length ->
                    Chip(TriviaText.length(length), setup.length == length, {
                        onAction(TriviaHomeAction.SetLength(length))
                    })
                }
            }
        }
        SwitchRow("Mixed questions", setup.duels) { onAction(TriviaHomeAction.SetDuels(it)) }
        SwitchRow("Auto-next", setup.autoNext) { onAction(TriviaHomeAction.SetAutoNext(it)) }
    }
}

@Composable
private fun SetupGroup(label: String, content: @Composable () -> Unit) {
    Div({ classes("goa-trivia-setup-group") }) {
        H3({ classes("t-title-small") }) { Text(label) }
        content()
    }
}

@Composable
private fun HeroScopeRow(state: TriviaHomeUiState.Ready, onChooseHeroes: () -> Unit) {
    val names = state.selectedHeroNames
    val summary = when {
        names.isEmpty() -> if (state.ownedOnly) "All heroes you own" else "All heroes"
        names.size <= 2 -> names.joinToString(", ")
        else -> "${names.take(2).joinToString(", ")} +${names.size - 2}"
    }
    // All heroes = the owned ones; the options also list a chosen hero outside them.
    val count = if (names.isEmpty()) state.ownedHeroCount else names.size
    Button({
        type(ButtonType.Button)
        classes("goa-trivia-scope", "goa-plate")
        attr("aria-label", "Heroes: $summary, ${TriviaText.count(count, "hero", "heroes")}. Choose")
        onClick { onChooseHeroes() }
    }) {
        Span({ classes("goa-trivia-scope-text") }) {
            Span({ classes("t-body-large") }) { Text(summary) }
            Span({ classes("t-body-small", "c-variant") }) { Text(TriviaText.count(count, "hero", "heroes")) }
        }
        Span({ classes("t-label-large", "c-primary") }) { Text("Choose") }
    }
}

/** A named switch of the setup: the name says what it does when on. */
@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Button({
        type(ButtonType.Button)
        classes("goa-trivia-switch-row")
        attr("role", "switch")
        attr("aria-checked", checked.toString())
        onClick { onChange(!checked) }
    }) {
        Span({ classes("goa-trivia-switch-text") }) {
            Span({ classes("t-title-small") }) { Text(label) }
        }
        Span({
            classes("goa-trivia-switch")
            attr("aria-hidden", "true")
        })
    }
}

/** The bar pinned under the list: the chosen mode's one Start, full width (capped when wide). */
@Composable
private fun StartBar(mode: TriviaMode, onStart: () -> Unit) {
    Div({
        classes("goa-trivia-startbar", "goa-plate", "no-brackets")
        publishHeight("--pinned-footer")
    }) {
        Div({ classes("goa-trivia-startbar-buttons") }) {
            when (mode) {
                TriviaMode.PRACTICE -> GoaButton("Start practice", onStart, icon = "play")
                TriviaMode.SURVIVAL -> GoaButton("Start survival", onStart, icon = "heart")
                TriviaMode.CHALLENGE -> GoaButton("Start challenge", onStart, icon = "bolt")
            }
        }
    }
}

@Composable
private fun HeroProgressRow(hero: HeroProgressUi, onClick: () -> Unit) {
    val p = hero.progress
    val canQuiz = p.total > 0
    val medal = medalName(hero.medal)
    val spoken = buildString {
        append("Practise ${hero.name}")
        append(TriviaText.spokenUnverified(hero.verified))
        append(", ${p.mastered} of ${TriviaText.count(p.total, "number")} learned")
        if (p.learning > 0) append(", ${p.learning} learning")
        medal?.let { append(", $it medal") }
        if (hero.due > 0) append(", ${hero.due} to review")
    }
    // Only what the figure and the bar can't show: numbers still being learned and those due again.
    val detail = listOfNotNull(
        "${TriviaText.number(p.learning)} learning".takeIf { p.learning > 0 },
        "${TriviaText.number(hero.due)} to review".takeIf { hero.due > 0 },
    ).joinToString(" · ")
    Button({
        type(ButtonType.Button)
        classes("goa-trivia-hero-row", "goa-plate", "no-brackets")
        attr("aria-label", spoken)
        if (!canQuiz) disabled()
        onClick { onClick() }
    }) {
        HeroMedallion(hero.portrait)
        Span({ classes("goa-trivia-hero-body") }) {
            Span({ classes("goa-trivia-hero-head") }) {
                MedalIcon(hero.medal)
                Span({ classes("goa-trivia-hero-name", "t-title-medium") }) { Text(hero.name) }
                if (!hero.verified) UnverifiedBadge()
                Span({ classes("t-numeric", "c-variant") }) { Text("${p.mastered}/${p.total}") }
            }
            MasteryBar(p, thin = true)
            if (detail.isNotEmpty()) {
                Span({ classes("t-body-small", "c-variant") }) { Text(detail) }
            }
        }
        if (canQuiz) Icon("chevron_right", IconSize.SMALL)
    }
}

/**
 * Who plays the next rounds: active players (this device's "You" first), Guest (not for the
 * Challenge) and an "Add" field, never a dead end when the group is empty.
 */
@Composable
private fun PlayingAsContent(
    state: PlayingAsState,
    challenge: Boolean,
    playersReady: Boolean,
    onPick: (String) -> Unit,
    onAdd: (String) -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    BodyText(
        if (challenge) {
            "Challenge scores go on the leaderboard under a player's name."
        } else {
            "Rounds played as a player go on the leaderboard. Guest rounds aren't recorded."
        },
        "t-body-small",
    )
    if (!playersReady) {
        P({ classes("t-body-medium", "c-error") }) {
            Text("This browser can't read the group's players right now, so rounds are played as Guest.")
        }
    }
    Div({
        classes("goa-trivia-picks")
        attr("role", "radiogroup")
        attr("aria-label", "Playing as")
    }) {
        state.players.forEach { player ->
            PickRow(
                selected = !challenge && player.id == state.player?.id,
                title = player.name,
                subtitle = null,
                isMe = player.id == state.me?.id,
                onClick = { onPick(player.id) },
            ) { PlayerAvatar(player) }
        }
        if (!challenge) {
            PickRow(
                selected = state.isGuest,
                title = "Guest",
                subtitle = "Not on the leaderboard",
                isMe = false,
                onClick = { onPick(TriviaProgressRepository.GUEST) },
            ) { GuestAvatar() }
        }
    }
    if (playersReady) {
        Form(attrs = {
            classes("goa-trivia-add")
            onSubmit { event ->
                event.preventDefault()
                if (newName.isNotBlank()) {
                    onAdd(newName)
                    newName = ""
                }
            }
        }) {
            Label(forId = "trivia-add-player", attrs = { classes("t-label-large") }) {
                Text(if (state.players.isEmpty()) "Name of the first player" else "Someone missing? Add them")
            }
            Div({ classes("goa-trivia-add-row") }) {
                Input(InputType.Text) {
                    id("trivia-add-player")
                    classes("goa-trivia-input")
                    value(newName)
                    maxLength(TriviaHomeModel.MAX_NAME_LENGTH)
                    placeholder("Name")
                    attr("autocapitalize", "words")
                    attr("autocomplete", "off")
                    attr("enterkeyhint", "done")
                    onInput { newName = it.value.take(TriviaHomeModel.MAX_NAME_LENGTH) }
                }
                Button({
                    type(ButtonType.Submit)
                    classes("goa-button", "tonal")
                    if (newName.isBlank()) disabled()
                }) {
                    Icon("person_add", IconSize.SMALL)
                    Text("Add")
                }
            }
        }
    }
}

@Composable
private fun PickRow(
    selected: Boolean,
    title: String,
    subtitle: String?,
    isMe: Boolean,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
) {
    Button({
        type(ButtonType.Button)
        classes("goa-trivia-pick")
        attr("role", "radio")
        attr("aria-checked", selected.toString())
        attr("aria-label", listOfNotNull(title, "you".takeIf { isMe }, subtitle).joinToString(", "))
        onClick { onClick() }
    }) {
        leading()
        Span({ classes("goa-trivia-pick-text") }) {
            Span({ classes("goa-trivia-pick-title") }) {
                Span({ classes("t-title-medium") }) { Text(title) }
                if (isMe) YouTag()
            }
            subtitle?.let { Span({ classes("t-body-small", "c-variant") }) { Text(it) } }
        }
        Span({
            classes("goa-trivia-radio")
            attr("aria-hidden", "true")
        })
    }
}

/**
 * Pick the heroes to quiz: all of them, or any you choose; changes apply as you tap. [options] are
 * the owned heroes plus any chosen hero outside them, so "All heroes" counts [ownedCount].
 */
@Composable
private fun HeroPickerContent(
    options: List<HeroOption>,
    selected: List<String>,
    ownedOnly: Boolean,
    ownedCount: Int,
    onToggle: (String) -> Unit,
    onAll: () -> Unit,
    onDone: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val trimmed = query.trim()
    val shown = options.filter { option ->
        trimmed.isEmpty() ||
            option.name.contains(trimmed, ignoreCase = true) ||
            option.title?.contains(trimmed, ignoreCase = true) == true
    }
    Div({ classes("goa-trivia-picker-head") }) {
        P({ classes("t-body-small", "c-variant") }) {
            Text(
                if (selected.isEmpty()) "All heroes" else TriviaText.count(selected.size, "hero", "heroes") + " chosen",
            )
        }
        GoaButton("Done", onDone, ButtonKind.TEXT)
    }
    Input(InputType.Search) {
        classes("goa-trivia-input", "search")
        value(query)
        placeholder("Search heroes")
        attr("aria-label", "Search heroes")
        attr("enterkeyhint", "search")
        onInput { query = it.value }
    }
    Div({ classes("goa-trivia-picks") }) {
        if (trimmed.isEmpty()) {
            CheckRow(
                checked = selected.isEmpty(),
                title = "All heroes",
                subtitle = if (ownedOnly) {
                    "The ${TriviaText.count(ownedCount, "hero", "heroes")} you own (Settings)"
                } else {
                    "Every hero, $ownedCount in all"
                },
                verified = true,
                onClick = { if (selected.isNotEmpty()) onAll() },
            ) {
                Span({ classes("goa-trivia-all-icon") }) { Icon("nav_heroes") }
            }
        }
        shown.forEach { option ->
            CheckRow(
                checked = option.heroId in selected,
                title = option.name,
                subtitle = option.title,
                verified = option.verified,
                onClick = { onToggle(option.heroId) },
            ) { HeroMedallion(option.portrait) }
        }
        if (shown.isEmpty()) {
            BodyText("No hero matches “$trimmed”.", "t-body-medium")
        }
    }
}

@Composable
private fun CheckRow(
    checked: Boolean,
    title: String,
    subtitle: String?,
    verified: Boolean,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
) {
    Button({
        type(ButtonType.Button)
        classes("goa-trivia-pick")
        attr("role", "checkbox")
        attr("aria-checked", checked.toString())
        onClick { onClick() }
    }) {
        leading()
        Span({ classes("goa-trivia-pick-text") }) {
            Span({ classes("goa-trivia-pick-title") }) {
                Span({ classes("t-title-medium") }) { Text(title) }
                if (!verified) UnverifiedBadge()
            }
            subtitle?.let { Span({ classes("t-body-small", "c-variant") }) { Text(it) } }
        }
        Span({
            classes("goa-trivia-check")
            attr("aria-hidden", "true")
        }) { if (checked) Icon("check", IconSize.SMALL) }
    }
}
