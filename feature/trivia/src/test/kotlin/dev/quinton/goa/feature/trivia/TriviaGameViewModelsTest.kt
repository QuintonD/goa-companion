package dev.quinton.goa.feature.trivia

import com.google.common.truth.Truth.assertThat
import dev.quinton.goa.core.data.EditClock
import dev.quinton.goa.core.data.trivia.QuizMode
import dev.quinton.goa.core.data.trivia.TriviaQuizRequest
import dev.quinton.goa.core.data.trivia.TriviaQuizUiState
import dev.quinton.goa.core.data.trivia.TriviaText
import dev.quinton.goa.core.domain.trivia.TriviaAnswer
import dev.quinton.goa.core.domain.trivia.TriviaConfig
import dev.quinton.goa.core.domain.trivia.TriviaDaily
import dev.quinton.goa.core.domain.trivia.TriviaEngine
import dev.quinton.goa.core.domain.trivia.TriviaScore
import dev.quinton.goa.core.domain.trivia.TriviaStats
import dev.quinton.goa.core.navigation.TriviaQuizRoute
import dev.quinton.goa.core.testing.FakeCatalogRepository
import dev.quinton.goa.core.testing.FakeGroupRepository
import dev.quinton.goa.core.testing.FakePlayerRepository
import dev.quinton.goa.core.testing.FakeSettingsRepository
import dev.quinton.goa.core.testing.FakeTriviaProgressRepository
import dev.quinton.goa.core.testing.FakeTriviaRoundRepository
import dev.quinton.goa.core.testing.TestCatalog
import dev.quinton.goa.core.testing.rightAnswer
import dev.quinton.goa.core.testing.wrongAnswer
import dev.quinton.goa.feature.trivia.quiz.TriviaQuizViewModel
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * The game around the numbers on the quiz screen (ADR-091): moving on, Survival's lives and clock, points, the day's
 * goal.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TriviaGameViewModelsTest {
    private val progress = FakeTriviaProgressRepository()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun quiz(
        config: TriviaConfig = TriviaConfig(length = 10, duels = false),
        mode: String = "",
        autoNextMillis: Long = 0,
        timed: Boolean = false,
    ) = TriviaQuizViewModel(
        TriviaQuizRoute(TriviaText.encode(config), mode = mode),
        FakeCatalogRepository(TestCatalog.catalog),
        FakeSettingsRepository(),
        progress,
        FakePlayerRepository(),
        FakeGroupRepository(),
        FakeTriviaRoundRepository(),
        EditClock { NOW },
        Random(5),
        // Every answer comes at once: the quick-answer bonus every time.
        ticker = { 0L },
        newId = { "round" },
        computeDispatcher = Dispatchers.Main,
        autoNextMillis = autoNextMillis,
        timed = timed,
        dayOf = { TODAY },
    )

    private fun TriviaQuizViewModel.playing() = uiState.value as TriviaQuizUiState.Playing

    private fun TriviaQuizViewModel.summary() = uiState.value as TriviaQuizUiState.Summary

    private fun TriviaQuizViewModel.right() = answer(playing().question.rightAnswer())

    private fun TriviaQuizViewModel.wrong() = answer(playing().question.wrongAnswer())

    @Test
    fun `a right answer moves on by itself, a miss waits for Next`() = runTest {
        val vm = quiz(autoNextMillis = 1_000)
        vm.right()
        assertThat(vm.playing().answered).isTrue()
        assertThat(vm.playing().autoNextMillis).isEqualTo(1_000)
        advanceTimeBy(1_001)
        assertThat(vm.playing().number).isEqualTo(2)
        assertThat(vm.playing().answered).isFalse()

        vm.wrong()
        assertThat(vm.playing().autoNextMillis).isNull()
        advanceTimeBy(10_000)
        assertThat(vm.playing().number).isEqualTo(2)
        assertThat(vm.playing().answered).isTrue()
    }

    @Test
    fun `the setup's switch and a screen reader each keep a right answer on screen`() = runTest {
        val off = quiz(TriviaConfig(length = 10, duels = false, autoNext = false), autoNextMillis = 1_000)
        off.right()
        advanceTimeBy(5_000)
        assertThat(off.playing().number).isEqualTo(1)

        val heard = quiz(autoNextMillis = 1_000)
        heard.onScreenReader(true)
        heard.right()
        assertThat(heard.playing().autoNextMillis).isNull()
        advanceTimeBy(5_000)
        assertThat(heard.playing().number).isEqualTo(1)
    }

    @Test
    fun `points climb a step every three right answers in a row and fall back on a miss`() = runTest {
        val vm = quiz()
        val earned = mutableListOf<Int>()
        repeat(4) {
            vm.right()
            earned += vm.playing().points
            vm.next()
        }
        vm.wrong()
        assertThat(vm.playing().points).isEqualTo(0)
        vm.next()
        vm.right()
        earned += vm.playing().points
        val quick = TriviaScore.speedBonus(0)
        val base = TriviaScore.BASE
        assertThat(earned).containsExactly(
            base + quick,
            base + quick,
            2 * base + quick,
            2 * base + quick,
            base + quick,
        ).inOrder()
        assertThat(vm.playing().score).isEqualTo(earned.sum())
    }

    @Test
    fun `survival ends with the third life lost and keeps the best run on this phone`() = runTest {
        val vm = quiz(mode = TriviaQuizRequest.MODE_SURVIVAL)
        assertThat(vm.playing().mode).isEqualTo(QuizMode.SURVIVAL)
        assertThat(vm.playing().lives).isEqualTo(TriviaEngine.SURVIVAL_LIVES)
        assertThat(vm.playing().length).isNull()
        repeat(2) {
            vm.right()
            vm.next()
        }
        repeat(TriviaEngine.SURVIVAL_LIVES - 1) {
            vm.wrong()
            vm.next()
        }
        assertThat(vm.playing().lives).isEqualTo(1)
        vm.wrong()
        assertThat(vm.playing().lastQuestion).isTrue()
        vm.next()
        val summary = vm.summary()
        assertThat(summary.mode).isEqualTo(QuizMode.SURVIVAL)
        assertThat(summary.correct).isEqualTo(2)
        assertThat(summary.survival!!.newBest).isTrue()
        assertThat(summary.survival!!.best).isEqualTo(summary.score)
        assertThat(progress.statsState.value.bestSurvivalScore).isEqualTo(summary.score)
        assertThat(progress.statsState.value.bestSurvivalRight).isEqualTo(2)
    }

    @Test
    fun `a cleared survival level gives a lost life back`() = runTest {
        val vm = quiz(mode = TriviaQuizRequest.MODE_SURVIVAL)
        vm.wrong()
        vm.next()
        repeat(TriviaEngine.SURVIVAL_LEVEL_UP - 1) {
            vm.right()
            vm.next()
        }
        assertThat(vm.playing().lives).isEqualTo(TriviaEngine.SURVIVAL_LIVES - 1)
        vm.right()
        assertThat(vm.playing().levelUp).isTrue()
        assertThat(vm.playing().lives).isEqualTo(TriviaEngine.SURVIVAL_LIVES)
        vm.next()
        assertThat(vm.playing().level).isEqualTo(2)
    }

    @Test
    fun `survival's clock takes a life when it runs out, and rests while the screen is away`() = runTest {
        val vm = quiz(mode = TriviaQuizRequest.MODE_SURVIVAL, timed = true)
        val limit = vm.playing().timer!!.limitMillis
        vm.onVisible(false)
        advanceTimeBy(limit * 2)
        assertThat(vm.playing().answered).isFalse()
        vm.onVisible(true)
        advanceTimeBy(limit + 1)
        val state = vm.playing()
        assertThat(state.answer).isEqualTo(TriviaAnswer.TimeUp)
        assertThat(state.correct).isFalse()
        assertThat(state.lives).isEqualTo(TriviaEngine.SURVIVAL_LIVES - 1)
        assertThat(state.feedback).startsWith("Time's up.")
    }

    @Test
    fun `with a screen reader on survival has no clock`() = runTest {
        val vm = quiz(mode = TriviaQuizRequest.MODE_SURVIVAL, timed = true)
        vm.onScreenReader(true)
        assertThat(vm.playing().timer).isNull()
        advanceTimeBy(60_000)
        assertThat(vm.playing().answered).isFalse()
    }

    @Test
    fun `right answers count towards the day's goal and the summary says when it is met`() = runTest {
        progress.statsState.value =
            TriviaStats(day = TODAY, right = TriviaDaily.GOAL - 1, streak = 2, goalDay = TODAY - 1)
        val vm = quiz(mode = TriviaQuizRequest.MODE_TODAY)
        assertThat(vm.playing().mode).isEqualTo(QuizMode.TODAY)
        vm.right()
        vm.stop()
        val summary = vm.summary()
        assertThat(summary.goalMet).isTrue()
        assertThat(summary.daily!!.met).isTrue()
        assertThat(summary.daily!!.streak).isEqualTo(3)
        assertThat(progress.statsState.value.goalDay).isEqualTo(TODAY)
    }

    @Test
    fun `the day's session asks each planned number once and is as long as its plan`() = runTest {
        val vm = quiz(mode = TriviaQuizRequest.MODE_TODAY)
        val length = vm.playing().length!!
        val asked = mutableListOf<String>()
        repeat(length) {
            asked += vm.playing().question.toString()
            vm.right()
            vm.next()
        }
        assertThat(vm.uiState.value).isInstanceOf(TriviaQuizUiState.Summary::class.java)
        assertThat(asked.distinct()).hasSize(length)
        assertThat(vm.summary().correct).isEqualTo(length)
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val TODAY = 20_833
    }
}
