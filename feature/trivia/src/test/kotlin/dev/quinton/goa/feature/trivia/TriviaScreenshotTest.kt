package dev.quinton.goa.feature.trivia

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.quinton.goa.core.data.EditClock
import dev.quinton.goa.core.data.GroupState
import dev.quinton.goa.core.data.TriviaProgressRepository
import dev.quinton.goa.core.data.trivia.HeroOption
import dev.quinton.goa.core.data.trivia.PlayingAsState
import dev.quinton.goa.core.data.trivia.QuizQuestionUi
import dev.quinton.goa.core.data.trivia.TriviaQuizRequest
import dev.quinton.goa.core.data.trivia.TriviaQuizUiState
import dev.quinton.goa.core.data.trivia.TriviaText
import dev.quinton.goa.core.data.trivia.playingAs
import dev.quinton.goa.core.data.trivia.triviaDay
import dev.quinton.goa.core.designsystem.theme.GoaTheme
import dev.quinton.goa.core.domain.trivia.AnswerStyle
import dev.quinton.goa.core.domain.trivia.CardGroup
import dev.quinton.goa.core.domain.trivia.DuelPick
import dev.quinton.goa.core.domain.trivia.FactProgress
import dev.quinton.goa.core.domain.trivia.TriviaAnswer
import dev.quinton.goa.core.domain.trivia.TriviaConfig
import dev.quinton.goa.core.domain.trivia.TriviaFact
import dev.quinton.goa.core.domain.trivia.TriviaFacts
import dev.quinton.goa.core.domain.trivia.TriviaMastery
import dev.quinton.goa.core.domain.trivia.TriviaStat
import dev.quinton.goa.core.domain.trivia.TriviaStats
import dev.quinton.goa.core.model.catalog.Catalog
import dev.quinton.goa.core.model.settings.ThemeMode
import dev.quinton.goa.core.navigation.TriviaQuizRoute
import dev.quinton.goa.core.testing.FakeCatalogRepository
import dev.quinton.goa.core.testing.FakeGroupRepository
import dev.quinton.goa.core.testing.FakePlayerRepository
import dev.quinton.goa.core.testing.FakeSettingsRepository
import dev.quinton.goa.core.testing.FakeTriviaProgressRepository
import dev.quinton.goa.core.testing.FakeTriviaRoundRepository
import dev.quinton.goa.core.testing.rightAnswer
import dev.quinton.goa.core.testing.wrongAnswer
import dev.quinton.goa.feature.trivia.home.HeroPickerContent
import dev.quinton.goa.feature.trivia.home.PlayingAsContent
import dev.quinton.goa.feature.trivia.home.PlayingAsPicker
import dev.quinton.goa.feature.trivia.home.TriviaHomeScreen
import dev.quinton.goa.feature.trivia.home.TriviaHomeViewModel
import dev.quinton.goa.feature.trivia.home.TriviaMode
import dev.quinton.goa.feature.trivia.quiz.TriviaQuizScreen
import dev.quinton.goa.feature.trivia.quiz.TriviaQuizViewModel
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Real bundled heroes, card numbers and card scans. The quiz runs on the real engine with a fixed
 * seed, so every capture shows the same question.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class TriviaScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val catalog = bundledCatalog

    @Before fun images() = BundledImages.install(ApplicationProvider.getApplicationContext())

    private fun capture(
        mode: ThemeMode,
        fontScale: Float = 1f,
        before: () -> Unit = {
        },
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                GoaTheme(themeMode = mode) { content() }
            }
        }
        compose.waitForIdle()
        before()
        settle()
        compose.onRoot().captureRoboImage()
    }

    /** Idle, with every card scan loaded and the answer scrolled into view after it. */
    private fun settle() {
        compose.waitForIdle()
        compose.waitUntil(IMAGE_TIMEOUT_MS) { BundledImages.idle }
        compose.waitForIdle()
    }

    // ---- Home -----------------------------------------------------------------------------

    /** Some practice behind: Arien fully learned, Brogan part learned and part learning. */
    private fun practised(): Map<String, FactProgress> {
        val arien = TriviaFacts.of(catalog.hero("arien")!!)
        val brogan = TriviaFacts.of(catalog.hero("brogan")!!)
        val dodger = TriviaFacts.of(catalog.hero("dodger")!!)
        fun List<TriviaFact>.at(box: Int) = associate { it.key to FactProgress(it.value, it.plus, box = box) }
        return arien.at(TriviaMastery.MASTERED_BOX) +
            brogan.take(30).at(TriviaMastery.MASTERED_BOX) +
            brogan.drop(30).take(25).at(1) +
            dodger.take(12).at(2)
    }

    private fun homeViewModel(
        config: TriviaConfig? = null,
        heroId: String? = null,
        playingAs: String? = null,
        me: String? = null,
    ) = TriviaHomeViewModel(
        heroId,
        FakeCatalogRepository(catalog),
        FakeSettingsRepository(),
        FakeTriviaProgressRepository(practised(), config, playingAs),
        FakePlayerRepository(ScreenshotPlayers.all),
        FakeGroupRepository(GroupState(null, "this-phone", null, me, emptyList(), null)),
        Dispatchers.Main,
    )

    @Composable
    private fun Home(vm: TriviaHomeViewModel, mode: TriviaMode = TriviaMode.PRACTICE) {
        val state by vm.uiState.collectAsState()
        TriviaHomeScreen(
            state,
            onAction = vm::onAction,
            onStart = {},
            onStartHero = {},
            onReset = {},
            onBack = {},
            initialMode = mode,
        )
    }

    @Test fun homeDark() = capture(ThemeMode.DARK) { Home(homeViewModel()) }

    @Test fun homeLight() = capture(ThemeMode.LIGHT) { Home(homeViewModel()) }

    @Test fun homeDarkFontScale2() = capture(ThemeMode.DARK, 2f) { Home(homeViewModel()) }

    /** The pinned Start bar at the smallest width and largest text still leaves room for the list. */
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    @Test
    fun homeW384DarkFontScale2() = capture(ThemeMode.DARK, 2f) { Home(homeViewModel()) }

    /** Landscape: the Start bar lays its line and button side by side. */
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    @Test
    fun homeLandscapeDark() = capture(ThemeMode.DARK) { Home(homeViewModel()) }

    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    @Test
    fun homeFromHeroPageW384Dark() = capture(ThemeMode.DARK) {
        Home(homeViewModel(TriviaConfig(stats = setOf(TriviaStat.INITIATIVE, TriviaStat.ATTACK)), heroId = "brogan"))
    }

    /** The per-hero list further down. */
    @Test
    fun homeHeroesDark() = capture(
        ThemeMode.DARK,
        before = { compose.onNode(hasScrollAction()).performScrollToKey("heroes-title") },
    ) { Home(homeViewModel()) }

    /** No Ultimate prints Initiative: Start is off and the pinned bar says why. */
    @Test
    fun homeNothingToAskDark() = capture(ThemeMode.DARK) {
        Home(homeViewModel(TriviaConfig(stats = setOf(TriviaStat.INITIATIVE), groups = setOf(CardGroup.ULTIMATE))))
    }

    // ---- Playing as and the Challenge (ADR-032) -------------------------------------------

    /** Challenge chosen as Guest: the fixed round, and the row asks for a player (Start asks too). */
    @Test
    fun homeChallengeDark() = capture(ThemeMode.DARK) { Home(homeViewModel(), TriviaMode.CHALLENGE) }

    /** Challenge chosen as Sam: ranked under his name. */
    @Test
    fun homeChallengePlayerLight() =
        capture(ThemeMode.LIGHT) { Home(homeViewModel(playingAs = "sam", me = "ann"), TriviaMode.CHALLENGE) }

    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    @Test
    fun homeChallengeW384DarkFontScale2() =
        capture(ThemeMode.DARK, 2f) { Home(homeViewModel(playingAs = "sam", me = "ann"), TriviaMode.CHALLENGE) }

    /** Sam plays on Ann's phone: the note says whose progress this is. */
    @Test
    fun homePlayingAsOtherDark() = capture(ThemeMode.DARK) { Home(homeViewModel(playingAs = "sam", me = "ann")) }

    @Test
    fun homePlayingAsOtherLight() = capture(ThemeMode.LIGHT) { Home(homeViewModel(playingAs = "sam", me = "ann")) }

    /** The largest text at the smallest width: the bar's two buttons stack. */
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    @Test
    fun homePlayingAsOtherW384DarkFontScale2() =
        capture(ThemeMode.DARK, 2f) { Home(homeViewModel(playingAs = "sam", me = "ann")) }

    /** Font scale 1.3 at 384 dp: the button labels are measured, so they stack rather than clip. */
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    @Test
    fun homeW384DarkFontScale13() = capture(ThemeMode.DARK, 1.3f) { Home(homeViewModel(playingAs = "sam", me = "ann")) }

    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    @Test
    fun homeW384LightFontScale115() = capture(ThemeMode.LIGHT, 1.15f) { Home(homeViewModel(me = "ann")) }

    /** Playing as this phone's own player: the You tag, no note. */
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    @Test
    fun homePlayingAsYouLandscapeDark() = capture(ThemeMode.DARK) { Home(homeViewModel(me = "ann")) }

    @Composable
    private fun Picker(mode: PlayingAsPicker, playingAs: String? = "sam", me: String? = "ann") {
        val state = PlayingAsState.resolve(
            playingAs,
            ScreenshotPlayers.all.firstOrNull {
                it.id == me
            },
            ScreenshotPlayers.all,
        )
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            PlayingAsContent(state, mode, onPick = {}, onAdd = {})
        }
    }

    @Test fun playingAsPickerDark() = capture(ThemeMode.DARK) { Picker(PlayingAsPicker.CHOOSE) }

    @Test fun playingAsPickerLight() = capture(ThemeMode.LIGHT) { Picker(PlayingAsPicker.CHOOSE, playingAs = null) }

    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    @Test
    fun playingAsPickerW384DarkFontScale2() = capture(ThemeMode.DARK, 2f) { Picker(PlayingAsPicker.CHOOSE) }

    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    @Test
    fun playingAsPickerLandscapeDark() = capture(ThemeMode.DARK) { Picker(PlayingAsPicker.CHOOSE) }

    /** Challenge tapped as Guest: pick a named player (no Guest row). */
    @Test
    fun playingAsPickerChallengeDark() =
        capture(ThemeMode.DARK) { Picker(PlayingAsPicker.CHALLENGE, playingAs = TriviaProgressRepository.GUEST) }

    /** A fresh phone: nobody to pick yet, the add field asks for the first name. */
    @Test
    fun playingAsPickerNoPlayersDark() = capture(ThemeMode.DARK) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            PlayingAsContent(PlayingAsState.GUEST_ONLY, PlayingAsPicker.CHOOSE, onPick = {}, onAdd = {})
        }
    }

    @Test
    fun heroPickerDark() = capture(ThemeMode.DARK) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            HeroPickerContent(
                options = catalog.heroes.sortedBy { it.name }
                    .map { HeroOption(it.id, it.name, it.title, it.portrait, it.verified) },
                selected = listOf("arien", "brogan"),
                ownedOnly = false,
                ownedCount = catalog.heroes.size,
                onToggle = {},
                onAll = {},
                onDone = {},
            )
        }
    }

    // ---- Quiz -----------------------------------------------------------------------------

    private fun quizViewModel(
        config: TriviaConfig,
        seed: Int = 7,
        factKeys: List<String> = emptyList(),
        data: Catalog = catalog,
        mode: String = "",
        stats: TriviaStats = TriviaStats(),
    ) = TriviaQuizViewModel(
        TriviaQuizRoute(TriviaText.encode(config), factKeys, mode = mode),
        FakeCatalogRepository(data),
        FakeSettingsRepository(),
        FakeTriviaProgressRepository(practised(), stats = stats),
        FakePlayerRepository(),
        FakeGroupRepository(),
        FakeTriviaRoundRepository(),
        // A day long after the practice above, so all of it is due again.
        EditClock { QUIZ_NOW },
        Random(seed),
        autoNextMillis = 0,
        timed = false,
    )

    @Composable
    private fun Quiz(vm: TriviaQuizViewModel, confirmLeave: Boolean = false) {
        val state by vm.uiState.collectAsState()
        TriviaQuizScreen(
            state,
            onAnswer = vm::answer,
            onNext = vm::next,
            onStop = vm::stop,
            onPractise = {},
            onPlayAgain = vm::playAgain,
            onDone = {},
            onBack = {},
            initialConfirmLeave = confirmLeave,
        )
    }

    private fun TriviaQuizViewModel.playing() = uiState.value as TriviaQuizUiState.Playing

    private fun TriviaQuizViewModel.answerRight() = answer(playing().question.rightAnswer())

    private fun TriviaQuizViewModel.answerWrong() = answer(playing().question.wrongAnswer())

    /** Answers right until a duel is on screen. */
    private fun TriviaQuizViewModel.untilDuel() {
        repeat(MAX_STEPS) {
            if (playing().question is QuizQuestionUi.Duel) return
            answerRight()
            next()
        }
        error("no duel in $MAX_STEPS questions")
    }

    /** Answers right until a question of kind [T] is on screen. */
    private inline fun <reified T : QuizQuestionUi> TriviaQuizViewModel.until() {
        repeat(MAX_STEPS) {
            if (playing().question is T) return
            answerRight()
            next()
        }
        error("no ${T::class.simpleName} in $MAX_STEPS questions")
    }

    private val choices = TriviaConfig(heroIds = listOf("arien"), duels = false)

    /** Every hero, every kind of question. */
    private val mixed = TriviaConfig(length = TriviaConfig.ENDLESS)
    private val duels = TriviaConfig(stats = setOf(TriviaStat.INITIATIVE), length = TriviaConfig.ENDLESS)
    private val recallAttack =
        TriviaConfig(stats = setOf(TriviaStat.ATTACK), answerStyle = AnswerStyle.RECALL, duels = false)
    private val recallInitiative =
        TriviaConfig(stats = setOf(TriviaStat.INITIATIVE), answerStyle = AnswerStyle.RECALL, duels = false)

    @Test fun quizChoicesDark() = capture(ThemeMode.DARK) { Quiz(quizViewModel(choices)) }

    @Test fun quizChoicesLight() = capture(ThemeMode.LIGHT) { Quiz(quizViewModel(choices)) }

    @Test fun quizRecallLight() = capture(ThemeMode.LIGHT) { Quiz(quizViewModel(recallAttack)) }

    /** Recall at the largest text: every label on one line, fewer columns. */
    @Test fun quizRecallDarkFontScale2() = capture(ThemeMode.DARK, 2f) { Quiz(quizViewModel(recallInitiative)) }

    @Test
    fun quizRecallAnsweredDarkFontScale2() {
        val vm = quizViewModel(recallInitiative)
        capture(ThemeMode.DARK, 2f, before = { vm.answerWrong() }) { Quiz(vm) }
    }

    @Test
    fun quizRecallAnsweredDark() {
        val vm = quizViewModel(recallInitiative)
        capture(ThemeMode.DARK, before = { vm.answerWrong() }) { Quiz(vm) }
    }

    @Test
    fun quizAnsweredWrongDark() {
        val vm = quizViewModel(choices)
        capture(ThemeMode.DARK, before = { vm.answerWrong() }) { Quiz(vm) }
    }

    @Test
    fun quizAnsweredRightLight() {
        val vm = quizViewModel(choices, seed = 3)
        capture(ThemeMode.LIGHT, before = { vm.answerRight() }) { Quiz(vm) }
    }

    /** Back after an answer asks first. */
    @Test
    fun quizLeaveDialogDark() {
        val vm = quizViewModel(choices)
        vm.answerRight()
        capture(ThemeMode.DARK) { Quiz(vm, confirmLeave = true) }
        compose.onNode(isDialog()).assertExists()
    }

    /** A hero whose data isn't verified yet is marked on the question (synthetic: all shipped heroes are verified). */
    @Test
    fun quizUnverifiedHeroDark() {
        val data = catalog.copy(heroes = catalog.heroes.map { if (it.id == "arien") it.copy(verified = false) else it })
        capture(ThemeMode.DARK) { Quiz(quizViewModel(choices, data = data)) }
    }

    @Test
    fun quizDuelDark() {
        val vm = quizViewModel(duels)
        vm.untilDuel()
        capture(ThemeMode.DARK) { Quiz(vm) }
    }

    @Test
    fun quizDuelAnsweredWrongDark() {
        val vm = quizViewModel(duels)
        vm.untilDuel()
        capture(ThemeMode.DARK, before = { vm.answerWrong() }) { Quiz(vm) }
    }

    @Test
    fun quizDuelDarkFontScale2() {
        val vm = quizViewModel(duels)
        vm.untilDuel()
        capture(ThemeMode.DARK, 2f) { Quiz(vm) }
    }

    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    @Test
    fun quizDuelW384Dark() {
        val vm = quizViewModel(duels)
        vm.untilDuel()
        capture(ThemeMode.DARK) { Quiz(vm) }
    }

    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    @Test
    fun quizW384DarkFontScale2() = capture(ThemeMode.DARK, 2f) { Quiz(quizViewModel(choices)) }

    /** The answered state at the smallest width: the scan scrolls into view above Next. */
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    @Test
    fun quizAnsweredW384Dark() {
        val vm = quizViewModel(choices)
        capture(ThemeMode.DARK, before = { vm.answerWrong() }) { Quiz(vm) }
    }

    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    @Test
    fun quizRecallAnsweredW384Dark() {
        val vm = quizViewModel(recallInitiative)
        capture(ThemeMode.DARK, before = { vm.answerWrong() }) { Quiz(vm) }
    }

    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    @Test
    fun quizLandscapeDark() = capture(ThemeMode.DARK) { Quiz(quizViewModel(choices)) }

    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    @Test
    fun quizLandscapeAnsweredDark() {
        val vm = quizViewModel(choices)
        capture(ThemeMode.DARK, before = { vm.answerWrong() }) { Quiz(vm) }
    }

    // ---- The other kinds of question, Survival and the day's session (ADR-091) ------------

    @Test
    fun quizWhoseCardDark() {
        val vm = quizViewModel(mixed)
        vm.until<QuizQuestionUi.WhoseCard>()
        capture(ThemeMode.DARK) { Quiz(vm) }
    }

    @Test
    fun quizWhoseCardAnsweredWrongLight() {
        val vm = quizViewModel(mixed)
        vm.until<QuizQuestionUi.WhoseCard>()
        capture(ThemeMode.LIGHT, before = { vm.answerWrong() }) { Quiz(vm) }
    }

    @Test
    fun quizWhichCardDark() {
        val vm = quizViewModel(mixed)
        vm.until<QuizQuestionUi.WhichCard>()
        capture(ThemeMode.DARK) { Quiz(vm) }
    }

    @Test
    fun quizWhichCardAnsweredWrongDark() {
        val vm = quizViewModel(mixed)
        vm.until<QuizQuestionUi.WhichCard>()
        capture(ThemeMode.DARK, before = { vm.answerWrong() }) { Quiz(vm) }
    }

    @Test
    fun quizWhichCardDarkFontScale2() {
        val vm = quizViewModel(mixed)
        vm.until<QuizQuestionUi.WhichCard>()
        capture(ThemeMode.DARK, 2f) { Quiz(vm) }
    }

    private fun survival(seed: Int = 7) = quizViewModel(
        TriviaConfig(),
        seed = seed,
        mode = TriviaQuizRequest.MODE_SURVIVAL,
    )

    /** A life lost: two hearts, the score so far. */
    @Test
    fun quizSurvivalDark() {
        val vm = survival()
        repeat(3) {
            vm.answerRight()
            vm.next()
        }
        vm.answerWrong()
        vm.next()
        capture(ThemeMode.DARK) { Quiz(vm) }
    }

    /** The fifth right answer clears level 1. */
    @Test
    fun quizSurvivalLevelUpLight() {
        val vm = survival()
        repeat(4) {
            vm.answerRight()
            vm.next()
        }
        capture(ThemeMode.LIGHT, before = { vm.answerRight() }) { Quiz(vm) }
    }

    /** Three lives gone: the run's points, level and best. */
    @Test
    fun quizSummarySurvivalDark() {
        val vm = survival()
        repeat(7) {
            vm.answerRight()
            vm.next()
        }
        repeat(3) {
            vm.answerWrong()
            vm.next()
        }
        capture(ThemeMode.DARK) { Quiz(vm) }
    }

    /** The day's session on Dodger, all right: the goal met, Dodger's learned numbers up. */
    @Test
    fun quizSummaryTodayDark() {
        val vm = quizViewModel(
            TriviaConfig(heroIds = listOf("dodger")),
            mode = TriviaQuizRequest.MODE_TODAY,
            stats = TriviaStats(day = triviaDay(QUIZ_NOW), right = 14, streak = 4, goalDay = triviaDay(QUIZ_NOW) - 1),
        )
        repeat(MAX_STEPS) {
            if (vm.uiState.value !is TriviaQuizUiState.Playing) return@repeat
            vm.answerRight()
            vm.next()
        }
        capture(ThemeMode.DARK) { Quiz(vm) }
    }

    @Test fun homeSurvivalDark() = capture(ThemeMode.DARK) { Home(homeViewModel(), TriviaMode.SURVIVAL) }

    private fun summaryRound(): TriviaQuizViewModel {
        val vm = quizViewModel(TriviaConfig(heroIds = listOf("brogan"), length = 10), seed = 11)
        repeat(10) { i ->
            if (i % 4 == 1) vm.answerWrong() else vm.answerRight()
            vm.next()
        }
        return vm
    }

    @Test fun quizSummaryDark() = capture(ThemeMode.DARK) { Quiz(summaryRound()) }

    @Test fun quizSummaryLightFontScale2() = capture(ThemeMode.LIGHT, 2f) { Quiz(summaryRound()) }

    /** A missed duel lists each card with its own hero. */
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    @Test
    fun quizSummaryMissedDuelW384Dark() {
        val vm = quizViewModel(duels)
        vm.untilDuel()
        vm.answerWrong()
        vm.next()
        vm.answerWrong()
        vm.stop()
        capture(ThemeMode.DARK) { Quiz(vm) }
    }

    @Test
    fun quizEmptyDark() = capture(ThemeMode.DARK) {
        Quiz(quizViewModel(TriviaConfig(stats = setOf(TriviaStat.INITIATIVE), groups = setOf(CardGroup.ULTIMATE))))
    }

    private companion object {
        const val MAX_STEPS = 200
        const val QUIZ_NOW = 1_800_000_000_000L
        const val IMAGE_TIMEOUT_MS = 10_000L
    }
}
