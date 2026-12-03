package dev.quinton.goa.web.trivia

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import dev.quinton.goa.core.data.GroupRepository
import dev.quinton.goa.core.data.PlayerRepository
import dev.quinton.goa.core.data.TriviaRoundRepository
import dev.quinton.goa.core.data.trivia.TriviaCardUi
import dev.quinton.goa.core.data.trivia.TriviaText
import dev.quinton.goa.core.domain.trivia.HeroMedal
import dev.quinton.goa.core.domain.trivia.MasterySummary
import dev.quinton.goa.core.model.catalog.CardColor
import dev.quinton.goa.core.model.player.Player
import dev.quinton.goa.web.LocalServices
import dev.quinton.goa.web.ui.AVATAR_SIZE
import dev.quinton.goa.web.ui.GuestAvatar
import dev.quinton.goa.web.ui.Icon
import dev.quinton.goa.web.ui.IconSize
import dev.quinton.goa.web.ui.PlayerAvatar
import kotlinx.browser.window
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Img
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

/**
 * A scope for a screen's shared model (the phone's `viewModelScope`): lives while the screen is
 * shown and is cancelled [GRACE_MS] after it goes, so a write the model launched as the screen was
 * left ("Start quiz" saves the setup, then the quiz opens) still lands, as it does on the phone
 * where the ViewModel outlives the tap. A failure in one of its jobs (a storage error) is reported
 * through [onError] instead of taking the app down.
 */
@Composable
internal fun rememberScreenScope(onError: (Throwable) -> Unit = {}): CoroutineScope {
    val scope = remember {
        CoroutineScope(
            SupervisorJob() + Dispatchers.Main + CoroutineExceptionHandler { _, error ->
                console.error("Trivia", error)
                onError(error)
            },
        )
    }
    DisposableEffect(scope) { onDispose { window.setTimeout({ scope.cancel() }, GRACE_MS) } }
    return scope
}

/**
 * The group's players, "Who are you?" and trivia rounds, read lazily: every read becomes a flow
 * that fails when collected (never when created), so the shared models degrade as they do on the
 * phone (Guest only, "couldn't be saved") when this browser can't reach the group's data.
 */
internal class TriviaGroupAccess(players: PlayerRepository, groups: GroupRepository, rounds: TriviaRoundRepository) {
    val players: PlayerRepository = object : PlayerRepository by players {
        override fun observePlayers(includeArchived: Boolean): Flow<List<Player>> =
            flow { emitAll(players.observePlayers(includeArchived)) }

        override fun observePlayer(id: String): Flow<Player?> = flow { emitAll(players.observePlayer(id)) }
    }

    val groups: GroupRepository = object : GroupRepository by groups {
        override val state get() = flow { emitAll(groups.state) }
    }

    val rounds: TriviaRoundRepository = object : TriviaRoundRepository by rounds {
        override fun observeRounds() = flow { emitAll(rounds.observeRounds()) }
    }
}

@Composable
internal fun rememberTriviaGroup(): TriviaGroupAccess {
    val group = LocalServices.current.data.group
    return remember { TriviaGroupAccess(group.players, group.group, group.triviaRounds) }
}

/** Whoever is playing: their crest, or the Guest silhouette. */
@Composable
internal fun PlayingAvatar(player: Player?, small: Boolean = false) {
    val size = if (small) SMALL_AVATAR else AVATAR_SIZE
    if (player == null) GuestAvatar(size) else PlayerAvatar(player, size)
}

/** Marks this device's own player, as on the Players tab. */
@Composable
internal fun YouTag() {
    Span({ classes("goa-trivia-you", "t-label-medium") }) { Text("You") }
}

/** Data not checked against the printed cards yet (AGENTS.md): never shown without this mark. */
@Composable
internal fun UnverifiedBadge() {
    Span({
        classes("goa-trivia-unverified", "t-label-medium")
        attr("title", "Unverified data, may contain errors")
        // VoiceOver reads the phone's words, not just "Unverified".
        attr("role", "img")
        attr("aria-label", "Unverified data, may contain errors")
    }) { Span({ attr("aria-hidden", "true") }) { Text("Unverified") } }
}

/** A hero's portrait in a small medallion (decorative: the name is always beside it). */
@Composable
internal fun HeroMedallion(portrait: String?, size: MedallionSize = MedallionSize.MEDIUM) {
    Span({ classes("goa-trivia-medallion", size.css) }) {
        if (portrait != null) {
            Img(portrait, alt = "") {
                attr("loading", "lazy")
                attr("decoding", "async")
            }
        }
    }
}

internal enum class MedallionSize(val css: String) { SMALL("small"), MEDIUM("medium"), LARGE("large") }

/**
 * Learned, learning and new numbers as one segmented bar. Decorative on its own: callers pair it
 * with the counts in words ([MasteryLegend] or a "12/86" line).
 */
@Composable
internal fun MasteryBar(summary: MasterySummary, thin: Boolean = false) {
    val total = summary.total.coerceAtLeast(1).toDouble()
    Div({
        classes("goa-trivia-bar")
        if (thin) classes("thin")
        attr("aria-hidden", "true")
    }) {
        if (summary.mastered > 0) {
            Div({
                classes("learned")
                style { property("flex-grow", (summary.mastered / total).toString()) }
            })
        }
        if (summary.learning > 0) {
            Div({
                classes("learning")
                style { property("flex-grow", (summary.learning / total).toString()) }
            })
        }
        if (summary.unseen > 0) Div({ style { property("flex-grow", (summary.unseen / total).toString()) } })
    }
}

/** "● Learned 41  ● Learning 12  ● New 271": the bar's colours in words. */
@Composable
internal fun MasteryLegend(summary: MasterySummary) {
    Div({ classes("goa-trivia-legend") }) {
        listOf(
            Triple("learned", "Learned", summary.mastered),
            Triple("learning", "Learning", summary.learning),
            Triple("new", "New", summary.unseen),
        ).forEach { (css, label, count) ->
            Span({ classes("goa-trivia-legend-item", "t-label-large") }) {
                Span({
                    classes("goa-trivia-legend-dot", css)
                    attr("aria-hidden", "true")
                })
                Text("$label ${TriviaText.number(count)}")
            }
        }
    }
}

/** A card's colour as a small dot with a hairline ring (so pale colours stay visible). */
@Composable
internal fun CardColorDot(color: CardColor) {
    Span({
        classes("goa-trivia-dot", color.name.lowercase())
        attr("aria-hidden", "true")
    })
}

/** "● Red · Tier II · Attack card" under a card name. */
@Composable
internal fun CardKindLine(card: TriviaCardUi, showPrimary: Boolean = true) {
    Div({ classes("goa-trivia-kind", "t-label-large") }) {
        CardColorDot(card.color)
        Span {
            Text(listOfNotNull(card.label.ifEmpty { null }, card.primary?.takeIf { showPrimary }).joinToString(" · "))
        }
    }
}

/** The hero a card belongs to: small portrait and name, and Unverified when it is. */
@Composable
internal fun HeroLine(card: TriviaCardUi, small: Boolean = false) {
    Div({ classes("goa-trivia-heroline") }) {
        HeroMedallion(card.portrait, if (small) MedallionSize.SMALL else MedallionSize.MEDIUM)
        Span({ classes("t-title-small", "c-variant") }) { Text(card.heroName) }
        if (!card.heroVerified) UnverifiedBadge()
    }
}

/**
 * The day's goal as a ring filled by the share reached, the right answers so far (or a tick once met) in the middle.
 * Decorative: callers say it in words.
 */
@Composable
internal fun GoalRing(right: Int, goal: Int) {
    val share = if (goal <= 0) 0.0 else (right.toDouble() / goal).coerceIn(0.0, 1.0)
    Span({
        classes("goa-trivia-ring")
        if (right >= goal) classes("met")
        attr("aria-hidden", "true")
        style { property("--share", "${share * 100}%") }
    }) {
        if (right >= goal) Icon("check") else Span({ classes("t-numeric") }) { Text("$right") }
    }
}

/** The run of days the goal was met: a flame and the count. Decorative: callers say it in words. */
@Composable
internal fun StreakBadge(days: Int) {
    Span({
        classes("goa-trivia-streak")
        attr("aria-hidden", "true")
    }) {
        Icon("flame", IconSize.SMALL)
        Span({ classes("t-numeric") }) { Text("$days") }
    }
}

/** "bronze", "silver", "gold", or null without a medal. */
internal fun medalName(medal: HeroMedal): String? = when (medal) {
    HeroMedal.NONE -> null
    HeroMedal.BRONZE -> "bronze"
    HeroMedal.SILVER -> "silver"
    HeroMedal.GOLD -> "gold"
}

/** A hero's medal: bronze from a quarter of the deck learned, silver from 60%, gold when all is. Decorative. */
@Composable
internal fun MedalIcon(medal: HeroMedal) {
    val name = medalName(medal) ?: return
    Span({
        classes("goa-trivia-medal", name)
        attr("aria-hidden", "true")
        attr("title", "${name.replaceFirstChar { it.uppercase() }} medal")
    }) { Icon("medal", IconSize.SMALL) }
}

private const val GRACE_MS = 10_000

private const val SMALL_AVATAR = 32
