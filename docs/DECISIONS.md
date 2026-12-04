# Decisions (ADR log)

Append-only. Format: `## ADR-NNN — Title (YYYY-MM-DD)` · Context · Decision · Consequences.
Supersede rather than edit.

## ADR-001 — Native Kotlin + Compose (2026-10-17)
**Context:** Android-only, polished, offline app with timers that must survive backgrounding.
**Decision:** Native Kotlin, Jetpack Compose, Material 3 with a custom theme.
**Consequences:** Best platform integration (foreground service, haptics, widgets later);
no iOS without a rewrite or KMP migration (core:model/domain kept pure Kotlin to keep that open).

## ADR-002 — Offline-first, no backend in v1 (2026-10-17) — sync part SUPERSEDED by ADR-025; "no backend" lifted by ADR-034
**Context:** Play groups share one phone; accounts add cost, privacy and moderation burden.
**Decision:** All data local (Room/DataStore). Sharing via JSON export/import.
**Consequences:** No cross-device live sync in v1; data model uses UUIDs so a sync layer can
be added later without migration pain.

## ADR-003 — Ratings derived from match log (2026-10-17)
**Context:** Users will edit and delete past matches.
**Decision:** Elo and meta stats are recomputed by replaying the ordered match log; any cache
is disposable.
**Consequences:** Edits are always consistent; recompute must stay fast (target < 1 s / 1,000 matches).

## ADR-004 — Original assets, paraphrased card data (2026-10-17) — SUPERSEDED by ADR-006
**Context:** Card text and art are Wolff Designa's IP; the name is their trademark.
**Decision:** Ship only original visuals and structured stats + paraphrased summaries; show an
unofficial-fan-app disclaimer. No Play Store publication without an explicit owner decision.
**Consequences:** More design work (sigil set); lower legal risk.

## ADR-005 — Multi-module Now-in-Android-style layout (2026-10-17)
**Context:** Four independent features, agent-driven development, parallel work.
**Decision:** `core/*` + `feature/*` modules with convention plugins.
**Consequences:** Clear boundaries for parallel agents and faster incremental builds; slightly
more setup in M0.

## ADR-006 — Private build; official sources and assets allowed (2026-10-17) — privacy rule SUPERSEDED by ADR-034
**Context:** The owner confirmed the app is for local, personal use only and will never be
sold or published.
**Decision:** Use official sources freely: verbatim card text, official hero art, card images
and game iconography may be bundled. Our own UI/brand assets stay original. Official files
live in `assets/official/` with a `SOURCES.md` record. No public remote, no store release.
**Consequences:** Much richer catalog with far less design work. If the app is ever
distributed, ADR-004's restrictions must be reinstated and `assets/official/` removed or licensed.
**Addendum (2026-10-17):** the owner shares the signed release APK with their own play group
(a handful of friends who play together) through a private, unlisted Google Drive link on their
personal account. That stays private, non-commercial use for one group. Still not allowed: public
releases (GitHub Releases, stores, public posts), links posted anywhere public, and the owner's
company accounts. Every friend installs the same signed APK, so updates install over it and keep
their data (versionCode must increase per update).

## ADR-007 — Timer uses exact alarms + countdown notification, no foreground service (2026-10-17)
**Context:** The timer must stay correct while locked/backgrounded. `shortService` caps at ~3 min;
`specialUse` works but keeps a process alive for nothing.
**Decision:** Persist timer state; derive remaining time from `elapsedRealtime`; schedule phase ends
with `setExactAndAllowWhileIdle` (`USE_EXACT_ALARM`); show a chronometer countdown notification
(promoted Live Update on Android 16+); alerts use `USAGE_ALARM`. Details in ARCHITECTURE.md.
**Consequences:** No long-running service; survives process death. Continuous background audio
(ticking, TTS) would need a `specialUse` service — new ADR if ever wanted.

## ADR-008 — Toolchain baseline: AGP 9, Navigation 3, Room 3 (2026-10-17)
**Context:** New project; verified current stable releases on 2026-10-17.
**Decision:** AGP 9.4 with built-in Kotlin 2.4, KSP only, compile/targetSdk 37, Navigation 3 1.2,
Room 3 (`androidx.room3`), Vico 3, Coil 3, Roborazzi (Google's preview screenshot testing is still
alpha). detekt 2.0 alpha is the only line built for Kotlin 2.4/AGP 9; if it causes friction, drop
detekt and rely on Android Lint + ktlint rather than downgrading Kotlin.
**Consequences:** Old Now-in-Android snippets need adapting to the AGP 9 DSL. Revisit screenshot
tooling when AGP 9.5 test suites are stable.

## ADR-009 — Catalog built by an import pipeline from online sources, all products (2026-10-17)
**Context:** Owner wants every hero from every product; complete card data and images exist
online (fan/online-play implementations, BGG). Hand entry of ~900 cards is slow and error-prone.
**Decision:** `tools/catalog-import` fetches and normalises sources at dev time into the bundled
JSON + images, with a hand-maintained overrides file for corrections. Generated files are never
hand-edited. The catalog is read-only and held in memory (no Room tables). Data targets the
current (2nd) printing; `printing` is recorded per hero.
**Consequences:** Re-runnable when new heroes or a 3rd printing appear; correctness depends on
source quality, so validation tests + a per-run report are mandatory.

## ADR-010 — Build environment and module additions (2026-10-17)
**Context:** Scaffolding M0 on the owner's PC. C: has < 5 GB free; only the Android Studio JBR
21 is installed; Gradle 9.8.1 is current; cross-feature navigation needed a shared home.
**Decision:** Gradle **9.8.1** wrapper (supersedes "9.6" in ADR-008), AGP 9.4.1, Kotlin 2.4.21.
Bytecode targets Java 17 but the build runs on JBR 21 (no separate JDK 17 toolchain). Builds use
`GRADLE_USER_HOME=D:\.gradle-home` and `TMP/TEMP=D:\.tmp-build` to keep caches off C:. Added
`core:navigation` (all Navigation 3 keys + `Navigator`, so features can open each other's screens
without depending on each other) and `feature:settings` (settings, ratings config, About).
Robolectric unit tests need `--add-opens java.base/jdk.internal.access` on JDK 21 (convention plugin).
Roborazzi baselines live in each module's `src/test/screenshots/`.
**Consequences:** Anyone building must set the same `GRADLE_USER_HOME` (or free space on C:).

## ADR-011 — Seat-based Elo with double piloting (2026-10-17)
**Context:** The group often plays odd counts with one player double-piloting two heroes; the
owner wants this "and more" reflected in ratings.
**Decision:** Ratings are computed over hero *seats*. Team strength is the mean seat strength,
where a seat blends pilot and hero ratings (`heroInfluence`, `pilotInfluence`), plus an optional
`seatAdvantage` for uneven seat counts. Double pilots are updated once, weighted by
`doublePilotWeight`. All constants in `EloConfig`, user-editable, default values in DOMAIN.md.
**Consequences:** Still a pure replay of the match log (ADR-003); changing constants recomputes
history. Plain Elo is recovered by setting both influences and the weights to 0.

## ADR-012 — House draft as default, methods as data (2026-10-17)
**Context:** The group's usual draft: pool of 15, A ban+pick, B ban+2 picks, alternate pairs,
single last pick. The official methods must also be available.
**Decision:** Draft methods are data (`draft-methods.json` + user-saved methods in DataStore
JSON, with the in-progress session) run by one `DraftEngine`. The House draft is the default; official methods are presets.
**Consequences:** New formats need no code. The engine is property-tested for every bundled
method × 2–10 players × seat layouts (incl. double pilots).

## ADR-013 — In-house SVG → VectorDrawable converter (2026-10-17)
**Context:** Original art (32 hero sigils, 24 crests, nav icons, app icon) is hand-authored SVG
(DESIGN.md). Android Studio's importer is manual; `vd-tool` isn't shipped with the SDK here.
**Decision:** `design/tools/svg2vd.py` converts the restricted SVG subset we author (paths,
lines, circles, linear gradients) to VectorDrawable XML; `--check` fails if generated files are
stale. Generated XML carries a "do not edit" header; the SVG is the master.
**Consequences:** Reproducible, scriptable asset pipeline; SVG features outside the subset must
be avoided or the converter extended.

## ADR-014 — Timer re-sync via a feature-owned startup provider (2026-10-17)
**Context:** Alarms and the countdown notification must be re-synced on every app start
(ADR-007) without `feature:timer` editing `app`.
**Decision:** `feature/timer` declares a small `TimerStartupProvider` (ContentProvider) in its
own manifest that re-syncs persisted timer state at process start; boot/time/package-replaced
receivers cover the rest. Timer clocks are injected with a `@TimerClock` qualifier.
**Consequences:** Features stay independent of `app`; one extra provider runs at startup (cheap).

## ADR-015 — Printed "+" values and bold keywords in the catalog schema (2026-10-17)
**Context:** Cards print some values with a `+` (Attack `4+`: the value grows per the card
text) and set timing/choice keywords in bold (`**This turn:**`). Both were lost on import (38
and 186 cards), which hurts rules accuracy.
**Decision:** `CardValues.plus: List<Stat>` (additive, omitted from JSON when empty) holds the
stats printed with `+`; the number stays the printed base. `CardText` gains `**…**` →
`Segment.Strong` (never spans a paragraph; unmatched markers are literal; `plain()` drops
markers). Both come from source 1; `+` is cross-checked against colefin8. goa2-faq bold is
ignored: where its paragraphing is used, source-1 bold is copied word by word, and if a bold
span would not fit, the source-1 text is kept (noted in REPORT.md).
**Consequences:** Older catalog JSON still loads; every value display shows `4+` and speaks
"4 plus"; card text renders bold keywords. The importer bumps `dataVersion`.

## ADR-016 — Tie Breaker coin carried from draft to match; house-rule counters labelled (2026-10-17)
**Context:** The draft flips the Tie Breaker coin (Team A), but Match setup ignored it and asked
the table to flip again, contradicting the rulebook (p.5 step 3: flipped once at setup, before
heroes are chosen; p.7: re-flipped only after a cross-team initiative tie). Separately, the
owner's double-pilot house rule counts counters by heroes in play, which at 5 and 7 players
shows numbers (and a Double lane "requirement") the rulebook's per-player rules don't give,
without saying so.
**Decision:** `Match` gains a nullable `tieBreaker` (the coin as placed at setup).
`DraftEngine.toPendingMatch` fills it from Team A; Match setup shows it as already placed with
"Correct the coin" (flipping is offered only without a draft), starts the timer with it and
saves any correction. Room schema v2 adds `matches.tie_breaker` with a manual, non-destructive
migration (existing rows stay null: their coin was never recorded); the backup format goes to
v2 so an older app refuses a file instead of silently dropping the coin, and v1 files still
import losslessly. The heroes-in-play lookup stays (owner's choice); `match-setup.json` also
carries the rulebook's per-player values and `MatchSetup.houseRuleDifference` drives "House
rule" labels wherever the two disagree.
**Consequences:** One coin from draft to timer, recorded per match for later use. Rules data
stays the single source of every number and label. Older matches have no coin (shown as
unknown); flips during play are not tracked on the match.

## ADR-017 — Draft: the setup form lives in DataStore and becomes the next game's default (2026-10-17)
**Context:** The draft setup wizard (players, teams, method, pool, coin) lived in a ViewModel
`MutableStateFlow`. Navigation 3 clears an entry's ViewModel when the entry leaves the displayed
back stack (tab switch, Back out of the tab), so the form was lost on every tab change, Back
from the board and process death, and the second game of the night cost about 25 taps.
**Decision:** `SetupForm` is `@Serializable` and is written to `DraftStore` (`setup_form`) on
every change; the ViewModel reads it on creation and drops players deleted since. After a draft
starts, the form becomes `forNextGame()`: same players, teams, captains, method and pool, a fresh
coin, stage back to Players, with a Clear action. The note "Same players and teams as last game"
(or "Same players as last game" when sides changed) shows only when the latest completed match
had exactly that group, never before a game was played (game-night QA, 2026-10-17).
`SavedStateHandle` was not used: it is cleared together with the ViewModel on a tab switch, so it
would not cover the main case, and DataStore already covers process death.
**Consequences:** The form survives whatever the shell does with tab state. Writes are small
(one JSON string per edit). The transient `starting` flag is not persisted.

## ADR-018 — Timer: Preset revisions, per-style alert channels, one-level undo (2026-10-17)
**Context:** QA found red "overtime" during every reveal/resolve, an ongoing notification hidden
on the lock screen, a 60 s looping alarm that ignored Settings → Sounds, and accidental Next taps
that lost the phase's time. Users already have stored copies of the bundled presets.
**Decision:** (1) `PhaseKind.RESOLVE` (untimed, per turn) is added to the bundled Table rules and
Relaxed presets; `TimerPreset.revision` lets `TimerPresetMigration` upgrade stored copies of a
bundled preset on read with additive, targeted changes only (user-made presets untouched). (2)
The countdown moves to a new default-importance silent public channel; the phase-over alert uses
a bundled original chime on alarm usage, with one channel per Sounds × Haptics combination
because channel sound is immutable. (3) The engine keeps one `UndoPoint` per Next (Back within
15 s restores it with time carried over) and a `stepEnteredAt` stamp for a 500 ms Next debounce;
both, the "Hurry up" shot clock and team time-outs live in the snapshot and are rebased with it.
**Consequences:** Four alert channels appear in system settings. A future data change to bundled
presets bumps `revision` and adds a migration step. Snapshots from older versions decode with
defaults (no undo, no shot clock).

**Addendum (2026-10-17, timer, game night):** the background alert was silent. Android 16
auto-groups the app's two notifications (countdown + alert) and gives the alert `FLAG_SILENT`,
so the channel chime never played on time; the system group summary chimed once, ~1.5 min late.
*Decision:* the alarm receiver sounds the alert itself (`PhaseAlertSounder`, under `goAsync`
until the 1.3 s chime ends): the bundled chime with `USAGE_ALARM` and a vibration with alarm
usage, each gated by Settings → Sounds / Haptics. The notification is the visual part on one
silent high-importance channel (`timer_phase_alert`); the four per-style channels are deleted
on start. In-app cues still replace the alert while the timer is visible (`uiVisible`), and
alerts stay deduped per phase end, so nothing sounds twice. *Alternatives tried on the emulator
(API 36):* explicit `setGroup` (the alert as its own group summary) let the system chime play on
time, but Android 16 still force-regroups the lone summary, and the system group summary then
chimed again when the alert was cleared (a late duplicate), so it was dropped; a foreground
service was not needed (ADR-007 stands). *Verified on emulator-5556:* Home, screen off and
forced Doze: `MediaPlayer` `USAGE_ALARM` `mutedState:none` on the speaker plus an alarm-usage
vibration at expiry; Sounds off → vibration only; timer visible → in-app cues only, no alert.
*Risk:* Android 17's background-audio hardening (developer.android.com/about/versions/17/changes/bg-audio)
silences playback by apps that have neither a visible activity nor a (non-short) foreground
service; the API 36 emulator only logs "AudioHardening background playback would be muted …
level: partial". On Android 17 the chime would be silenced (vibration still works). Before the
S25 Ultra gets Android 17, wrap the chime in a brief foreground service (the exact-alarm
broadcast may start one; `USAGE_ALARM` with the exact-alarm permission waives the while-in-use
rule) or revisit the channel sound if forced grouping changes.

## ADR-019 — Rules: a verbatim rules reference with a drift check against the pinned rulebook (2026-10-17)
**Context:** Players' most-asked feature is fast rule lookup at the table, above all the level
and defeat arithmetic (Life counters, coins, assist coins, level costs) that even experienced
groups get wrong. Rules accuracy is non-negotiable; forum quotes often predate the current
rulebook, and the PDF's two-column text layer can't be trusted blindly. A 3rd printing (2027)
will reword the rules.
**Decision:** `assets/catalog/rules-reference.json` holds (a) the level ladder as data with page
refs (the p.13, p.15 and p.23 tables) and (b) quick-reference topics made **only of verbatim
excerpts** with printed page numbers; anything in our own words is a `summary`, always shown
labelled "Summary". The rulebook PDF is pinned in `sources.lock.json` (`documents`) by URL +
SHA-256 and cached like the other sources; `tools/catalog-import --rules-only` (and every
import) extracts each page's text layer with PDFBox and fails unless every excerpt, heading and
table row appears on its page after whitespace/dash/quote/case normalisation. Passages the text
layer scrambles can be confirmed by hand in `rules-confirm.json`, tied to the reviewed PDF's
hash (none needed today). Cards that change a defeat are found by a catalog text query at
runtime and quoted, never applied. New `feature:rules` module; the ladder opens as a Navigation 3
bottom-sheet scene (`NavSheet` metadata, `BottomSheetSceneStrategy` in `app`), so the timer can
show it without depending on the feature.
**Consequences:** A reworded or replaced rulebook fails loudly (hash first, then every changed
excerpt) instead of drifting. The JSON is hand-edited but machine-checked. The check ignores
hyphens and dashes, so a flipped sign (+1/−1) is the one change it can't see; the ladder's
numbers are also guarded by unit tests that re-derive them from the rules they summarise.

## ADR-021 — Catalog: card-level search, derived attack style, printed colours (2026-10-17)
**Context:** QA: searching card text returned heroes (one card each), so "block" hid most Block
cards and "fast travel" ranked Emmitt (title "Traveler" + card "Fast Forward") first; the
"Melee attack" label came from the Gold card alone and called Swift the Sharpshooter melee;
Handicap cards and spellbook pages were stored as colour `other`; mid-sentence line breaks
were patched card by card.
**Decision:** (1) `CatalogSearchIndex.searchCards` returns every matching card with a
`MatchQuality` (hero name/alias/title > card phrase > card with all words > partial hero
match); the Heroes tab lists cards ahead of heroes whenever the best card beats the best hero,
filtered by the same hero filters and owned products. (2) Attack style is derived from all of
the hero's deck Attack cards (DOMAIN.md), never from one card. (3) The importer keeps printed
frame colours for Handicap cards and spells, and joins goa2-faq line wraps with a punctuation
heuristic instead of per-card overrides. (4) The grid/list choice is an `AppSettings` field
(`catalogListView`) so it survives restarts and backups of settings. *(2026-11-08: now `catalogLayout`, large
grid, small grid or list; an older `catalogListView: true`, in DataStore or in JSON, reads as the list.)*
**Consequences:** `dataVersion` 3. Card text overrides are only for real wording fixes. Code
that needs to know a card is a Handicap card or spell uses its slot/ID, not `CardColor.OTHER`.

## ADR-020 — Shell+records: per-tab state, timer awareness, full backup, rematch, group stats (2026-10-17)
**Context:** QA found the game night broke at the seams: switching tabs reset half-filled
forms (the shell gave `NavDisplay` one back stack at a time, so the Nav3 decorators treated the
other tabs' entries as popped and cleared their state and ViewModels); notification taps opened
Heroes; nothing outside the timer showed a running game; logging a result was a generic form
with the winner two screens down and no feedback; pending matches were dead ends; backups
dropped settings, presets and custom methods and accepted ghost players; the Meta tab was ten
screens of cards.
**Decision:**
1. *Tab state:* each tab's back stack gets its own saveable-state and ViewModel-store
   decorators via `rememberDecoratedNavEntries`, composed every frame; `NavDisplay` takes the
   current tab's decorated entries. Content keys are prefixed with the tab. State is cleared
   only on pop. For shell decisions a bottom-sheet route (`NavSheet`) counts as the screen
   below it.
2. *Timer awareness:* the timer notification's content intent carries `EXTRA_OPEN_TAB`
   (core:navigation); `MainActivity` turns it, and a cold start with an active session, into
   "open the Timer tab at its root". `ShellViewModel` reads `TimerController.snapshot` (never
   writes) for a compact running-timer bar on other screens, which sets `FLAG_KEEP_SCREEN_ON`
   while running. The bottom bar is hidden on the running timer and the draft board: both are
   table tools whose main buttons sit where the tabs are; system back leaves them.
3. *Results:* `MatchEditRoute(result, prefillPlayedAt)` gives the "Who won?" layout; after a
   new result the editor shows rating deltas, ranks and Rematch. `Navigator.showMessage` gives
   app-wide snackbars (the draft's "Log result later").
4. *Rematch* is pure domain (`Rematch`, DOMAIN.md); "Draft again" goes through a new core:data
   contract `DraftSetupPrefill`, implemented by the draft feature on its persisted setup form
   (ADR-017) plus a push to a setup that is already open.
5. *Backup v3:* contributors for settings, timer presets and draft methods live in core:data
   and carry each store's own JSON (the owning features keep their schemas and migrations);
   `appVersion` filled; Merge keeps the phone's settings unless asked; Replace is preselected on
   an empty phone; a missing pilot rejects the file; unknown heroes import as Unknown hero.
6. *Group stats* (`GroupStats`) are computed with the ratings snapshot from the same rated
   matches (ADR-003) and stored nowhere.
**Consequences:** Every tab's screens stay alive until popped (a few more ViewModels in memory;
their flows stop 5 s after leaving). The app reads the timer controller directly (app already
depends on every feature). Older builds refuse a v3 backup instead of silently dropping its
settings.


## ADR-022 — Rules review: card-text starting hands, verbatim tables, derived Handicap labels (2026-10-17)
**Context:** An adversarial review of the rules-facing changes against the rulebook found the
draft peek dealing Takahide 7 starting cards (his extra golds print "(This card starts the game
in your deck.)"), excerpts cut before the sentence that limits them (card text applies only on
the Primary action, p.7), the p.20 double-lane counter table missing because excerpts could
only hold prose, and the Handicap tile stating "Replaces the Silver card" although no Handicap
card prints what it replaces.
**Decision:** (1) `StartingCards` in `core:domain` is the one place that selects a starting hand
(p.6 by tier and colour, minus basic cards whose own text starts them in the deck, p.3); the
draft peek and the catalog's "Starts in hand/deck" markers both use it, and a test checks every
shipped hero has exactly Gold, Silver and three Tier I. (2) `RulesExcerpt.table` holds a printed
table verbatim (header row first); the drift check requires its cells row by row on the page.
(3) A callout box printed inside a passage is its own excerpt, in printed order, so every
excerpt stays one contiguous passage. (4) What a Handicap card weakens is shown as derived
("Weaker version of the Silver card (frame colour)"); where the frame isn't gold (Takahide) the
hero page marks the 3-player rule ("replaces a gold card", p.20) as unresolved instead of
choosing. Cards have no per-card `verified` flag and the card data itself is right, so no
override was needed.
**Consequences:** One more optional field in `rules-reference.json` (older app builds would
reject a file using it, but the JSON ships with the app). The Takahide question stays open in
the UI until an official ruling exists; recording one goes through `fix-hero`/FAQ data.

## ADR-023 — Final data fixes: logged-result handoff, Block label, game nights, kind words in search (2026-10-17)
**Context:** The final hands-on test found Back on "Who won?" (opened from the timer's Log
result) threw the finished match and its duration away without asking; Takahide's Handicap
"Shameful Display" was labelled Block although it has no Block condition; "Last game night"
split a night at midnight; "brogan ultimate" found nothing.
**Decision:** (1) Without a linked match, Log result reserves a match id in the ended session
(`TimerSnapshot.loggingMatchId`) and opens the editor with it (`MatchEditRoute.newMatchId`). The
session and its summary stay until a match with that id is saved (the timer clears it then),
and the editor asks before leaving an unsaved timer result. No stub match is written, so the
match log stays the only record. (2) `Card.block` stays the printed "!" (cross-checked against
colefin8); the UI says "Block" only when the text states a Block condition (rulebook p.14) and
"No Block condition" otherwise. No data change, so no re-import and no `dataVersion` bump.
(3) A game night is the latest run of rated matches without a gap of 6 h or more, dated by its
first match. (4) Card kind words (colour, basic, tier, ultimate, handicap, spell) narrow
multi-word card queries but never match alone, and a hero is a result whenever one of its cards
is.
**Consequences:** An ended session can outlive its summary screen until its result is saved or
discarded. Older builds ignore `loggingMatchId` (default null). If a 3rd printing adds "!" cards
without a Block condition, the label follows automatically (the catalog test then needs its
count updated).

## ADR-024 — Shell+records: Start timer resets the Timer tab; rematches are saved on Start timer (2026-10-17)
**Context:** At game night, Draft → Set up match → Start timer landed on whatever the Timer tab
had left on top (Timer presets, or last game's 5-player Match setup with "A timer is already
running; starting replaces it", one tap from starting the wrong match). Every Rematch option
saved a pending match before setup, so backing out piled up identical "Quick · 4 heroes" rows.
**Decision:** (1) `Navigator.openTimer()` is the one way to show the running timer: the Timer
tab's stack becomes exactly its root. Match setup's "Start timer" uses it. (2)
`navigateToTab(tab, key)` cuts the target stack back below an older screen of the same type
(and everything above it) before pushing `key`, so a stale Match setup can't resurface. (3) A
rematch opens `MatchSetupRoute(rematchOf, rematchKind)`; Match setup builds it with the pure
`Rematch.create` and saves it as a pending match only on Start timer, together with the mode
and the coin placed at setup. A draft still saves its pending match when it finishes (it is the
only record of the draft, and the draft → match link and coin must survive a back-out). (4)
Pending rows on the Timer tab show each team's heroes and the time they were set up, with
Discard (confirmed; deletes only a still-pending match).
**Consequences:** A rematch backed out of leaves nothing; existing pending matches keep working
(resume, Who won?, Discard). The Timer tab loses whatever was stacked on it when a timer starts.

## ADR-025 — Group sync: phone to phone at the table over Nearby, LWW merge, no server (2026-10-17) — "no INTERNET" constraint lifted by ADR-034
Supersedes the "no cross-device sync" part of ADR-002 (everything else in ADR-002 stands: all
data is local, no accounts, no backend).

**Context:** The owner shares the APK with the play group (ADR-006 addendum), so each friend
now has their own phone and their own copy of the match log, and asked to "sync the data, and
optionally add the players through them downloading the app". Data is only ever created when
the group is together at the table. The app has no INTERNET permission and that stays
non-negotiable. Options weighed:
- *A PC or home server / LAN sync:* needs a machine and a router on game night, the INTERNET
  permission, and someone to run it. Rejected.
- *Cloud (Drive, Firebase):* accounts, network access and a third party holding the group's data,
  all non-goals. Rejected.
- *QR codes only:* fine for a few hundred bytes (an invite), far too small for a match log (tens
  to hundreds of KB, even gzipped). Kept for the invite only.
- *Phone to phone over Google Nearby Connections:* Bluetooth + Wi-Fi Direct, no router, no
  internet, works on every friend's Android phone, encrypted per connection. Chosen.

**Decision:**
1. *Transport:* Nearby Connections (`play-services-nearby`, `Strategy.P2P_STAR`), service id =
   application id, behind a pure-Kotlin `SyncTransport` interface (core:domain) so the protocol
   is unit-tested over an in-memory transport. Endpoint names carry a non-secret group tag (first
   8 hex of SHA-256(groupId)) and the device's name; connections are auto-accepted for the tag.
2. *Membership and key:* "Start a group" makes a UUID `groupId` and a 256-bit random `groupKey`.
   The invite QR (`goa-sync:1?g=…&k=<base64url>&n=…`, drawn with ZXing) is read with Google's code
   scanner, which runs in Play services, so the app needs no CAMERA permission. Membership, key,
   this install's id, "who am I" and phones last synced live in their own DataStore
   (`group_sync`), never in AppSettings, never synced or backed up in the export file.
3. *Authentication and encryption (javax.crypto only):* before any data both phones send a nonce
   and then HMAC-SHA256(authKey, role ‖ Nearby raw auth token ‖ both nonces ‖ device ids); a
   wrong MAC ends the link. Every data message is AES-256-GCM with a per-session key derived by
   HKDF from the group key, both nonces and the token, with a per-direction label. Keys are always
   derived (auth, session, file), never used raw.
4. *Session:* one phone hosts; the others join (a joiner finds its group's host on its own). Each
   joiner sends its whole `SyncDocument`; the host merges them into its own data in one
   transaction and sends the result back; each joiner merges that in transactionally. Every stage
   has a timeout; a phone that drops leaves its data untouched; an upload that arrived before a
   drop is still merged. Payloads are gzip'd and chunked into BYTES payloads ≤
   `MAX_BYTES_DATA_SIZE`. Phones sync only with the same `SyncDocument.VERSION` (an older app
   would drop new fields and its copy could win a tie).
5. *Merge model (pure, core:domain `SyncMerge`):* every write stamps `updatedAt` = max(now,
   previous + 1, any tombstone + 1). Same id: higher `updatedAt` wins; an exact tie keeps the copy
   whose canonical JSON sorts last. Deletions are tombstones (`deletions` table, written in the
   delete's transaction) that beat any copy edited at or before them; a later edit resurrects.
   Players are never deleted. Duplicates are `player_merges` resolved at read time (cycles from
   two phones' opposite merges resolve to the smallest id). The group's rating constants travel
   with their own `updatedAt`. Commutative, associative and idempotent (property-tested), so any
   order of syncs converges, and ratings replay identically on every phone.
6. *Read-time rules:* merged ids and the Unknown-hero rule are applied when reading (ratings,
   stats, screens), never when storing, so a phone with an older catalog can't erase a newer
   hero's id by winning a tie.
7. *Fallback:* "Share sync file" exports the document sealed with a key derived from the group
   key and a random salt; the file carries the group id and name in clear so a file from another
   group gets a clear error. Opened from other apps (VIEW/SEND for
   `application/vnd.dev.quinton.goa.sync`) or the in-app picker; merged exactly like a sync.
8. *Backup v4* carries `updatedAt`, tombstones, merges and the constants' change time; backup
   Merge now follows the sync rules (later edit wins) instead of "the file overwrites", and a
   restored old backup never overrides the group's newer data at the next sync.

**Consequences:**
- A Google Play services dependency for the first time (Nearby, code scanner). A phone without
  Play services can still use the sync file. The code scanner brings Google's `datatransport`
  usage logging into the process and its `transport-backend-cct` manifest declares INTERNET; the
  app manifest removes it (`tools:node="remove"`, checked in the merged release manifest), so the
  logger can't send anything. `ACCESS_NETWORK_STATE` stays (Play services' job scheduling needs
  it; it opens no connection).
- New runtime permission group ("Nearby devices" on Android 12+, Location before), asked only
  when a sync starts, with a rationale, a settings link after a refusal, and the file fallback.
  The manifest follows Google's Nearby list with three changes: `ACCESS_COARSE_LOCATION` is
  declared up to API 31 (Google: 28) and asked together with FINE on Android 12, which ignores a
  FINE request made alone (lint `CoarseFineLocation`); `ACCESS_WIFI_STATE` and
  `CHANGE_WIFI_STATE` are declared on every version (Google: up to 31), because Play services'
  Nearby refused to advertise or discover without `ACCESS_WIFI_STATE` on Android 12+ (8032); and
  `BLUETOOTH_SCAN` carries `neverForLocation` (as `NEARBY_WIFI_DEVICES` does), because without it
  Nearby demanded COARSE and then FINE location on Android 12+ (8034, 8036), which the app never
  asks for there. Found in the 0.2.0 hands-on pass (2026-10-18): with Google's list as written,
  every Sync now failed on Android 12+.
- Last writer wins per record: two phones editing the same match before syncing keep only the
  later edit (no field-level merge). Phones with badly wrong clocks win concurrent edits; an edit
  after a sync always beats what it edited. On an exact tie a match with more known heroes wins
  (pre-sync data: a backup import on an older catalog had stored a newer hero as null).
- Phones on different app versions converge on the same data but may rate differently (a missing
  hero reads as Unknown hero); the greeting carries the app version and the sheet warns.
- Adversarial review (2026-10-18) fixed: the tie above; Nearby links registered at
  `onConnectionInitiated` so a first message arriving before the local result isn't dropped; links
  removed by identity; phones still connecting when Sync is tapped are hung up on; the rating
  constants re-merged with the stored ones after the transaction; a backup's explicit "use the
  file's settings" stamped as a new change; a cancelled session releases the radios before the
  next starts; backups refuse merges naming missing players; COARSE location on Android 12; the
  host's wording for a phone that dropped after its data was in.
- Tombstones are kept forever (tens of bytes each). Key rotation isn't built: leaving and
  re-inviting with a new group is the way to cut someone out.
- Nearby runs between two API 36 emulators over the emulator's virtual Bluetooth (2026-10-18:
  host + join, a full sync, a duplicate merge, the permission flows). The protocol, crypto and
  merge are proven by JVM tests; real radios (range, Wi-Fi Direct upgrade, a phone walking away)
  on two physical phones are the open check (ROADMAP M6).
- Hands-on pass (2026-10-18) also fixed: a phone is named by Android's device name ("Galaxy S25
  Ultra"), not `Build.MODEL` ("SM-S938B"), until its owner picks themselves; a first refusal of
  the permission says so and offers the sync file; a permission turned on in system settings is
  noticed on return; "Which player are you?" follows any finished sync until it is answered;
  "Share as text" sends the invite with instructions, and the paste field finds the invite in a
  whole pasted message; the app is left out of its own sync-file share sheet.

## ADR-026 — Timer: optional whole-round view, chosen per device (2026-10-17)
**Context:** The owner asked for a view of the running timer that shows every phase of the round
on one screen instead of stepping through them, with the player choosing the view.
**Decision:** (1) `AppSettings.timerLayout: TimerLayout { STEPS, ROUND }`, default `STEPS`, in the
settings DataStore (`timer_layout`; unknown values read as the default) and so in backup v3 via
the settings contributor. A file from before this field imports with the default; the settings
contributor now also coerces unknown enum values (`coerceInputValues`), so a newer build's layout
falls back instead of dropping every backed-up setting. It is chosen in Settings → Running timer
and by a top-bar switch on the running timer that saves immediately. The header measures
"Round N", the coin chip and its Undo; what doesn't fit beside them moves into the overflow menu,
the view switch first, then Levels (on a 384 dp S25 Ultra with the coin tracked the switch is in
the menu; above font scale 1.3 both are). (2) The round view is a second body for the same `ActiveUiState`:
the mapper adds one `RoundRowUi` per step of the current round's `TimerPlan` (only while the
layout is `ROUND`), everything else — header, alerts banner, Hurry up, time-outs, controls,
volume keys, auto-advance, cues — is shared with the step view, so the two can't drift. (3)
Tapping another row confirms, then `TimerEngine.jumpTo(stepIndex)`: pure, within the round,
navigates exactly like Next/Back (fresh running step, Hurry up cleared, the Action heroes kept only
inside the same turn, an `UndoPoint` so Back within the undo window restores the step left with
its time). The command carries the round it was confirmed in and is dropped if the session has
moved on. (4) The list scrolls the current row into view on each step change (with the step before
it for context, or less when the current card is tall) and skips that while the user is scrolling.
**Consequences:** No change to the persisted timer snapshot. The bottom controls stay Pause and
Next as in the step view; "Previous phase" sits beside the current step's title (in its card in
portrait, above its clock in landscape). Landscape pins Hurry up and time-outs above the controls too,
so they and the Level Up rule fit a short window, and sizes the clock digits (36–56 dp) to the
room left (an S25 Ultra held sideways leaves about 130 dp); the step view puts them under the dial. Rows only cover the current round: jumping to
another round is not offered.

## ADR-027 — Players: a shareable, self-contained HTML stats page for friends without the app (2026-10-17)
**Context:** Some of the play group use iPhones and can't run this Android-only, sideloaded app,
yet they are players: their matches are logged on an Android phone. They want to see ratings,
the meta and the match log too. The app has no `INTERNET` permission and must keep it, and group sync (ADR-025) needs the
Android app on every phone, so there is nothing for an iPhone to host or sync to.
**Decision:** (1) "Share stats page" (share icon in the Players top bar, shown on the Meta tab
only; there is no overflow menu) writes **one self-contained HTML file** and opens the Android
share sheet (`text/html`), so it travels by any messenger or mail and opens in Safari or Files.
(2) Content is built only from what the screens already compute, through their own builders over
one `RatingsSnapshot`: `PlayersViewModel.leaderboard` (Elo, games, W–L, "last N" trend,
provisional; archived players hidden as on the tab), `PlayerDetailViewModel.build` ("Best
heroes" or "Most played"), `MetaViewModel.build` (hero meta with the same min-sample "Not enough
games yet" split; group stats: last game night, movers, streaks, how games end, sides, average
length, rivalries, teammates, hero pairs) and `MatchLogViewModel.toRow` (the newest 100 matches,
one line per hero seat, so a double pilot appears on each of their seats with one rating
change). No new statistic. Unknown heroes and players read "Unknown hero" / "Unknown player" as
in the app. (3) Rendering is pure Kotlin (`StatsPageRenderer`, no Android imports, unit-tested):
every data-derived string is HTML-escaped; inline CSS with the DESIGN.md tokens, light by
default and for print, dark on `prefers-color-scheme: dark`; semantic tables with `scope`,
`lang`, viewport, a dated title; our inline brand-mark SVG; **no** scripts, fonts, images,
official card art or external references (system fonts stand in for Cinzel and Inter). (4) The
file goes to `cache/stats/` (only the latest page is kept; cache is never backed up) and is
shared through its own `StatsPageFileProvider` (a `FileProvider` subclass, authority
`<applicationId>.statspage`, declared in `feature/players`' manifest). No FileProvider existed,
and a subclass can't clash with one another feature adds later.
**Consequences:** The page is a snapshot: it is right as of its footer ("ratings as of the last
logged match") and goes stale until shared again. 500 matches render to about 125 KB. Player and
hero names, notes and maps leave the phone in whichever chat the owner picks at the share sheet.
Matches beyond the 100 shown still count in every number, and the page says so.

## ADR-028 — Card trivia: learn the printed numbers, mastery kept on this phone (2026-10-18)
**Context:** The owner asked for "a trivia feature … to help you learn all the numbers on
characters cards". Knowing a card's Initiative, Attack, Defense, Movement, Range and Radius
without looking speeds up play and helps read the table (who acts first, who can reach whom).
The 32 heroes' deck cards print about 2,150 such numbers, too many for a fixed question list.
**Decision:** (1) Questions are generated, never written: `TriviaFacts` (pure, `core:domain`)
turns every non-null printed value on a hero's deck cards (Basic, Tier I–III, Ultimate; not the
Handicap card or Gydion's spellbook) into a fact `<cardId>/<stat>` = value (with the printed `+`).
Two kinds of question: *card number* ("Mad Dash — Initiative?") answered from four nearby values
or, in **Recall**, from every value that stat takes anywhere in the catalog; and an optional
*initiative duel* ("Which has the higher initiative?" — first, second or the same). A duel only
asks which number is higher; it makes no claim about turn order. (2) Learning is a Leitner box per
fact: a right card-number answer moves it up one box (max 5), a wrong one back to 0, three right
in a row = **learned**. A right answer only moves the box on the fact's first card-number
question of the round or once at least 4 other questions were answered since it was last asked
(`MIN_SPACING`); sooner, it still counts as seen and right but the box stays, so a small pool
can't pump a number to learned from short-term memory. Duels don't move boxes (a rough sense of
order can answer them), but a missed duel queues both cards' Initiative as card-number
questions. A missed fact comes back after three other questions in the same round, and only a
card-number question on it uses that retry up (a duel touching the card doesn't); the next
question is drawn weighted towards missed, new and still-learning facts, never the same card
twice in a row when the pool has others. "Practise the missed ones" asks each missed number about
twice: 2 × missed numbers, capped by the round's length, never endless.
(3) Progress is stored per fact with the value that was learned; if a catalog fix changes that
value the fact counts as new again. It lives in its own DataStore file (`trivia_progress`) with
the last quiz setup: personal practice, so it is **not** synced (ADR-025) and **not** in the
backup file; Android Auto Backup covers it. (4) `:feature:trivia` (Card trivia: progress per
hero and the setup; the quiz with its summary) is reached from the Heroes tab's top bar and from
a hero's page ("Learn <hero>'s card numbers", that hero preselected). A quizzed hero whose data
is `verified: false` carries the design system's Unverified badge on the question card, duel
tiles, hero picker and progress list (AGENTS.md: unverified → the UI marks it).
**Consequences:** New heroes, a corrected card or the 3rd printing need no trivia work: the
questions follow the catalog. "All heroes" means the owned products (Settings). The round itself
is not saved: every answer's progress is stored as it is given (a write that survives leaving
the screen), but after process death the quiz restarts from question 1 from its saved route.
Every round can be ended (End → summary); Back once a question is answered asks "Leave this
round?" (See results / Leave), since leaving drops the round's results.

## ADR-029 — Timer: every hero resolving gets their own countdown, on by default (2026-10-18)
**Context:** The owner reported the timer "not interacting correctly": each turn of each round
needs a 30 s timer per player resolving their card. The bundled presets shipped the per-hero
Action timer switched off, so every turn ended in one untimed, count-up Resolve step (ADR-018).
Where the Action timer was on, its clock started at the reveal, so the time spent working out who
had the highest initiative came out of the first hero's 30 s.
**Decision:** (1) Table rules (0:30) and Relaxed (0:45) ship with the Action phase on; the bundled
presets move to `revision` 2 and `TimerPresetMigration` switches the Action phase on in stored
copies (adding it if missing), keeping a stored length. An off Action in a stored copy is the old
default and can't be told from a deliberate choice; the owner asked for it on. Untimed is
unchanged. Resolve stays in the presets for whoever turns the Action timer off. (2)
`TimerEngine.heroResolves` restarts the slot's countdown when it names the slot's first hero, so
each hero's full time starts when they start resolving; a paused timer stays paused. Next, Back
(undo), the auto-picked last hero and the per-turn actor list are unchanged. (3) Action steps show
a rules hint (highest unresolved initiative next; no strategy talk, p.4 and p.7), and the tile
prompt says a tap starts that hero's time.
**Consequences:** A round has 1 + 4 × (1 + heroes) + 6 steps (27 at 4 heroes), so the round view is
longer and the Timer tab shows the "Heroes at the table" stepper by default. Every hero's countdown
ends with the phase-over alert, so a full round can fire up to 4 × heroes extra alerts (the cues are
0:05 and 0:00). No snapshot change: running sessions keep the preset they started with.

## ADR-030 — Timer: a bundled "Speed guards" preset, offered once to saved preset lists (2026-10-18)
**Context:** The owner asked for a speed version of the game: 30 s to strategise and 10 s to
resolve cards. A saved preset list replaces the bundled list (`TimerRepository.presets`), so a new
bundled preset would never reach a phone where presets had been edited, deleted or restored.
**Decision:** (1) A bundled preset `speed-guards` ("Speed guards"), second in the catalog: Table
rules with Pre-round strategy 0:30 (cues 0:10, 0:05, 0:00) and the per-hero Action timer at 0:10
(cues 0:05, 0:00). "Strategise" is the pre-round team talk: Play a card is already 0:30 at the
table, so it stays; Upgrade (2:00), Hurry up (0:30) and the rest are unchanged, all editable.
(2) Bundled presets move to `revision` 3. `TimerPresetMigration` adds a bundled preset introduced
at a later revision (`ADDED_IN`) to a saved list whose newest bundled copy predates it, after the
bundled presets that precede it in the catalog. Every write stores the upgraded copies, so once
the user deletes it, the list's copies are at revision 3 and it stays deleted. A list with no
bundled copy at all (only the user's presets) gets nothing. No phase changes in revision 3.
**Consequences:** No new store key, so backups need no change; restoring a backup made before
this change offers Speed guards again, which is right for that list. At 0:10 per hero the
phase-over alert fires for most heroes; the Action cues can be trimmed in the preset if it gets
noisy.

## ADR-032 — Trivia leaderboard: rounds played as a player, synced like matches (2026-10-19)
**Context:** The owner asked for a leaderboard for the card quiz. Trivia progress is this phone's
own (ADR-028), with no idea who is playing, and rounds of different setups (one easy hero, 4 choices
vs Recall, 10 vs endless) can't be compared. Friends play on their own phones and at the table.
**Decision:** (1) A round is played *as* someone: Card trivia's "Playing as" (any player, or Guest);
the pick is remembered on the phone (`trivia_progress` store). (2) A fixed **Challenge** (20
questions, all heroes regardless of owned products, all numbers and tiers, 4 choices, duels on,
uniform draw without repeats, answer time summed) is the comparable score; everything else is
Practice. (3) Each round reaching its summary as a player becomes an immutable `TriviaRound`
(core:model) in Room (`trivia_rounds`, database v4), stamped, deletable by tombstone
(`DeletionKind.TRIVIA_ROUND`), merged-player aware, in the sync document and the backup file. The
leaderboard is derived from the rounds (core:domain `TriviaLeaderboard`), never stored. (4)
Learning progress stays per phone and moves only for rounds played as this phone's "You" (or while
no "You" is set), so passing the phone round the table doesn't pollute the owner's mastery.
**Consequences:** `SyncDocument.VERSION` 1 → 2 and the backup format gains `triviaRounds` (older
files still import): every phone in the group must update before syncing again; an old phone
refuses with "update the app". A Challenge is only as fair as the catalog: the round records the
catalog `dataVersion`, so a later data fix doesn't silently change what an old score meant. Answer
time measures from question shown to answer, so a slow card-scan reader isn't penalised.
Alternatives rejected: ranking by numbers learned (per-phone, can't sync without merging mastery
per fact); a per-setup board for every quiz configuration (too many boards to mean anything).

## ADR-033 — Board sandbox: community hex maps checked against the official art; measure, never play (2026-10-19) — point 5 (no map art) SUPERSEDED by ADR-053
**Context:** The owner asked for a virtual board to try out board states, e.g. the opening for a
line-up, with set-up "as easy and intuitive as possible". The rulebook shows the board only in
perspective, so a playable hex grid can't be read from it. Its rules give everything needed to
*measure* (distance, movement, Fast Travel, Zone adjacency, opening placement, pushing a lane), but
card effects are open-ended text. PRODUCT's non-goals excluded board simulation.
**Decision:** (1) **Map data** comes through the import pipeline from a new pinned source,
`PedroVIOliv/goa2-backend` (`src/goa2/data/maps/*.json`: axial hexes, zones, spawn tags, lanes),
normalised to our `BoardMap` (core:model) in `assets/catalog/maps/`. A map is `verified` only when
an overlay on the official map art matches space by space and the rulebook checks pass (DOMAIN.md
*Board map JSON*): three hero spawn points per team (p.6/p.20); single-lane maps: 4 Melee, 1 Ranged,
1 Heavy per team in the starting Battle Zone (p.6); double-lane maps: two Lanes, each with its own
starting Battle Zone (p.20). p.8's "the defending team has more minion spawn points in their
Pre-Throne Zone" describes the core map's example and is a note, not a check. Community zone names
are not shown. (2) **Rules are pure Kotlin** in `core:domain/board`
(`HexGrid`, `BoardGeometry`, `BoardRules`, `BoardSetup`), page-referenced and tested: obstacles
(p.18), movement through empty spaces and Ignoring Obstacles (p.11, p.18), Fast Travel (p.11), Zone
adjacency (p.17), distance counting obstacles (p.17, p.18), opening (p.6, p.20), Push the Lane steps 2–3
(p.8). (3) The app **measures, never plays**: no turns, card resolution, coins or Life counters;
the user moves pieces freely (one per space) and reads overlays. (4) Boards are local
(`datastore/boards`), autosaved, in the backup file, not synced. (5) Drawn in an original vector
style (no map art bundled), so it stays legible on a phone and owes nothing to the art's layout.
**Consequences:** A new feature module `:feature:board`; the PRODUCT non-goal now excludes only a
full rules engine. The community map data has no licence (like the other sources: private build,
never redistribute). A map we can't verify ships badged Unverified or not at all. Card effects
("move 2 in a straight line", pushes, swaps) are quoted for the table to apply by hand.
**Addendum (2026-10-19, map import):** Ship the four official maps (Wolff Designa's two
double-sided mats): Forgotten Island and Across the River (the 2nd-printing core board) verified;
Narrow Passages and Magma and Ice badged Unverified, because the community data placed many
Pre-Throne spawn points wrongly and was corrected from photos of the mats alone. goa2-backend's
Vexing Cliffs is fan-made and left out. "Verified" needs the community data and the art to agree
space by space (two sources), like the hero catalog's rule.
**Addendum (2026-10-19, review):** Rules gaps closed: minions carry the Lane they spawned in
(`MinionPiece.lane`, p.20 "bound to the Battle Zone they were originally spawned in"), used by
"Minions Outside of the Battle Zone" and by Push the Lane, which also clears that Lane's minions
still waiting in the tray (p.8 step 3); movement has three paths (normal, through tokens, ignoring
obstacles; p.11, p.18) and a straight-line option (p.19); Range/Radius cover the water around the
board, one ring deep (p.19 Terrain, [APP] extent); a push with no straight line has no direction.
Set-up is one tap from the latest draft or match; untouched duplicates are reopened. The board opens
on the Lane at a tappable hex size rather than on the whole map. A board open in the back stack
follows its stored copy (adopts external changes, closes on deletion) so it never overwrites a
backup import or resurrects a deleted board. `lane` has a default and boards are not synced, so no
`SyncDocument` bump; the backup round-trips it.

## ADR-034 — No privacy or offline rule: the app may go online and be published (2026-10-19)
**Status:** In force; the public release it left open happened in ADR-043 (the web app on public GitHub
Pages, with the official assets published and attributed in `official/SOURCES.md`).
**Context:** Two rules have bounded every choice so far: "keep it private" (ADR-006 and its
addendum: no public remote, no public APK, shared only by a private Drive link) and "the app is
offline" (no `INTERNET` permission, no server; ADR-002, ADR-025, ADR-027). The owner lifted both
while weighing a hosted backend for sync.
**Decision:** Neither is a rule any more. A feature may use the network, a server or a
third-party service, and the repo and APK may be published; each such step is judged on its own
merits in its own ADR. This ADR changes nothing in the app: it still uses no network, Nearby sync
and the sync file stay, and the manifest still removes `INTERNET` until a feature needs it.
**Consequences:**
- `ship-check` no longer checks the merged manifest for `INTERNET` or `git remote -v`.
- Dropping the manifest's `INTERNET` removal also lets the code scanner's Play services usage
  logger (`datatransport`, ADR-025) send to Google; the first online feature decides whether to
  accept that or turn the logger off.
- Official assets stay allowed in our builds. They belong to Wolff Designa, and the community
  sources (catalog, maps) have no licence, so a public release of the app or repo with
  `assets/official/`, verbatim card text or community data bundled needs permission, or those
  files removed; ADR-006's note on ADR-004 still describes that path.
- Synced data stays last-writer-wins by `updatedAt` (ADR-025); a server copy joins the same merge.
- The hub branches (ADR-030: "the group's own hub is the only server") carry their own version of
  the offline rule; reconcile it with this ADR when they merge.

## ADR-035 — Play the game: a full rules engine, AI opponents and puzzles (2026-10-24)
**Context:** The owner asked to learn by playing: expand the board so the real game can be played
against the computer at several difficulty levels, plus 50 difficult chess-style puzzles ("get to
victory or make the best move") with gentle nudges that can be switched off and an explanation at
the end. Until now a full rules engine was a non-goal (ADR-033: "measure, never play").
**Decision:**
1. **Engine** in a new pure-Kotlin module `:core:game` (no `android.*`), on top of
   `core:domain/board` geometry. Every rule of the pinned rulebook's turn, action, combat, minion,
   push, end-of-round and level-up sections; card text beats the rules (p.3). Deterministic: no
   randomness after setup. Every choice is a `Decision` with a finite option list, so humans, the AI
   and the puzzle solver all answer the same questions. Card effects are Kotlin scripts per card,
   interpreted from the verbatim card text, FAQ rulings (source 3) and the rulebook; the community
   engine `goa2-backend` (source 7, no licence) is a cross-check for interpretations only, never
   copied. A hero is playable only when every card of it has a tested implementation.
2. **Public contract** `core/game/.../GameApi.kt` (setup, decisions, choices, views that respect
   hidden information p.4, events, sessions, AI, coach, puzzles). Changes are additive; anything
   else is recorded in `core/game/CONTRACT-CHANGES.md`.
3. **AI** never reads hidden cards: it searches on determinized copies (`GameSession.determinize`).
   Four levels (Easy, Normal, Hard, Expert) trade search time for strength.
4. **Puzzles** are positions built in code with a goal, nudges (gentle → strong) and an
   explanation; a solver proves each one against the best replies and accepts any winning line.
5. **Play and puzzles live in `:feature:board`**, beside the sandbox; games in progress and puzzle
   progress are local (DataStore), not synced and not in the backup file.
**Consequences:** PRODUCT's "no full rules engine" non-goal is gone. Rules accuracy now covers ~630
card texts: every card needs a test, and each hero batch gets an independent rules audit before it
is offered. Hidden-information rules bind the AI, not just the UI.
**Addendum (2026-10-24, engine core):** The engine re-executes: the state is plain serializable data;
each step of the flow (one card resolution, one end-of-round step) runs from a checkpoint with the
answers given so far, and the first unanswered `Game.ask` suspends it (core/game/ENGINE.md). Card
effects are ordinary Kotlin per card plus stateless hook objects (`Behavior`) found from the state's
ids; saves are the start state plus the answers. Readings the rulebook leaves open are listed in
core/game/RULINGS.md; contract additions in core/game/CONTRACT-CHANGES.md. core:game alone widens
detekt's complexity limits (core/game/detekt.yml).
**Addendum (2026-10-24, puzzles):** The solver is an exact AND-OR search over the engine's own
decisions (opponent hands open, the game halted at the goal's deadline). Proving that a wrong move
loses can take seconds on a phone, so each puzzle ships an **answer key**: every winning option at
every player decision of every winning line, and the reply played at every other decision there,
generated by the solver and regenerated and compared by the tests. The runtime needs no search
while the player is on a winning line and searches with a small budget after a miss. Puzzle ids are
`p` + the CONCEPTS.md number so encoders never collide; the book numbers the playable ones
(core/game/puzzles/ENCODING.md).
**Addendum (2026-10-24, play UI):** The screens build against `GameApi.kt` only. (1) The engine's
three entry points (`GameFactory`, the AI per `AiLevel` as `AiPlayers`, the `Coach`) are bound in one
Hilt module, `core:data` `PlayEngineModule`: core:data can see the catalog and map loaders the real
`GameEngine` needs, and features never depend on each other. Until the engine, its AI and its coach
are offered, placeholders seat no hero and the UI says play is coming. Screens get the factory via a
`Provider` on `Dispatchers.Default`, so a provider that waits for the catalog never blocks the main
thread. (2) One game in progress (`datastore/games`): the `SavedGame` plus what only the app counts
(take backs, nudges, Coach on/off, pace); written after every answer; local, not synced, not in the
backup. A document that can't be read, or a save `restore` throws on, is offered for deletion. (3)
The session is touched on one engine thread (`Dispatchers.Default.limitedParallelism(1)`): the
person's answers, the AI's `choose` (cancelled through its `cancelled` lambda on take back, rematch
or leaving), the coach and `save`. (4) The computer's answers are paced: each stays one pace (Slow
2.6 s, Normal 1.5 s, Fast 0.65 s); a hidden card play a quarter of one; the reveal two. The person can
answer as soon as their question is up. (5) Coach: an answer is shown to `Coach.nudge` first with a
1.5 s timeout; with no nudge in time it goes through. A nudge waits for "Choose anyway" or "Rethink"
and never answers. (6) Map taps select and a Confirm button answers; buttons (actions, options,
yes/decline, numbers) answer at once. (7) Defend marks each card "Holds" when its previewed total is
at least the Attack (p.14). (8) Boards hosts Play and Puzzles, so it no longer jumps to New board
when there are no boards (PRODUCT §8).
**Addendum (2026-10-24, puzzle UI):** (1) `PuzzleBook` is bound in `PlayEngineModule` on the same
`GameEngine` as play and reached through a `Provider` on `Dispatchers.Default`; the list shows
`PuzzleBook.puzzles` as it is, so puzzles appear as their heroes become playable. (2) The other
side's replies come back inside one `PuzzleSession.answer`; to show them paced, the screen answers a
`game.fork()` with the player's choice first (the board just after the player's own move), then
narrates the remaining events line by line (0.7 s each, at most 3.5 s) before showing the session's
board. (3) The miss reason is derived from the events that followed (an enemy's successful
`Defended`, a player hero `Defeated`), else from the goal; the encoded wrong tries' labels are not in
the contract. (4) Nudges: one preference (`AppSettings.puzzleNudges`, on by default, also backed up
as a setting); with it on, the next nudge comes with a miss or after 90 s without progress on the
current question; the last nudge outlines `bestChoice()` for the current question. (5) Progress is
one JSON document in `datastore/puzzle_progress` (solved, solvedAt, tries, most nudges, solution
seen) keyed by `PuzzleInfo.id`; local only, not synced, not in the backup file. A try is counted at
its first move; Try again and Restart start a new one. (6) The replay drives a fresh session with
`bestChoice()` at every player question, so it shows a winning line even when the key has several.
**Addendum (2026-10-24, coach looks ahead):** Replaces (5) of the play-UI addendum. A hands-on tester
saw no nudge in a whole game: the Hard-level analysis ran after the tap, and on a phone (3–4× the
desktop time, more under load) it could pass the 1.5 s timeout, while every tap waited for it. Now
the analysis starts as soon as the person's question is asked (`Coach.prepare`, additive with a
default; core/game/CONTRACT-CHANGES.md), on a `fork()` made on the engine thread and searched on
`Dispatchers.Default`: the session itself is still touched only on the engine thread, and the table
stays responsive while the coach looks. One look at a time (a new one waits for the cancelled one to
stop). The answer is checked with `Coach.nudge(analysis, …)`, instant once the look has finished
(only the person's choice is played out, when the pruning had left it out); an unfinished look is
waited for at most 300 ms, then the answer goes through unnudged — under 0.3 s still reads as the
tap's own response, and the look has usually finished while the person thought. The look is dropped
and its search cancelled when the question is answered, on take back, rematch, Coach off, deleting
the game and leaving. Same seed, same nudge: `CoachAheadTest` compares both ways on every answer of
a game.
**Addendum (2026-10-25, card focus):** Amends (6) of the play-UI addendum for cards: the owner asked
for a first tap that zooms a card, a second tap that confirms, back or an upward swipe to deselect
and a sideways swipe through the options. (1) Card questions no longer select then Confirm: the first
tap opens the card focus viewer and answers nothing (the ViewModel's selection is untouched), the
second tap on the focused card or its button sends the same `Answer` the Confirm button sent, so the
Coach's nudge (5) intercepts it unchanged; board questions keep tap-to-select + Confirm. (2) The viewer
is its own full-screen dialog window (platform dim and window animation off, its own scrim and
animations), not an overlay inside the screen: it must show above the board panel, a hidden panel's
peek bar and the hero sheet (a separate window) without each screen re-wrapping its scaffold; its
back gesture goes to the dialog's own dispatcher, where `PredictiveBackHandler` gets the progress.
The cost: no `SharedTransitionLayout` across windows, so the card grows from its thumbnail by a
scale-and-translate from the thumbnail's window bounds. (3) It lives in `:feature:board`
(`ui/cards`): its content is the board's (`TableCard`, the defense verdicts, item stats); the catalog
keeps its own viewer and could adopt this one by moving it to `core:designsystem` with a card slot.
(4) When every option of a card question is in the deciding hero's hand, the whole hand is shown, the
rest marked "Not an option" (the engine gives no reason, so the reason is generic per kind).

## ADR-036 — A sync server on the owner's machine: an encrypted mailbox, phones do the work (2026-10-25)
**Context:** The owner set up a home server (`oldboi`, Ubuntu, on their tailnet) and asked for it to
act as the app's sync server, keeping as much processing on the phones as possible. An earlier,
unmerged line (`feature/web-hub`, ADR-030 there) built a full Kotlin hub that merges server-side and
renders a web app; that puts the group key and the rules on the server, the opposite of this ask.
**Decision:** A relay that stores one sealed blob per group and nothing else (protocol in
[SYNC-SERVER.md](SYNC-SERVER.md)): phones fetch, open, merge (`SyncMerge`), apply, seal and upload
with optimistic concurrency (`ETag`/`If-Match`); the server sees ciphertext, a group id and a token
hash. The Android client reuses `feature/hub-sync-android`'s plumbing (OkHttp, WorkManager, Group
screen status) against this protocol. Hosting: Docker on oldboi bound to loopback, published by
Tailscale Funnel on port 8443 (443 stays the owner's tailnet-only service). Nearby sync stays.
**Consequences:** No server-side web app for iPhones (the hub line stays unmerged). A server that is
wiped loses nothing: the next phone to sync re-uploads the merged log. Whoever runs the server can
see group sizes and sync times, never content. A `SyncDocument.VERSION` bump still needs every phone
updated before they sync again.
**Addendum (server as built, 2026-10-25):** `server/relay/` is a standalone Gradle build (its own
copy of the wrapper, versions pinned locally: Kotlin 2.4.21, Ktor 3.6.0 on CIO, kotlinx.serialization,
slf4j-simple) so the root Android build and the relay never constrain each other, and the Docker
image builds from that directory alone. Beyond the original contract it adds, all documented in
SYNC-SERVER.md: an optional `304` for `GET` with `If-None-Match: "<rev>"`, `If-Match: *`, a cap on
registered groups (`GOA_RELAY_MAX_GROUPS`, default 200; a first upload past it gets `503`) so an open
trust-on-first-use endpoint can't fill the disk, and a published token test vector. Rate limits are
token buckets (60/min per client keyed on the last `X-Forwarded-For` hop, which Tailscale adds and
which was checked on the deployed relay; 600/min overall). Token and revision are checked under the
group's lock before the body is read, so a doomed upload costs nothing. Deployed on oldboi as
container `goa-relay` (read-only root, uid 10001, data in `/var/lib/goa-relay`,
`restart: unless-stopped`); Funnel on port 8443 was enabled the same day.

**Addendum (2026-10-25, Android client, `feature/sync-client`):**
- *Ported from `feature/hub-sync-android`:* the OkHttp client (whole-call timeout, redirects refused
  so the bearer never follows one, no logging/cache/cookies, cancelled with the coroutine), the
  WorkManager scheduler and worker, the Group screen card, the Players tab dot, the network
  security configs and the address normalizer, renamed "sync server" (`SyncServer*`). The hub's
  server-side merge (`POST /api/v1/sync`), `h=` invite field and App Links are not ported.
- *Token:* `SyncServerToken` = base64url-no-pad(HKDF-SHA256(group key, groupId UTF-8,
  `goa-relay/token/v1`, 32)); `SyncServerTest` asserts SYNC-SERVER.md's vector (groupId
  `8c4f2b1e-…`, token `dFROVzWT…IQTI`, hash `cfb03117…9e25`) and a second one (key 0x00..0x1f,
  groupId `6f1c2b8e-3d4a-4f5b-9c6d-7e8f9a0b1c2d` → `3LzQ_IsXcyHp8SiAV9FGqdB_TQmU1C8PXkjjvBbDTIA`),
  both also computed independently with Python's hmac/hashlib.
- *Same merge as a sync file:* the fetched document goes through `SyncRepository.apply` (re-read and
  merge in one transaction), so Nearby, sync files and the server share one write path. "Content
  differs" compares canonical `SyncDocument`s (`SyncMerge.normalize(remote)` vs the merge), never
  bytes, so a fresh envelope salt or `createdAt` doesn't cause an upload. A merge that fails
  `SyncValidation` is never uploaded: every phone would refuse the whole document.
- *Conditional GET:* after each success `group_sync` keeps the rev and the SHA-256 of the canonical
  document both sides then held. When this phone's data still hashes the same, the GET carries
  `If-None-Match: "<rev>"` and a `304` ends the sync (nothing new on either side); any local change
  means a plain GET, so a change is never skipped.
- *412:* three tries in one sync, then "Other phones kept syncing" (waits for the next trigger).
  Statuses: 401 wrong key; GET 404 = no document; any other 4xx (or a PUT 404) = no sync server at
  that address; 413 too big (also checked before sending, 8 MiB); 429/5xx/IO/timeout transient (the
  worker retries with exponential backoff from 30 s, eight attempts); a 200 without `ETag` is not
  trusted. `Retry-After` (seconds, or an HTTP date) on 429/503 is honoured: when it is longer than
  the next backoff, the worker queues a fresh run with that initial delay behind itself (APPEND on
  the unique work, so the current run succeeds) instead of `Result.retry()`. Error bodies are read
  only for a 503: `{"error":"relay_full"}` (the group cap) becomes `SERVER_FULL`, "The sync server
  is full", retried no sooner than its `Retry-After` (3600 s) and flagged with the Players dot,
  since only the server's owner can fix it. Version gaps come from `SyncFileException.version`
  (new, nullable), not message text.
- *Address:* BuildConfig `SYNC_SERVER_URL` from the Gradle property `goa.syncServer` (default in
  `gradle.properties`), bound as `SyncServerDefaults` in `app`. A per-group override and an on/off
  switch live in `group_sync`; the override is stored only when it differs from the default, and
  an invite carries `s=` only then and only while this phone's server sync is switched on. Re-joining the same group by an invite without `s=` keeps the
  override; another group starts from the default with a clean status. Release builds accept only
  https; debug also `http://10.0.2.2|localhost|127.0.0.1`.
- *Triggers:* the activity coming on screen (`MainActivity` lifecycle; at most once a minute, so a
  rotation doesn't sync) and every 5 min while visible, 15 s after the last change (Room
  invalidation tracker on the synced tables + rating constants), hourly with a network constraint,
  "Sync now" (no network constraint, so the outcome shows), and a new server or group.
- *One Sync now:* with the server switched on, the Group screen's primary Sync now and the Players
  tab's sync icon queue a server sync (`SyncServerControl`, core:data, bound to the scheduler);
  Nearby moves to a secondary "Sync at the table (no internet)". Without a server nothing changes.
  The card has no button of its own.
- *Joining:* with a server switched on, joining queues the sync on the same unique work
  (`syncAndWatch`: no network constraint, expedited on API 31+ where no foreground service is
  needed, never retried) and the ViewModel only watches its `WorkInfo`; leaving the screen stops
  the watching, not the sync. The worker reports `synced` and a summary of what arrived in its
  output data. Only when data arrived does the Nearby first sync stay closed; nothing on the server
  yet, or the server unreachable: the Nearby first sync opens as before.
- *Manifest:* `INTERNET` declared; Google's datatransport logger (code scanner) stays off by
  removing its `CctBackendFactory` registration; WorkManager's startup initializer, foreground
  service and `FOREGROUND_SERVICE` removed (WorkManager starts from `GoaApplication` with Hilt).
- `SyncDocument.VERSION` unchanged (no synced type changed).
**Note (hands-on, 2026-10-25):** the sync file envelope carried the group's name in clear; uploads to
the server now leave it empty (`encodeFile(withGroupName = false)`), so the server sees only the group
id, version, time and ciphertext. Shared sync files keep the name (a stranger's phone says which group
to join).

## ADR-037 — Game-state review: the game so far, built by the engine from its own views (2026-10-25)
**Context:** The owner: "For puzzles and playing the game it is important to let players review the
game state e.g. what cards have been played." The game screen had a text log and a per-hero sheet, but
no view of the cards each hero played turn by turn, the round's state at a glance, or earlier boards.
The log's words could be parsed for some of it, but a card swapped, flipped facedown or played as a
second card (Emmitt) would be wrong or missing, and nothing there guarantees hidden information.
**Decision:**
1. **Engine contract** (additive, core/game/CONTRACT-CHANGES.md): `GameSession.review(viewers)` returns a
   `TurnReview` per turn (each hero's card at the reveal in acting order, the turn's events, the end of
   round) and `positionAt(round, turn, viewers)` the board at a turn's start; `GameView.actedThisTurn`.
   `EngineSession` keeps references to committed checkpoints at turn boundaries (they are never
   mutated, so this costs a pointer per boundary and nothing on the AI's forks) and builds every card
   through `Views`, the same code as the live table. So the review cannot show more than the viewer saw
   then (p.4: played cards hidden until the reveal; hands, tucked items and facedown cards hidden).
   `ReviewTest` proves it: no card id outside what the viewer's live views ever showed, and identical
   reviews for games that differ only in hidden cards or in which card was tucked.
2. **Viewers** merge like the screens' views: the person's heroes in play; every seat in a puzzle (its
   hands are open, PRODUCT §10).
3. **UI** (`feature/board` `play/review/`): a top-bar Game state action opens a full-height sheet with
   Now and Turns tabs and a read-only rewound board; the ViewModels build the review on the engine thread
   only while the sheet is open. Card taps go through one `onOpenCard(cards, index)` callback (the card
   sheet today) so a shared card viewer can replace it.
4. **Rewind** shows the start of each turn only (the kept checkpoints), not every decision: turn starts
   are where a player looks back, and finer steps would mean replaying or keeping many more states.
**Consequences:** A long game keeps about three states per turn in memory (a few MB at worst); they are
not saved (replay rebuilds them). The rulebook forbids notes at the table (p.4 Table Talk), and the
history of earlier rounds is more than a player would remember; it is the log's own content (already
shown) and the Expert AI remembers cards shown since each level up, so it is offered as a learning aid;
the owner may want a switch to hide earlier rounds for "table rules" play.

## ADR-038 — oldboi is a second build machine (2026-10-25)
**Context:** The owner asked to move the project from the Windows PC (`Megalithic`) to the home server
`oldboi` (Ubuntu 26.04, x86_64, 8 cores, 7.6 GB RAM, KVM), which already runs the sync relay (ADR-036)
and T3 Code, keeping Megalithic intact until oldboi is proven.
**Decision:** oldboi gets the same toolchain: OpenJDK 21 (the build ran on the Studio JBR 21 so far,
ADR-010), the Android SDK in `~/Android/Sdk` (platform 37.0, build-tools 37.0.0 and 36.1.0, NDK
28.2.13676358 — AGP 9.4.1's default, which strips the native libraries from dependencies; without it
the APK is 600 KB larger), the release keystore in `~/.goa-signing/` (mode 600), the catalog-import
cache, and a `goa_api36` emulator. Builds run through `goa-gradle` (`~/.local/bin`), which
starts `./gradlew` in a `systemd-run --user --scope` with MemoryHigh 4G / MemoryMax 5G / swap 2G, and
`~/.gradle/gradle.properties` allows 2 workers: the first full check run (4 workers, uncapped, each
Robolectric JVM up to 2 GB) filled RAM and swap and the OOM killer took Claude Desktop and T3 Code.
The checkout fetches through the read-only deploy key and pushes through `gh` (HTTPS). `gradlew` is now
committed as executable. Claude Code and T3 Code run there with this repo registered as a project.
**Verification:** 0.6.0 (`8f9d36f7`) built on oldboi has the same 1,009 entries with the same CRCs as
the APK Megalithic published, an identical zip body and central directory, and the same signing
certificate (SHA-256 `076d927e…24ee95`); only the signing block's bytes differ. On oldboi, through
`goa-gradle`: all 3,163 JVM tests pass (Android modules plus `core:model`/`domain`/`game` and
`catalog-import`), `verifyRoborazziDebug` finds no screenshot differences, and lint, detekt and ktlint
are clean. Non-interactive ssh has no locale, which made Java write ASCII-only file names (the test
report for "Hold My Saké" failed), so `~/.goa-env` sets `LANG=C.UTF-8`. systemd-oomd watches the
user session (memory pressure over 50% for 20 s kills the busiest cgroup), so builds from other
projects on oldboi have to take turns with this one.
**End-to-end tests don't fit:** the headless emulator (software rendering of the 1344×2992 screen)
exceeded a 4 GB cgroup with a 2 GB guest and 4.5 GB with a 1.5 GB guest, partway through
`AccessibilityChecksTest`; only `AppSmokeTest` passed. `goa-emulator`/`goa-e2e` stay on oldboi for
smoke checks; the full `connectedDebugAndroidTest` run stays on Megalithic or the phone.
**Consequences:** Either machine can build and publish an update that installs over the other's. One
Gradle build at a time on oldboi, always through `goa-gradle`; it is slower than Megalithic. Megalithic
keeps everything until the owner decides to clear it.

## ADR-039 — The computer's strength is a 1–10 slider; a tuned evaluation (2026-10-25)
**Context:** The owner asked to "improve the ai and give the player a difficulty slider". The computer
played at four levels (ADR-035); Expert beat Hard only 60–68%, more search bought little, and the
evaluation's weights were set by hand.
**Decision:**
- **Contract (additive, CONTRACT-CHANGES.md):** `Controller.Ai` gains `strength: Int` (1..10,
  `AiStrength`), defaulting to its level's `AiLevel.strength`, so a save that carries only the level
  loads as Easy 2, Normal 6, Hard 8, Expert 10. `AiLevel` stays as the band, for the words: 1–3 Easy,
  4–6 Normal, 7–8 Hard, 9–10 Expert (`AiLevel.of`). `AiPlayers.forStrength` / `deterministic(strength)`;
  `PlayEngineModule`'s factory takes the strength (seeded per strength).
- **UI:** New game's level switch becomes a Material 3 slider with a tick per step, the value and band
  above it ("7 · Hard"), Gentler / Stronger under the ends and the band's note under it (1 and 10 have
  their own); TalkBack reads "Computer strength, Strength 7 of 10, Hard". Default 5; after that a
  new game starts at the strength of the last game started (`AppSettings.computerStrength`, a device
  setting; a form restored after process death keeps its own). Advanced: one
  slider per computer seat. The strength shows wherever the level did ("Computer · Hard 8").
- **Evaluation:** the score is a sum of named terms with scales. Fitted to self-play outcomes
  (logistic regression, `FitTest`), a hero's static exposure said almost nothing about who wins; the
  searching strengths use exposure × 0.3 and minion opportunity × 2 (`TUNED`), which won 61% / 64% /
  59% against the old Normal / Hard / Expert.
- **Ten steps**, each adding one lever that measured, all on mirrored tournaments over all 32 heroes
  (AI.md "Strengths", "Measured strength"): three static steps with fewer slips each (1 gentler than
  the old Easy), a static player that sees every enemy, the first look-ahead, Normal, every choice
  played to the end of the turn, Hard, Expert's samples and memory, Expert. Every adjacent pair's
  rate is above 50% on line-ups not used for tuning (58.9% to 77.1% below the top step; the top step
  (10 over 9) 55.7%, 50.7–60.6% over 384 games).
**Alternatives:** interpolating the old knobs evenly between 2 / 4 / 6 / 8 (measured: steps of 47–55%
between Hard and Expert, inverted pairs); more samples (24) and wider candidate lists above Expert,
a longer horizon, no mixing, a sharper opponent model, played-out upgrade choices: all measured even
or worse with Expert (AI.md "What changed in v0.7"), so 10 is Expert and the old levels moved up
to the strengths their profiles measure at.
**Consequences:** Every saved game against the computer keeps loading; its seats play the tuned
evaluation (stronger than before at Normal, Hard and Expert; Easy unchanged). The coach (Hard
analysis) uses the tuned evaluation. Device budgets are unchanged (Expert 4 s per card play at most;
AI.md "Budgets"). The top end is flat: the next gains need a better evaluation of set-up heroes and
round plans, not more search.

## ADR-040 — Gydion's spellbook at the game table (2026-10-25)
**Context:** The owner: "Missing the spell cards for gideon". The catalog has Gydion's 22 spell cards
(hero JSON `extras`, landscape scans) and the engine plays them, but at the table a Gydion player saw
only counters ("Spellbook 19 · Spells removed 3"): not which spells were in the spellbook, which were
cast, or which Prepare Spells would add. Card images drawn in a portrait frame shrank a landscape spell
to a strip with empty bands, in the cast question and the card focus viewer alike.
**Decision:** The engine's views carry a hero's extra cards by place: `HeroView.extras:
List<ExtraPlaceView>` (`place`, `count`, `cardIds`, `open`), built in `Views` from `Zone.EXTRA` and
`CardInst.tag`, so the live table, merged views, the Game state review (ADR-037) and puzzles share one
visibility. A hero module declares its places (`Registry.extraPlaces`, `ExtraPlace(tag, open)`); a place
that is not open names its cards to the hero's own seat only. Gydion: `spellbook` (not open — Prepare
Spells: "Only Gydion can look at the cards in the spellbook", so not even a teammate, p.4), `removed`
(open — "remove it from the spellbook faceup"), `box` (open — the spell cards are public components;
the game starts with an empty spellbook, designer on BGG 3491113). The engine still keeps no hidden
information here (rulings/gydion.md 3: the spellbook's contents follow from the removed and unadded
spells); the views follow the card's words. The UI (`play/table/SpellbookSection.kt`) shows the groups
as the official images on the hero sheet and the review's Now tab; the cast question shows the spells
as cards ("Cast Magic Missile"). Card shape: the catalog has no orientation field, so
`ui/cards/CardShape.kt` takes the spellbook id scheme (`<hero>-spell-…`, the importer's
`CardMapping.spellId`) as landscape and `CardShapeTest` checks every bundled scan against it; a
landscape card keeps a row's height and is wider, and the card focus viewer sizes each card at its own
aspect. The board sandbox lists Gydion's spells after his deck to measure with (his deck cards carry no
Movement, Range or Radius of their own). An unlocked Ultimate is shown as its card (p.16: it lies
faceup on the dashboard).
**Alternatives:** an orientation field in the catalog measured by the importer (touches the import
pipeline and every hero JSON for one hero; the test guards the id rule instead); measuring each image
when it loads (the card would jump in size as it grows out of its thumbnail); Gydion-named view fields
(a future hero with extras would need another contract change); the spellbook open to all since it is
derivable (the card says only Gydion looks).
**Consequences:** Additive contract change (CONTRACT-CHANGES.md); old saves load unchanged (views are
rebuilt, never saved). A future hero with extras declares its places and, if its scans are landscape,
extends the shape rule (CardShapeTest fails until it does). The hero chip shows no spellbook count (the
strip is S3's and has no room; the counts are on the sheet).
**Extended 2026-10-26 (`feature/v08-spellbook-anytime`), "at any point":** the owner: "The player
choosing Gideon should be able to view their spell deck at any point." Reaching the book meant finding
Gydion's piece or chip (while a question makes his piece an option, the tap answers it instead) and
scrolling the hero sheet. Now:
1. **The table:** a Spellbook control per hero in `TableUi.mine` with spell cards, in the map buttons'
   column under Fit and Flip (never over the round at a glance, the turn track or the hero strip; shown
   with the panel hidden too): the hero's official deck symbol (ADR-042) and the spellbook's count on a
   small landscape card. It opens `PlaySheet.Spellbook`, the groups above from the same `extrasGroups`,
   so visibility stays the views' (`TableUi.mine` decides only whether the control is there; a teammate
   or an opponent gets none). An opponent's Gydion: "Open the spellbook" on his hero sheet, the same
   sheet with a facedown count. The review's rewound board carries the control built from that board's
   view (`positionAt`), never the live one.
2. **The cast question says why** (engine, additive, CONTRACT-CHANGES.md): `DecisionContext
   .unavailableCards` lists the asking card's spells that are not options, from the same checks
   (`Spellbook.whyNot`: removed faceup, Prepare Spells; not added yet, designer on BGG 3491113; its action
   forbidden or unable to start, `Game.primaryUnavailable`, which `actionAvailability` now shares). Built
   only while the question is pending (`askAlways`), so replays and the AI's runs skip it. The panel
   shows those spells dimmed with one line each; the sheet marks the options "Can be cast now", only on
   the person's own question (another seat's options would name its spellbook).
3. **Before the game**, where a player chooses Gydion: New game's "You play" row and the line-up chip's
   menu (New game and New board share it) open the 22 spell cards by tier from the catalog in the same
   sheet; the draft's hero peek (feature/draft can't use feature/board) opens the catalog's hero page at
   its Spellbook (`HeroDetailRoute(heroId, section = SPELLBOOK)`), reusing that layout rather than a
   third copy.
**Alternatives:** a top-bar action (the bar already holds Take back, Game state, Log and More, and a
word would be squeezed); a tab in the Game state sheet (two taps, in a sheet about something else);
letting the sheet answer the cast question (two places to answer one question; the panel stays the only
one); a count on the hero chip (the strip gives way to the turn track after the reveal).
**Extended after the hands-on pass (2026-10-26, `fix/v08-table-polish`):** in a real game the sheet was a
flat list by colour with the Tiers mixed, two cards a row with a third of the width empty, and nothing
said which spells the cards in hand could cast (`22-book-r1.png`, `30-book-22.png`). (1) The grid's
width is whole pixels: three columns rounded up one by one came to a pixel more than the row and the
third card wrapped (at font scale 2 the second did) — the column count did react to the font scale, the
wrap hid it. (2) The live and review sheets list each group by Tier under a small head ("Gold (no tier)",
"Tier I"…"Ultimate", `spellTierTitle`, shared with the pre-game sheet), the engine's order kept within a
Tier; the viewer swipes the whole group. (3) Gydion's own player sees under each spell in his spellbook
the cards in his hand that name it: "Cast with Lesser Evocation" (`castWith`). The link is the catalog
card text's own quoted names matched to the spell cards' names (`namedSpells`; apostrophes aside: the
cards print "Midas Touch", the spell card "Midas' Touch"), the words the engine's `GydionHero` registers
from; a test checks every quoted name resolves and spot-checks the engine's lists. Never shown to another
seat (the hand is hidden, p.4; only Gydion looks in the spellbook): only for `TableUi.mine` and only from
the hand the view gives that seat; screen tests check an opponent's sheet has no "Cast with" and no
spell of the book. A pending cast question's mark replaces the line. Rejected: a view field from the
engine's registration (a contract change in core/game, where another stream is working on the cast
preview, for words the catalog already carries). (4) The hero sheet sums the spellbook up (ADR-044
extended).
**Extended after the hands-on pass (2026-10-26, `fix/v08-cast-preview`), "say what it will cast":** in a
2v2 on an S25-sized emulator, "Skill, primary action" on a card naming several spells cast the only one
that could be cast — and took its only target — with no question, six times (Cantrip → Expeditious
Retreat, Lesser Transmutation → Midas' Touch, Lesser Evocation → Fireball on Tigerclaw, defeating him),
so the cast question's reasons (point 2) never appeared; and Elementary Enchantment cast Suggestion with
no enemy hero in radius, doing nothing but spending the spell (right by ruling 5, unannounced). A new
question would break saves (answers replay by question order), so the action question itself says it:
4. **The preview** (`DecisionContext.primaryPreview`, CONTRACT-CHANGES.md): the spells the card can
   cast now (`Spellbook.preview`, the same `whyNot` as the cast question), the others with why, and when
   exactly one can be cast, its only target and whether it will do nothing. The engine tells these by
   one probe of the action on a copy (`primaryProbe`, shared with `primaryBlocker`): the first unit
   choice with a single option, and a whole-state comparison when the text runs out without a question
   (the change stamp misses coins); a script may say why it did nothing (`ActionScope.nothing`, also a
   log line). Generic: any card's primary gets its only target and "will do nothing" the same way.
   Hidden information: the probe stops telling the moment the text reads another hero's hand
   (`Game.hand`, `forceDiscard`): Cloud Kill's "discards a basic card, if able" never reveals whether
   one is held.
5. **The panel** (`CastPreview.kt`): under the Skill chip, the spell it will cast as its official card
   (tap to read it), "Casts Fireball", "Its only target: Brogan", and the warning on the error
   container ("No enemy hero in radius 3: Suggestion will do nothing and is removed from the spellbook
   (Prepare Spells)."); with several spells, their cards and "you choose which next"; the card's other
   spells one line each with the engine's reason, also when no spell can be cast (instead of only "no
   spell of this card can start"), unless every spell has the same reason the action's line already
   gives (an empty spellbook). Only on the person's own question, as the whole panel.
**Alternatives:** always asking which spell, even for one (the save-replay break, and a question with
one answer); a confirmation after choosing Skill (a new question too); the warning only in the log
(after the fact, which is what the player hit).
**Extended after the hands-on re-check (2026-10-27, `fix/v08-handson-2`):** the sheet's Tiers share a
row when they fit (`TierRunsGrid`; in landscape Gold and Tier I, three each, each left a third of the
row empty) and the grid takes up to six columns, never under 104 dp a card; the line under a spell
("Cast with Elementary Evocation") wraps to two lines and steps its size down instead of an ellipsis.

## ADR-041 — The game table after the reveal: a turn track of the played cards, and the card as the panel's content (2026-10-25)
**Context:** The owner: "We are still missing a clear indication of the game state after everyone has
played their cards", and "in the board game we don't need to rewrite text that is clearly displayed on
the card, rather we just need to improve how we serve and show the cards". After the reveal the panel
said "Revealed: Wasp 10 · Tigerclaw 9 · …" in one grey line, and once the next question came the
table no longer showed which card each hero played, who had resolved, who acts now and next. The
choose-action panel restated the rules beside big buttons ("Movement 4 — Move up to this many
spaces (p.11)") and the panel repeated the log ("Wasp chooses movement…").
**Decision:**
1. **Turn track, built from the engine's view.** `TurnTrack.kt` maps `GameView` (`initiativeOrder` =
   the unresolved heroes in acting order, `acting`, `actedThisTurn`, `HeroView.played` / `alsoPlayed`
   / `resolved` / `initiative`) and the current turn's events (`CardsRevealed` for the order and
   initiatives at the reveal, `ActionChosen`, `Defeated`) to slots: DONE (the card on this turn's slot,
   so a card resolved facedown stays facedown), NOW, NEXT, LATER, PASSED (no card), SKIPPED (revealed
   but neither resolved nor still to resolve: discarded unresolved, p.10). Ties are marked among the
   heroes still to act (the acting hero's tie is settled). No engine field was added: everything is in
   the views and the events, which are what the person may see (p.4) and the log's own content.
   `TableUi.turnLog` carries the events of the latest two turns (both view models pass it).
2. **Cards as the strip** (`TurnTrackView.kt`): the official card scans with the initiative badge over
   the printed number, the portrait, name and team shape, and the state as a word on a band across the
   card's foot, never colour alone. It replaces the hero strip from the reveal to the end of the turn,
   and unlike the strip it stays when the panel is hidden (compact), because the turn's state is what a
   player looks for with the whole board in view. Tap = the card focus viewer over the turn's cards;
   long press = the hero (the strip's old tap); TalkBack has both. A "NOW" tag marks the acting hero's
   piece on the map (fixed size, outside the zoom).
3. **Moments in words** (`tableMoment`): state-derived, not timed (no toast to miss, nothing a test
   clock can skip): the reveal until the first hero chooses an action (who acts first, p.7 ties), the
   end of a round while its steps run (p.8), a turn over with its cards on their slots, a round over
   with its push and level ups, until the person has played their card. Shown at the top of the panel
   (a polite live region) and in the hidden panel's peek while the computer acts.
4. **The card is the panel's content.** A question asked by a card shows the official card beside its
   answers; action chips carry the game's icon and the card's value, and only rules no card prints
   (Fast Travel's condition, Hold, Clear, primary-only text) in a few words with the page. Tap targets
   over the card's printed action icons were considered and rejected: the scans differ in crop and the
   icon column's position, so the hit areas would not be reliable. Defend shows the attacker's card and
   the hand's cards with the verdict under each; few cards are shown larger; the computer's move shows
   its card. `panelWorthy` keeps out of the panel the log lines the table already shows (the reveal, the
   action chosen, moves); the log sheet keeps every line.
**Consequences:** the top of the portrait table is about 40 dp taller after the reveal (cards with names
instead of chips); the map's inset follows it. Level, coins and hand size are on the strip before the
reveal and in the hero sheet (long press) during the turn. The scripted test game (`FakeGame`) now
reports `actedThisTurn`, the engine's shrinking `initiativeOrder` and `initiative`, and plays cards in
its skipped-to turn 4. Large text puts the asking card above its answers.
**Extended after the hands-on pass (2026-10-25, `fix/v07-handson`):**
5. **A missing action says why, in the engine's words.** Playing Gydion's Cantrip on turn 1 offered
   only Hold with no word why (the spellbook starts empty, rulings/gydion.md 1), and a player thinks the
   app is broken. `Actions.actionAvailability` now builds the options and, for each action the card
   prints that is left out (its primary; a printed secondary Movement or Attack), an
   `UnavailableAction` (`DecisionContext.unavailable`, CONTRACT-CHANGES.md) from the same checks: the
   effect that forbids it (`actionForbiddenBy`, named by its faceup card: "Its Skill is forbidden by
   Arien's Spell Break"), or the step where the primary stops (`primaryBlocker`: the probe's `Fizzle`
   reason, "Its Attack can't start: no target in range", source "p.10, FAQ" — p.10 "Mandatory and
   Optional Steps" and the FAQ's "you may not perform the action at all"; a `Fizzle` may carry its own
   source, as Gydion's empty book does: "designer, BGG 3491113"), or p.14 for a played Defense card. One
   pass gives both, so a reason can't drift from the options; the AI's other queries skip the words
   (`explain = false`). The reasons only name what the person may see: effects in force come from faceup
   cards, Ultimates, markers and pieces (a facedown card loses its effect, p.10), fizzle reasons describe
   the board, and Gydion's book count is public (ADR-040); `UnavailableActionsTest` checks that enemy
   hands that differ give the same reasons. The panel shows each as one line under the chips (a forbidding
   card opens on tap); the UI's own guess ("No Attack: no unit you may target is in reach…") is gone.
   The attack helpers now say where the target was missing ("no target adjacent to you" / "no target in
   range"; the log's "… stops:" lines read the same).
6. **The card focus viewer no longer retypes the card.** The sheet under the big card repeated its
   name, "Basic Gold", the values and the whole text. It now keeps only what the card doesn't print (the
   question, caption, verdict, why it is dimmed, what choosing it means, the next Tier's cards, its item,
   a Handicap card's basis) and "Read the card as text", collapsed, like the catalog viewer (ADR-042 §3).
   The sheet is as tall as its words, at the bottom, and the card takes up to 60 % of the portrait height
   (50 % with large text). TalkBack reads the card's name, kind, values and text on the card's node.

**Extended after the hands-on re-check (2026-10-27, `fix/v08-handson-2`):**
7. **The person's own question first, and from its top.** At font scale 2 the end-of-round summary
   filled the panel and the Minion Battle's Confirm was below the fold; ADR-045 §8 had moved it for the
   level up only. Now, whenever the question is the person's own (game and puzzles), the moment (reveal,
   turn over, round ending) follows it. A new decision scrolls the panel back to its top (it opened the
   Keep question mid-scroll, its header hidden); the same decision composed again keeps the scroll.
8. **No target, in the card's words.** "Its Attack can't start: no target" said nothing while units were
   in range but next to Gydion or a friendly unit. The attack helpers now take the reason from the
   target prompt, the card's own condition (`noTargetReason`: "no hero in range with a Bounty marker and
   no unit adjacent to you" for a "Choose one —" card), and a few cards give theirs (Fireball: "no target
   in range that isn't adjacent to you or to a friendly unit"; Gydion's other spells, Dodger, Garrus,
   Tali, Nebkher, Snorri). Wording only: the same checks, the same fizzles, no question added.
9. **Zone labels clear of the game table's buttons.** The labels kept clear of the sandbox's corner
   only; the game table's Fit / Flip / Spellbook column sits under the hero strip and grows with the font
   scale ("Blue Throne" ran under the zoom button), so the table passes the column's bounds.

## ADR-042 — Styled on the official look: the cards as the cards, the rulebook's banner and heads (2026-10-25)
**Context:** The owner: "Lean on the original assets throughout the app, the app should be styled
similarly, and only deviate where it clearly improves ui/ux. E.g. in the board game we dont need to
rewrite text that is clearly displayed on the card, rather we just need to improve how we serve and
show the cards to the user." The app's look ("Sunken bronze") was original throughout; the hero page
restated every card as a text tile ("Card RED-2A · Skill · 3+ · Ranged · +1 Attack").
**Decision:**
1. **Official graphics come in through the importer**, never by hand, each listed in
   `official/SOURCES.md` with its source (`tools/catalog-import`, `UiAssets.kt`):
   - **Deck symbols** — source 1's hero logos (`src/lib/images/logos/<id>.png`, ≤ 256 px). Accepted
     only when, against all 32 card backs (source 2's last scan per hero), the logo's own card back
     is the nearest by ≥ 1.3× (cropped to the symbol, brightness standardised plus colour, 12×12
     grid; the logo's dark outline eroded first). All 32 pass, lowest margin 1.42 (Xargatha); the
     card back for Arien also matches the dashboard on rulebook p.6. `Hero.symbol` (null when a
     logo fails), REPORT.md "Deck symbols".
   - **Item icons** — source 1's `item_*.png` (the sketched icons at the foot of every card; checked
     by eye against the scans' item slot).
   - **Board symbols** from the pinned rulebook PDF (SHA-256 pinned), by PDF page and image object
     with their pixel size checked: hero Spawn points (Red's gear, Blue's star) and the six minion
     Spawn point symbols (printed p.6, "Place Hero Miniatures" / "Place Minion Miniatures", in the
     captions' order Ranged, Melee, Heavy), and both faces of the Tie Breaker coin (p.5). PDFBox
     extracts them with their soft masks (transparency).
   - **Licences:** the community repos have no licence and the content is Wolff Designa's, like the
     card scans and portraits already bundled (ADR-006, ADR-034): fine for our builds, a public
     release needs permission. The rulebook graphics are Wolff Designa's own, same terms.
2. **The look** (docs/DESIGN.md "Steel and bronze"): the rulebook's steel-blue banner is every top
   bar (both themes); section heads are copper Cinzel small caps like the rulebook's; text the game
   prints (card text, rulebook excerpts) is set in **Crimson Pro** (OFL, an open Minion look-alike;
   Modesto and Minion are commercial) and card text sits on the cards' parchment. Cinzel stays as
   the Copperplate/Modesto stand-in, Inter for the app's own words. New tokens are checked by
   `ContrastTest`.
3. **Show the cards, don't restate them.** The hero page's Deck is the card scans in a grid by colour
   and tier (tap = viewer); the card viewer shows the scan and, under it, only what the card doesn't
   print (the Handicap basis, what its item icon gives) with "Read the card as text" for the values
   and text; the draft's hero peek shows the five starting cards as scans. The data stays for search,
   filters and TalkBack: each scan is one node reading the card's values and full text. Trivia asks
   about printed numbers, so its question stays text (the scan would answer it) and the answer shows
   the scan (as it already did).
4. **Deck symbols** where a hero is named: hero page header, catalog tiles and rows, draft peek. The
   original sigils remain only as the fallback.
5. **The board** draws the official Spawn point symbols as markings under the pieces: faded and
   partly desaturated toward the Zone fill and smaller than a piece (a piece on one hides it), so
   empty Spawn points never read as units (integrator review: full-colour symbols at piece size did).
   Hero Spawn points are the gear/star (shape tells the teams apart); minion Spawn points add a thin
   outlined team shape with the type's original glyph, because the printed symbols of one team are
   too alike at ~38 dp hexes to tell melee, ranged and heavy apart. Minion pieces keep their original team disc and
   type glyph for the same reason. The board screens' compact top bar takes the steel banner.
**Deviations kept on purpose:** dark canvas by default (table lighting, not the white page); lighter
copper and dimmer parchment in the dark theme for contrast; the app's vector icons inside card text
(the official item icons are grey sketches that vanish at text size and can't take a tint); card
names repeated under a scan only while it is under 140 dp wide.
**Consequences:** the catalog's `dataVersion` is 4 (`symbol` added to every hero file). 48 small
images added (≈ 420 KB). Every screen's screenshots changed (banner, heads); the game table (S3's
play/table) inherits banner, heads and tokens without layout changes. `core:testing` gained
`BundledAssetImages`/`bundledHero` for screenshot tests that show official images.
**Extended after the hands-on pass (2026-10-25, `fix/v07-handson`):** the Tie Breaker coin is the
official coin face wherever the game table shows it, not only in the draft: the HUD (22 dp, about the
face's own 76 px) and New game's coin-flip dialog (64 dp, where it was a plain team-coloured disc),
with the app's team shape on a small badge at the coin's foot, as on the board's pieces (team never
by colour alone; the printed gear and star are shapes too, but the rest of the app speaks diamond and
circle). The old shape-on-a-bronze-ring stays as the fallback while the face loads.

## ADR-043 — The web app: a PWA for iPhones on GitHub Pages, running the same Kotlin (2026-10-25)
**Context:** The owner: "Create a version accessible to someone on an iPhone. A webapp perhaps? Its
fine to host it publically there is also a tabletopia version released publically. Alright let's
move it to public and host it on github pages". The group's iPhone players can't run the Android app
(ADR-027's stats page was the stopgap); the repo `QuintonD/goa-companion` is now public.
**Decision:** (1) **A PWA, not native iOS**: friends open it in Safari and "Add to Home Screen"; it
works offline after the first visit. (2) **One implementation of every rule**: `core:model`,
`core:domain` and `core:game` become Kotlin Multiplatform (jvm + js) and the browser runs the same
code (catalog models, Elo, meta, draft, timer, trivia, sync merge/validation, engine, AI, puzzles);
the web layer never re-implements a rule. (3) **UI in Kotlin/JS + Compose HTML** (real DOM
controls, so text input, scrolling and VoiceOver behave natively on iOS). (4) **Hosting: GitHub
Pages** (`https://quintond.github.io/goa-companion/`), deployed by GitHub Actions; official card
images and artwork are published with `official/SOURCES.md` attribution in About. (5) **Sync:** the
browser is one more group member of the oldboi relay (ADR-036): fetch, open, merge, validate, seal,
upload, byte-compatible with the phones; no Nearby on the web.
**Supersedes** PRODUCT.md's iOS non-goal and, in part, ADR-030 (the hub line's server-side web app).
**Consequences:** One ADR for the web round; each stream appends an "Addendum (stream)".

**Addendum (Shared core, F1, 2026-10-25):**
**Decision:** `core:model`, `core:domain` and `core:game` are Kotlin Multiplatform with a `jvm`
and a `js` (IR; browser library + Node tests) target, through the `goa.kmp.library` convention
plugin. The Android modules consume the `jvm` variant; nothing about the app changed.
1. **No files moved.** `src/main/kotlin` is `commonMain`, `src/test/kotlin` is `jvmTest` (the
   existing JUnit suites, unchanged and JVM-only), so branches editing the engine and AI still
   merge. Platform code sits in `src/jvmMain` / `src/jsMain`; only the JVM-only sync files moved
   there (`SyncCrypto`, the Nearby `sync/protocol/`). `:core:x:test` still runs the JVM suites (an
   alias of `jvmTest`); `allTests` adds Node. `java-test-fixtures` can't live on a multiplatform
   module, so the in-memory sync transport is `:core:domain-testfixtures` (same source directory).
2. **Crypto stays on the platform; everything around it is shared.** AES-256-GCM and gzip are a
   `suspend` `SyncCipher` (WebCrypto and `CompressionStream` are asynchronous; never AES in plain
   Kotlin). The phone's implementation is `JvmSyncCipher` over the unchanged `SyncCrypto`; the
   envelope, key derivation, labels, error mapping and validation are one shared `SyncFileCodec`,
   which the phone's synchronous `SyncCodec` runs without suspending. SHA-256, HMAC and HKDF are
   plain Kotlin (`SyncHash`), so the relay token, group tag and file key are derived by one
   implementation everywhere (equal to javax.crypto on random inputs). `SyncVectors` pins the bytes
   the old code produced (seal, sealed file, token vectors, the document's JSON) and
   `SyncCipherConformance` checks any cipher against them: the browser's must pass it.
3. **Determinism across platforms, found by the parity tests** (`commonTest`: each engine's output
   hashed and compared with the JVM's on Node):
   - *Elo* used `10.0.pow(x)`; the JVM's intrinsic and V8 differed in the last bit (ratings differed
     at the 15th digit, and phones with different chips could too). Elo now uses `PortableMath.pow10`
     (fdlibm `exp`, `+ - * /` only): the same bits on every phone and in every browser. Ratings move
     by at most a few ulps (none for gaps under 200 points); every Elo test passed unchanged.
   - *Synced Doubles* were written `1200` by Kotlin/JS and `1200.0` by the phones; the JSON text is
     the merge tie-break, so `EloConfig` now writes Doubles with `CanonicalDoubleSerializer` (the
     JVM's own `toString` on the phone: byte-identical output).
   - `HashMap`/`HashSet` iteration differs between JVM and JS; the audit found none whose order
     reaches an outcome (the game, AI, puzzles, drafts, trivia and merges hash alike on both).
   - The AI's soft-max picks and evaluation sigmoid used `kotlin.math.exp`. WebKit's `Math.exp`
     differs from V8's in the last bit for 9 % of inputs (18 716 of 200 000, Playwright WebKit vs
     Node; `Math.pow` for 51), and Android's bionic differs from the JVM's intrinsic too, so a seeded
     AI could pick differently in Safari than on a phone. The AI now uses `PortableMath.exp` (three
     call sites in core/game/ai): seeded games at every level, Hard and Expert search included,
     choose alike on the JVM and on Node (`GameParityTest`), and by construction in Safari.
     Node runs the engine ≈3–4× slower than the JVM and Hard/Expert search ≈7× slower: the web
     runs it in a Worker, and the wall-clock budgets make the strong levels search less there.
4. **Resources** are embedded: the puzzle answer keys stay files (PuzzleBookTest rewrites them) and
   `EmbedTextFiles` generates `PuzzleKeyFiles` from them for both platforms.
5. **JVM-only API replacements in shared code:** java.time → kotlinx-datetime (`GameNight.date` is
   now a `kotlinx.datetime.LocalDate`; the Meta screen converts it), UUID → `kotlin.uuid`,
   java.util.Base64 → `kotlin.io.encoding`, URLEncoder/URLDecoder → `FormUrl`, `java.net.URI` →
   `UriHost` (both held to java.net on a fuzz corpus), `String.format` → hex helpers,
   `synchronized`/`ConcurrentHashMap`/`System.nanoTime` → `synchronizedOn`/`concurrentMap`/
   `monotonicNanos`; `javax.inject` dropped from core:domain (unused).
**Consequences:** Node (24) and Yarn are downloaded by the Kotlin Gradle plugin into
`GRADLE_USER_HOME` through repositories declared in settings.gradle.kts; set `YARN_CACHE_FOLDER`
off C:. The JVM suites are unchanged in number and result; `allTests` adds the shared tests on
Node. Stream notes for the web: `D:\.goa-qa\web\F1-api.md`.

**Addendum (Web shell, F2, 2026-10-25):**
- **Stack.** `:web:app` is `kotlin("multiplatform")` with one `js(IR)` browser target (webpack,
  `app.js` ≈ 950 KB minified, ≈ 250 KB gzipped). Compose HTML **1.12.2** (`html-core` + `runtime`,
  the last stable release publishing html-core, built with Kotlin 2.3.20 and fine on 2.4.21); the
  Kotlin compose compiler plugin is enough, the Compose Gradle plugin isn't applied. Node and Yarn
  come from repositories declared in `settings.gradle.kts` (`FAIL_ON_PROJECT_REPOS` forbids the
  Kotlin plugin adding its own; the root build unsets their download URLs); `kotlin-js-store/yarn.lock`
  is committed. Unit tests run on Node/Mocha, IndexedDB through `fake-indexeddb`.
- **Design system.** One static stylesheet (`goa.css`): `Tokens.kt`'s colours as CSS custom
  properties for dark (default), light and "system" (`prefers-color-scheme`), chosen by
  `<html data-theme>`; the in-app choice (Settings > Theme, as on Android) lives in `localStorage`
  because index.html must apply it before the first paint. Sizes are rem and the root font is
  `-apple-system-body`, so iOS Dynamic Type scales the app like Android's font scale; the top bar's
  secondary actions move into "More" by container query when the bar is narrow or the text large.
  Components are Kotlin (`web/.../ui`): steel-banner `Screen`, `TabBar`, `GoaCard`, `SectionHeader`,
  `ListRow`, `Chip`, `Segmented`, buttons, `BottomSheet` (grab handle, drag down, scrim, Escape,
  scroll lock, focus return), `AlertDialog`, snackbars, empty/loading/error states. Icons are inline
  SVG tinted by `currentColor`, generated at build time (`:web:app:iconMarkup`) from the SVG files:
  the tab icons in `design/icons`, web-only UI icons drawn in `web/app/src/jsMain/resources/icons`
  (CSS-mask icons were tried first: WebKit didn't repaint them in the sticky/fixed bars once loaded).
- **Routing.** Hash URLs (`#/heroes/arien`; Pages has no rewrites) that survive reload and the Home
  Screen. Each navigation is a History API entry `{key, depth, tab}`, so the browser's Back and
  Safari's swipe walk the app; the top bar's Back is "Up" (the previous screen when it is on the
  same tab, else the screen's parent, so a cold deep link never leaves the app). Each tab reopens
  where it was; the current tab returns to its root. Scroll positions are kept per entry and per
  screen (lists reopen where they were); `rememberRetained` keeps a screen's state while its entry
  exists. Screens reachable from several tabs (Settings, Rules) stay on the tab that opened them.
  Home-screen apps get a left-edge swipe for Up (iOS gives standalone web apps none). After a
  navigation, focus moves to the new title for VoiceOver.
- **Service worker** (`sw.js`, plain JS). The shell and all catalog/rules JSON are precached on
  install into `goa-shell-<build>`; a deploy is atomic and waits: the app shows "A new version of
  the app is ready — Reload" and only switches when tapped (a game in progress is never reloaded
  under the person). Images (`official/`) are cached on demand in `goa-images`, keyed
  `path?v=<content hash>`, so a changed image is fetched again, stale ones are pruned on activation
  and a full offline download survives deploys. Settings > Offline: "Download everything" (6 at a
  time, progress, keeps running when leaving Settings), storage used (`navigator.storage.estimate`),
  `navigator.storage.persist()` (also asked automatically when running from the Home Screen), and
  the 7-day Safari eviction explained with the group relay as the backup. Not registered on the dev
  server.
- **Assets.** `:web:app:webAssets` copies `app/src/main/assets/{catalog,official}`, the fonts
  (TTF, from `core/designsystem`), their OFL texts (`third_party/fonts`) and the shared icons at
  build time (never committed twice). `:web:app:site` turns the production distribution into
  `build/site`: drops source maps, stamps the build id (hash of every file) and version (the Android
  `versionName`) into index.html and sw.js, writes `asset-manifest.json` (path, size, hash). Every
  URL is relative, so the site works under `/goa-companion/`. App icons (180/192/512 + maskable) are
  rendered from `design/brand` by `web/e2e/scripts/render-icons.mjs` and committed (our own art).
- **Storage.** `KeyValueStore` (`suspend get/put/delete/keys`, `getJson/putJson`, `scoped("timer/")`)
  over IndexedDB (`goa` / `kv`), reopened when Safari closes the connection; `MemoryKeyValueStore`
  for tests. JSON decoding ignores unknown keys, so builds read each other's values.
- **Catalog seam.** Until `core:model` has a JS target, `CatalogSource` decodes into local
  placeholder types (`WebCatalogIndex`, `WebHero`); integration swaps them for core:model's.
- **Pages pipeline.** `.github/workflows/web-pages.yml`: on pull requests touching the web or its
  inputs, `jsTest`, detekt, ktlint, the site and Playwright; on `main` (same paths) and by hand, the
  same and then `actions/deploy-pages`. Pages was enabled with build type "workflow" (2026-10-25).
- **Browser tests.** `web/e2e` (Playwright): WebKit "iPhone 15" (our stand-in for iOS Safari) and
  Chromium "Pixel 7" against the built site served under `/goa-companion/` by `serve.mjs` (Pages'
  `max-age=600`). They walk every destination (no console errors, no sideways scrolling), tabs,
  deep links across reload, Back/Forward, scroll restoration, the theme, sheets, offline reload,
  the full download and the update prompt; review screenshots go to `D:\.goa-qa\web\shots`.
- **Known gaps.** No iOS launch images (iOS shows the background colour); Playwright's WebKit is not
  Safari on an iPhone, so a device pass is still due; push notifications and Wake Lock are left to
  the streams that need them (feature-detected).

**Addendum (Data contracts, F3, 2026-10-25):**
**Decision:** The web implements the **same repository interfaces** as the phone. They move from
`core:data` into a new multiplatform module **`:core:data-contracts`** (jvm + js), keeping the
package `dev.quinton.goa.core.data`, so no Android import changed; `core:data` depends on it with
`api` and still implements it over Room, DataStore and OkHttp.
1. **What moved** (`git mv`): `Repositories.kt` (every contract + `GroupState`, `ServerSyncState`,
   `SyncedPhone`, `EditClock`), `SyncServerContracts.kt`, `rating/RatingContracts.kt` (+
   `StampedEloConfigStore`), `game/GameInProgress.kt`, `puzzle/PuzzleProgress.kt`; and the pure logic
   the web must not write twice: `ReplayRatingsRepository` (ratings, meta and group stats replayed
   from the log), `PlayerNames` (+ `find`, the lookup `findByName` ran inline), `PlayerMergeRules`
   (the merge check `RoomPlayerRepository.merge` ran inline), and the stored formats `EloConfigJson`,
   `TriviaJson`, `GameJson`, `PuzzleProgressJson`. `SyncDataPort`, `SyncApplyResult` and `SyncDevice`
   (named by `SyncRepository`/`GroupRepository`) moved to core:domain's commonMain; the Nearby
   protocol stays JVM-only. Room/DataStore/OkHttp code (`Room*Repository`, `LocalSyncData`,
   `DataStoreGroupRepository`, `OkHttpSyncServerRepository`) stays: it mixes storage with its rules,
   and the stream that ports it moves the pure part (the relay algorithm first).
2. **No `javax.inject` in shared code.** `ReplayRatingsRepository` lost `@Inject`/`@Singleton`
   and is bound by a `@Provides @Singleton` in `PlayersDataModule` (same single instance, same
   scope and dispatcher qualifiers, which stay in core:data). `EditClock.System` is
   `System.currentTimeMillis()` on the JVM (expect/actual) and `Date.now()` in the browser. Android
   behaviour is unchanged: the same code runs, only from another module.
3. **Fakes are shared too.** The in-memory fakes and `TestCatalog` move to `:core:data-testing`
   (KMP, package `dev.quinton.goa.core.testing`), re-exported by `core:testing`, so the web's tests
   use the phone's fakes. `ReplayRatingsRepositoryTest` became a `commonTest` (JVM and Node).
4. **On the web,** `AppServices.data` (`WebServices`) holds one holder per stream, each in a file
   only that stream edits (`ContentData`, `GroupData`, `TableData`, `PlayData`), so four parallel
   branches never conflict; contracts not built yet are stubs that throw `NotImplementedError("Wn:
   …")` when used, never at start-up. The catalog is `WebCatalogRepository` (the bundled JSON,
   heroes fetched in parallel, parsed by the phone's strict `CatalogFiles.load`; a failed fetch is an
   error with Try again rather than the phone's empty catalog, because offline-before-cached is
   normal on the web). F2's placeholder `CatalogSource`/`WebCatalogIndex`/`WebHero` are gone.
**Consequences:** `web/app` depends on `core:model`, `core:domain`, `core:data-contracts`;
`core:game` arrives transitively (`GameInProgress` wraps `SavedGame`) but Kotlin/JS keeps only
reachable code: the production `app.js` grew from 985 330 to 1 027 094 bytes (+4 %; gzip 276 847 →
287 897, +11 KB) with the real catalog model and its serializers, and carries none of the engine
(no `dev.quinton.goa.core.game` names in the bundle); the engine goes in the Worker. A new
operation on a contract is added to the interface with an implementation on both platforms.

**Addendum (Content, W1, 2026-10-25):** The hero catalog, rules reference, card trivia, Settings and
About on the web, with the phone's logic moved into the shared core (parity rule):
- **Moved to commonMain, Android calls it from there.** core:domain `catalog/`: feature:catalog's
  model (`CatalogBrowser`, `CatalogSearchIndex`, `DeckLayout`, `HeroLogSummary`, the labels) plus
  what its ViewModel and screens computed inline (`catalogResults`, filter chips, profile bars, the
  spoken card summary, the Handicap/spellbook/gold notes, `CardIcons` = the words TalkBack says for
  card icons, pinned to `GameIcons` by a test). core:domain `rules/RulesText` (topic and ladder
  wording, spoken rows) and `settings/ProductOwnership` (the collection rules). core:data-contracts
  `trivia/` (`TriviaHomeModel`, `TriviaQuizModel`, `TriviaLeaderboardModel`, `TriviaText`,
  `PlayingAsState`; the Android ViewModels are thin wrappers), `TriviaFacts.keysOf` (the reset rule
  of both progress stores) and core:model `PlayerPalette` (PlayerColors derives from it).
  `CatalogParityTest` hashes search, filters, sorts, deck layouts and every card's spoken summary
  over the shipped catalog on the JVM and on Node; accent folding is the only platform call (NFD:
  `java.text.Normalizer` / `String.normalize`).
- **Catalog.** `CatalogBrowse` (in `ContentData`) holds the search index and the search, filters and
  sort for the page's lifetime, like the phone's ViewModel while the tab is on the back stack. The
  card viewer pages with native CSS scroll snapping (the iOS swipe, momentum included) and its own
  pinch / double-tap zoom (`PinchZoom`; `touch-action: pan-x pan-y` keeps Safari's page zoom off the
  scan); off-screen pages are `inert`. Card text draws the same Material glyphs as Android
  (`icons/game_*.svg`, Apache 2.0, credited in About → Icons and `third_party/ASSETS.md`); hero
  sigils are the fallback art when a portrait isn't cached offline. Data another stream owns
  (ratings, pilots, players) is read through `optional(...)`, which falls back to "no games" when a
  contract fails, so a hero page never breaks over personal stats. The hero's name sits in the top
  bar for VoiceOver and is shown there once the big name has scrolled away (as on the phone).
- **Rules, Settings, About.** The rules reference reads `rules-reference.json` with the phone's
  parser; the Levels & defeats sheet is a public composable other screens can open. Settings is
  `WebSettingsRepository` (the phone's `AppSettings` in IndexedDB; the theme stays in localStorage
  for the first paint), Haptics is offered only where the browser can vibrate, and Game setup links
  go to the tab roots until dedicated screens exist on the web. There is no Backup on the web.
  `official/SOURCES.md` (importer template, `SourcesNoticeTest`) now describes a public, free,
  non-commercial fan companion with all rights with Wolff Designa; ADR-034's status points here.
- **Trivia.** `WebTriviaProgressRepository` keeps this browser's mastery, last setup and Playing-as
  pick in the phone's `TriviaJson` format; rounds and players go through the group contracts and the
  screens fall back to Guest / "isn't available" when those fail. The quiz is a full-screen route
  (`#/trivia/quiz`), the leaderboard `#/trivia/leaderboard`.
- **Found on the way:** WebKit reports a first install's worker as "installed" after it has claimed
  the page, so the shell showed "A new version of the app is ready" on a first visit;
  `ServiceWorkerClient` now decides "update" when the new worker is found.

**Addendum (Table: draft and phase timer, W3, 2026-10-25):**
**Decision:** The web app's Timer and Draft tabs are the phone's, screen for screen, built on the
same Kotlin. Where the decisions were the web's own:
1. **The words and numbers are shared, not copied.** What the phone's view models computed for
   these screens moved to `core:domain`'s commonMain, keeping their packages so the Android diff
   stays small (`dev.quinton.goa.feature.timer…`, `…feature.draft…` now also live in core:domain):
   `TimerText`, the timer's UI state and `TimerUiMapper` (+ the start card, pending matches, the
   logged mode), `RunningTimerUi` (from app), `TonightTurn`, `TimerCommand` + `TimerSessions` (what a
   command does, the duration written to a linked match), `PresetEdits` + the preset screens' states,
   `MatchSetupPresenter` + its UI types; the draft's `DraftProgress`/`MethodLibrary` and their stored
   format `DraftStorage`, `SetupForm` (+ its edits) and `DraftSetupPresenter`, `HeroInfo`/`StepToken`
   and the labels (`DraftText`), `PoolView`/`BoardUiState` and `DraftBoardText` (banners, refusals,
   undo), the method list and editor states. The Android view models call them; `@Immutable` was
   dropped (strong skipping makes it moot). `TablePresentationParityTest` (commonTest) runs the
   presenters over the shipped rules data on the JVM and on Node and checks the transcripts hash
   alike. The player palette's values moved to `core:model` (`PlayerPalette`; `PlayerColors` reads it).
2. **The web timer's clock is wall time that never steps back**, not `performance.now()`: Safari's
   monotonic clock stops while the iPhone sleeps, so a locked phone would lose the time it was dark.
   The snapshot's wall anchor still rebases it after a reload (no boot count on the web).
3. **No background alerts on the web.** A page can't run while the iPhone is locked, so the
   running timer holds a Screen Wake Lock (feature-detected, on by default, "Let the screen sleep" in
   its menu; a note says to set Auto-Lock to Never where the browser refuses) and, back on the page,
   catches up (auto-advance included) and says "A phase ended while the screen was off". Cue tones
   are Web Audio, unlocked by the first tap; the Haptics setting flashes the screen's edge instead
   (no vibration for web pages). The preset's volume-key control has no web equivalent and is not
   shown (the field is kept).
4. **State that must survive Safari putting the page away is stored at once** in IndexedDB under
   `table/` in the phone's formats (`TimerJson`, `DraftStorage`): presets, the session, the setup
   form, the draft in progress, the group's methods — and tonight's turn length, which the phone
   keeps in memory (Safari reloads pages it put away far more often than Android kills a process).
   The draft's step timer counts by the clock from when this page first showed the step, not from ticks
   (a hidden page loses no time); after a reload it starts the step again, as the phone does after its
   process is killed.
5. **The shell knows about a running timer** (`TimerShell`): it hides the tab bar on the running
   timer, shows the "timer running" bar on the other tabs and opens the Timer tab on a cold start,
   as the phone does. Pinned footers (Next, Start timer, Set up match) publish their height so
   snackbars show above them. The service worker client decided "update" at the first install's
   `installed` event, which WebKit can deliver after the page is claimed: a first visit said "A new
   version of the app is ready"; it now decides when the install starts.
6. **Screens other streams own** that the table tools open are routes here with placeholder
   screens until they land: `MatchEdit` (Log result, W2), `PlayerEdit` (new player profile, W2),
   `LevelLadder` (W1), `NewBoard` (Try on the board, W4), with Android's parameters. Player avatars
   here are the initial in the player's palette colour (W2's crests can replace them). On merging
   with W1, `LevelLadder` (`#/levels?heroes=…`) became W1's ladder as a page (`LevelLadderScreen`,
   the same body as the Rules screen's sheet), Settings → Game setup opens the timer presets and
   draft methods, the table's avatars draw the player's crest (W1's crest icons; the initial only
   without one, as on the phone), and the two `PlayerPalette`s became one (`PlayerPalette.Swatch`,
   `quickAdd`, `forNew`, `CREST_COUNT`).
**Consequences:** Android behaviour is unchanged (its tests and screenshots pass as before); the web
can't sound a phase end while the iPhone is locked, which the timer says where it matters.

**Addendum (Group, W2, 2026-10-25):**
**Decision:** The web app is a full group member: the phone's sync, membership and Players-tab
logic run in the browser as **shared code**, not ports.
1. **Moved to shared code, Android pointed at it:** the relay algorithm (`RelaySyncRepository` in
   `core:data-contracts`, over a small `RelayHttp` port; the phone's `OkHttpSyncServerRepository` is
   now the OkHttp adapter and `SyncServerRepositoryTest` keeps guarding it), group membership
   (`PrefsGroupRepository` over a `GroupPrefsStore`; `GroupSyncPrefs` moved to `core:model`), the
   worker's retry rule (`SyncServerRetry`), and a new KMP module **`:core:group-presentation`** with
   what the ViewModels of `feature:players`/`feature:sync` computed (leaderboard, player page, match
   rows, meta board, match form/validation/editing rules, saved-result summary, rematch options,
   rating settings definitions and words, Group screen state and messages, server card words). Its
   packages are the features' own so Android imports didn't change; dates come from the platform
   (`DateLabels`). `GroupPresentationParityTest` runs the builders on the JVM and on Node.
2. **Storage:** the group's synced data is one canonical `SyncDocument` in IndexedDB
   (`group/document`), the simplest model that keeps the phone's rules: every write re-reads,
   applies (stamped with `EditStamp`, tombstones kept, merges resolved on read) and stores in one
   step; tabs share a Web Lock (handed back if its waiter is cancelled; given up after 5 s rather than
   hang) and a `BroadcastChannel`. An unreadable stored document is kept aside, never dropped.
3. **Crypto:** `WebCryptoCipher` (WebCrypto AES-256-GCM, `CompressionStream` gzip) passes
   `SyncCipherConformance`; the seal vector is byte-identical to `javax.crypto`'s, so what a browser
   uploads the phones open. Proven live by `web/e2e/scripts/interop-live.mjs`: the phone's real stack
   uploads to `server/relay` on this machine, WebKit opens it and shows the phone's exact ratings, logs
   a match, and a fresh phone receives it and computes the same ratings.
4. **Invite link:** the invite QR code (Android and web) is
   `https://quintond.github.io/goa-companion/#join=goa-sync:1?…` (`GroupInvite.link`). The fragment
   never leaves the device; an iPhone's Camera opens the web app, which always asks before joining and
   replaces the address at once. No compatibility cost: every app's `parseInvite` already finds a
   `goa-sync:` invite inside any text, so phones that predate this read the new codes. The share
   message carries the link too. The web reads codes with the camera (`getUserMedia` + jsQR, Apache-2.0;
   Safari has no BarcodeDetector) and draws them with qrcode-generator (MIT); both ship in `app.js`,
   their licences in the site's `licenses/` (from `third_party/web/`).
5. **Relay CORS:** `server/relay` allows `GOA_RELAY_CORS_ORIGINS` (default
   `https://quintond.github.io`): `Access-Control-Allow-Origin` on every answer to that origin, errors
   and 429s included, exposing `ETag` and `Retry-After`; preflights for GET/PUT with the protocol's
   four headers get 204 before the rate limiter. No protocol change; deployed to oldboi 2026-10-25.
6. **Scheduling:** the phone's rules where a page can follow them (open/foreground at most once a
   minute, every 5 minutes on screen, 15 s after changes, Sync now, joining, `SyncServerRetry`); no
   hourly background sync. iOS sends `pageshow` right after the first visibility check: a page that
   is already shown ignores it, or the opening sync would be cancelled before it starts.
7. **On merging with W1 and W3:** the stubs are gone; the draft's quick add and "Draft again", the
   trivia leaderboard and "Playing as", the hero page's pilots and the catalog's ratings read the real
   repositories. Rematches (Same teams, Swap sides) and "Resume: setup & timer" open W3's Match setup
   (`#/timer/setup?rematch=…&kind=…`, `?match=…`) as on the phone; the match editor takes the timer's
   "Log result" pre-fill (mode, duration, the session's start, the reserved id), with the mode parsed
   by `MatchEditing.gameModeOrNull` (moved from the phone's view model). W2's own palette copy became
   core:model's `PlayerPalette` (`forNew`, the phone's choice), and the three `PlayerAvatar`s (players,
   trivia, table) became one, `web/ui/PlayerAvatar.kt`.
**Consequences:** Not ported (owner to decide): the backup screen (the relay and sync files are the
web's backup), "Share stats page", "Open on the board" (W4). Production `app.js` is 2 351 212 bytes
(gzip 633 963, from 287 897 after F3): the Players and Group screens (~330 KB minified Compose HTML),
@js-joda (kotlinx-datetime's time zones, ~190 KB, needed by the game-night stats), jsQR (~127 KB) and
the sync code; lazy-loading jsQR would save ~35 KB gzip and is left for when bundle size matters.
Playwright runs these tests with the service worker blocked: WebKit sends a controlled page's
requests past Playwright's routes, which would let a test reach the production relay.

**Addendum (Play, W4, 2026-10-26):**
**Decision:** The board sandbox, play against the computer and the puzzles run on the web with the
phone's code: what the screens show is worked out in a new shared module, the engine runs in a Web
Worker, and the board is SVG.
1. **`:core:play` (KMP jvm + js).** The board feature's pure logic moved out of `feature:board`
   (package `dev.quinton.goa.feature.board` kept, so the phone's screens didn't change): the UI
   states and their builders (`TableUi`, the turn track and moments, review/`reviewUi`, recent lines,
   peeks, `BoardUiState` and **`BoardSandbox`** — an open board's selection, tools, overlays, Undo/Redo,
   taps/drops/pushes/tray/measure and the words read after each move — `BoardsRules`, `NewBoardForm`/
   `NewBoardRules`, `NewGameForm`/`NewGameRules`, line-up sources, the puzzle list), the words
   (`BoardText`, `PlayText`, `PuzzleText`, `SpaceText`, `SelectionText`, the table's `TableWords` and
   `DecisionFacts`, `FocusCard` and its verdicts), the hex layout (`HexLayout`; Android's `MapLayout`
   wraps it), and what the ViewModels computed inline (`GameFacts`: `mergedView`, `turnStatus`,
   `recentLines`, `gameOverUi`, `GamePacing`; `PuzzlePlay`: `openView`, `PuzzleSession.play`,
   `solution`, `replyTitle`, `replayTitle`; `PuzzleTiming`). The Android ViewModels call these; their
   tests and screenshots are unchanged. The moved classes lost `@Immutable`:
   `feature/board/compose-stability.conf` tells the Compose compiler they are stable, as before.
   Card colour names moved to `core:model` (designsystem delegates). `BoardJson` and the backup
   import's merge rule (`BoardImport`) moved to `core:data-contracts`: the web stores boards, the game
   in progress and puzzle progress under `play/` in the phone's formats.
2. **The engine in a Web Worker.** `:web:engine` holds the messages between the page and the worker
   (`EngineProtocol`: JSON of the engine's own @Serializable types) and the worker's side,
   `EngineHost` (the game session, the computer players at the phone's levels and seeds, the coach,
   the puzzle book; one game and one puzzle at a time, as on the phone). `:web:worker` is
   `engine-worker.js` (1 317 901 bytes, 355 KB gzipped), copied next to `app.js`, which carries none of
   the engine (only its API types and serializers). A search can't be interrupted inside a worker, so
   cancelling is stopping: `EngineClient.reset()` terminates the worker (take back while the computer
   thinks, leaving a screen mid-search, a coach look that is out of date) and the next request starts
   a fresh one, which the screen refills from the save (a game: `GameRestore`; a puzzle: start plus
   the player's moves replayed, the engine being deterministic). The coach looks in a second worker
   so the game never waits on it; an answer waits for its nudge at most the phone's 300 ms. The worker
   reads the catalog and maps itself, through the service worker (checked offline in WebKit and
   Chromium).
3. **The board is SVG** (`BoardSvg`): the map, overlays and pieces in map units, the phone's look and
   colours as CSS tokens, crisp at any zoom. Pinch, drag and the wheel move `MapCamera`, which frames
   the board as the phone's `MapViewport` does (ported, not shared: it is gesture and animation state);
   one finger pans or, in the sandbox, drags the selected piece (a long press lifts another).
   VoiceOver gets hidden buttons for the pieces and options; the map itself is one image to it.
4. **AI think time in WebKit** (this PC, Playwright WebKit iPhone 15 profile, `ai-timing.spec.ts`,
   per computer answer through the real worker; card plays / other questions, median · p90 · max).
   Re-measured per strength on 2026-10-26 after the v0.7 merge (12–41 card plays per strength, a
   2v2 Quick game of computers; budgets per card play in brackets):
   1–4: 15 · 16 · 18 ms / 15 · 16 · 27 ms (50 ms); 5: 19 · 56 · 103 / 15 · 16 · 27 (200 ms);
   6: 24 · 64 · 103 / 15 · 22 · 60 (300 ms); 7: 21 · 65 · 102 / 18 · 49 · 56 (500 ms);
   8: 101 · 280 · 352 / 21 · 70 · 104 (1.5 s); 9: 689 · 1 205 · 1 400 / 193 · 504 · 790 (3 s);
   10: 1 844 · 3 126 · 3 231 / 471 · 1 478 · 1 581 (4 s). Every card play now finishes inside its
   budget (the old Expert hit its 4 s cap: 3 494 · 4 135 · 4 217); only strength 10's other questions
   reach their cap (1.33 s) in a browser, where the search runs ≈8× the desktop JVM's time (JS
   emulates `Long`, F1). Proposal, not done: compile the worker to Wasm (Kotlin/Wasm, same sources)
   and measure 9 and 10 again; the game is playable as is.
5. **Strength slider (ADR-039), merged from v0.7 on 2026-10-26:** New game has the phone's slider
   (`play/game/AiStrengths.kt`, `AiStrengthSlider`: 1–10 with − and +, the value and band, the phone's
   notes), a strength per seat under Advanced, and starts at the last game's strength
   (`AppSettings.computerStrength`). The form and its `Controller.Ai(strength)` come from
   `NewGameRules` in core:play; the worker seats a strength with the phone's own rule
   (`EngineHost.aiFor` → `AiPlayers.forApp`, one seed per strength), so a strength is the same player
   on both; `EngineHostTest` checks it move by move.
6. **Entry points:** the Heroes tab's Board (W1), a finished draft's "Try on the board" (W3) and a
   saved match's "Open on the board" (W2's match editor, in the draft's pick order) open the line-up's
   board (`#/boards/open?red=…&blue=…`, created at the opening or the untouched twin reopened).
**Consequences:** One production bundle for the page (`app.js` 5 314 062 bytes, 1 374 411 gzipped,
with every stream merged) and one for the engine; the engine's first answer takes ≈0.3–0.8 s while
the worker loads the catalog. Not ported: the board backup's import/export (the web has no backup
file; boards stay in this browser). Device checks on an iPhone are still due.

**Addendum (v0.7 merged into the web round, 2026-10-26):**
**Context:** `feature/v0.7` gained ADR-039 (the strength slider and the tuned evaluation) and the
hands-on fixes of ADR-041 §5–6 and ADR-042 (missing actions say why, the card focus viewer shows the
card, the official coin) after this round branched; much of the code it edited had moved to the
shared modules here.
**Decision:** (1) Every v0.7 edit to moved code is re-applied where the code now lives: New game's
form, actions and reducer (`strength`/`seatStrengths`, `SetStrength`/`SetSeatStrength`) and the
Boards entry's "Computer: Hard 8" in core:play; `unavailableLine`/`unavailableActions` (the engine's
reason for a printed action not offered) replace the removed `attackMissing` in core:play's
`DecisionFacts`; the focus viewer's Handicap line is `focusHandicapBasis` in core:play's
`FocusCards`; the AI's new soft-max keeps `PortableMath.exp` (same bits on the JVM and in JS). (2)
The web follows: the missing-action lines under the answers (a forbidding card opens in the viewer),
the slider (above), the printed Tie Breaker face in the HUD and the coin flip (`TieBreakerCoin`, the
team's shape on a badge, a bronze ring while it loads), and the focus viewer's lean sheet with "Read
the card as text" collapsed. (3) Milestones: v0.7's M15–M17 keep their numbers; the web's became M18
(group, sync, players) and M19 (board, play, puzzles). v0.7 added no ADR numbered 043 or later.
**Consequences:** One rule for a computer seat (`AiPlayers.forApp`) on the phone and in the browser.
Strength 10's other questions reach their wall-clock cap in a browser (item 4 above).

**Addendum (Review R1, parity and rules, 2026-10-26):**
**Context:** A screen-by-screen read of every web screen against the phone's composables, view models
and the rulebook found places where the web computed or worded something itself and drifted.
**Decision:** (1) **What both platforms show moved to shared code** where the web had its own copy:
the review's per-hero words (`reviewHero` in core:play: facts, "No card played yet." and the other
in-play notes, markers "Poison marker · from Bain", tokens, whose hand), the turn track's band
(`slotBand`: OUT, not SKIP; no band for later slots), the focus viewer's Confirm label and hint
(`confirmLabel`/`confirmHint`: "Not an option", "Wait…"), the Pieces sheet's "Lane 1 · Battle Zone"
(`BoardUiState.Ready.whereIs`), the match editor's leave dialog (`MatchEditing.leaveDialog`), the
"time's up" alert's words (`TimerText.timesUpTitle`/`timesUpText`, the phone's notification), the
catalog's scroll-to-top key (`catalogResultsKey`) and the browser's sync-server words
(`SyncServerText.Browser`: a browser has no face-to-face sync). The phone calls the same functions.
(2) **The web follows the phone** where it behaved differently: card text everywhere goes through the
catalog's markup parser (the focus viewer's "Read the card as text" and the board's "Card text" had
shown `**`, `{skill}` and `~(…)` raw); the match editor's top-bar Back asks before dropping edits;
Settings → Ratings opens the rating settings; New game's line-up is New board's (pick order with Move
earlier/later, name or title search, Clear only with picks, the "N v M" bar) and Back from its
options returns to the line-up; the review always shows "This turn" and "Resolved this round",
active effects, the Ultimate and tokens; the Who-are-you button waits for a name; Return saves a
server address; "Nothing to merge" is disabled; dates use the phone's patterns ("Sat 12 Oct 2026",
names from the browser's language) and its short time style.
(3) **The phase-end alarm on the web** (`TimerWatch`, run by the shell): the timer's cues and
auto-advance ran only while the Timer screen was showing, so a phase that ran out while a player read
the Levels and defeats ladder (the timer's own button), the rules or another tab passed in silence.
Away from the timer screen the shell now does what the phone's alarm does — auto-advance if the
preset says so, one "Time's up" (sound and flash per Settings) with the phone's words and "Open
timer" — and catching up after the page was hidden moved from the Timer screen to the shell.
**Consequences:** `ReviewHeroTest` (core:play, JVM and Node), `LeaveDialogTest`,
`CatalogResultsKeyTest`, `TimerWatchTest` (web) and `web/e2e/tests/r1-parity.spec.ts` guard these.
Kept deliberately different: the iOS wording "Touch and hold" (the phone's "Long-press"), the
focus viewer's "tap outside to close", the web puzzle list's error when the puzzle book can't load
(offline before it was cached), and the turn track's action word under the slot (the phone's badge).

**Addendum (Review R2: security and data safety, 2026-10-26):**
**Context:** The site is public and each browser holds its group's key. Review of invite handling,
storage, untrusted input, the Content-Security-Policy, the relay, the service worker, dependencies and
the Pages workflow; each finding fixed with a test that fails without the fix.
**Decision:**
1. **Markup from names.** The invite QR code is SVG set with `innerHTML`, and the group's name went into
   its `aria-label` with only `& < >` escaped: an invite named `x" onclick="…` (any invite link can name
   its group, 40 characters) ran its script when the code was tapped (WebKit and Chromium). Every string
   in built markup now goes through `escapeMarkup` (`& < > " '`; `InviteQrTest`), and the CSP below
   blocks inline handlers as well. The other `innerHTML` paths (icons, map, pieces, rating chart, puzzle
   pips) carry only build-time markup, enums and numbers. External links are http(s) only and
   `noopener noreferrer`.
2. **Invite links.** `index.html`'s first script takes `#join=…` out of the address and the history
   entry before `app.js` loads (it is 5 MB on a first visit) and hands it to the router once
   (`window.goaInvite`, then deleted); the `Join` route's address is the Group screen's, so the router
   never writes the key back (`RouterTest`, `security.spec.ts`). Fragments never reach a server, a
   `Referer` or the service worker's caches. Join now says when the invite's server isn't the app's own,
   and that switching groups shares this browser's matches with the new group.
3. **Content-Security-Policy** (`<meta>`, as Pages can't send headers; added by `:web:app:site`, never
   on the dev server): `script-src 'self'` plus the hash of `index.html`'s own script (hashed as the
   browser reads it, CR LF → LF), `connect-src 'self'` + the relay (`goa.syncServer`; `WebSyncDefaultsTest`
   keeps the app's default equal to it), `worker-src 'self'`, `img-src 'self' data: blob:`,
   `object-src 'none'`, `base-uri 'none'`, `frame-src 'none'`; inline styles stay allowed. Plus
   `Referrer-Policy: no-referrer`. The suite walks every tab, a game with the engine worker and a puzzle
   with no violation. A group on another relay syncs on the web by sync file only (the screens say so).
   `frame-ancestors` can't be a `<meta>`: the app refuses to start inside another site's frame instead.
4. **The shared origin.** Every Pages site of the account is the origin `https://quintond.github.io`
   (today also `forge-store`), and storage is per origin: script on any of them can read this app's
   IndexedDB (the group key and data), its `localStorage` and its Cache Storage. Wrapping the key with a
   non-extractable CryptoKey would not help (the same script can use the wrapping key, and the relay
   token is derived from the raw key in shared Kotlin). What is done: the service worker installs a build
   only if every shell file matches the manifest's hash and the manifest matches the SHA-256 stamped into
   `sw.js` (a file the Cache API can't touch), and re-checks a cached shell file each time it serves it;
   a changed copy is dropped and fetched again, never run, so planted code can't persist in the app.
   This also makes an update all-or-nothing: a deploy half-way through on the CDN (a new `sw.js` with an
   old `engine-worker.js`) fails the install and is retried later, rather than mixing builds. Only this
   app's pages can tell a waiting worker to take over. The Group screen says that the browser keeps
   the key. **Owner action, not done:** the real fix is an origin of the app's own (a custom domain on
   the Pages site, or the other sites moved to one); until then, keep every site on the account free of
   third-party script.
5. **Untrusted sync data.** `HostileSyncInputTest` (commonTest, JVM and Node): 100 000-deep JSON,
   JavaScript object keys as ids (`__proto__`, `constructor`), a match at `Long.MAX_VALUE`, markup in
   names and a stranger's malformed sync files all end in the codec's own errors or ordinary records;
   validation runs before anything is stored (relay and files), unchanged.
6. **Relay:** CORS is an exact-origin list without credentials, tokens are compared in constant time,
   preflights touch no data; no change needed. WebCrypto: AES-GCM keys imported non-extractable per
   call, a fresh random salt (HKDF) and IV per seal, `crypto.getRandomValues`.
7. **Supply chain.** The Pages workflow pins every action to a commit, checks out without persisted
   credentials, uses no secrets, keeps `contents: read` except the deploy job's Pages permissions, and
   deploys only from `main` (a manual run elsewhere tests, never publishes). Bundled npm code: jsQR 1.4.0,
   qrcode-generator 2.0.4 and @js-joda/core 3.2.0 (its BSD licence now ships in `licenses/`), pinned,
   no advisories; the lock file's two (`serialize-javascript`, `diff`) come with mocha and run only the
   unit tests. gitleaks (8.30) over the round's 106 commits: five hits, all the published sync test
   vectors (key 0..31 and its tokens), recorded in `.gitleaksignore`; no secret.
8. **Tests never reach production.** `web/e2e/guard.mjs`: every browser the suite launches sends traffic
   for other hosts to a local proxy that refuses it (service worker and Web Workers included, which
   Playwright's routes miss in WebKit) and logs it; `security.spec.ts` proves a fetch to the relay from
   a controlled page is refused. `serve.mjs` lets the page reach a relay on this machine by re-stamping
   `index.html`, the manifest and `sw.js` together.
**Consequences:** The service worker hashes each shell file it serves: SHA-256 of the 5.3 MB `app.js`
took ≈ 30 ms in Playwright's WebKit on this PC and ≈ 6 ms in Chromium (an iPhone hashes in hardware). A new inline script needs nothing (its hash is computed); a new connection target needs the
CSP. Not fixed: the shared origin (owner action above); the relay's CORS default
(`https://quintond.github.io`) admits the other sites on that origin, which still need a group's token.

**Addendum (R3 first load, 2026-10-26):**
**Context:** A friend's first visit downloaded 5.3 MB of app.js (1.37 MB gzipped), 1 MB of TrueType
fonts and, at once, a 286-file precache; on a slow link WebKit never finished that precache (an
all-or-nothing `addAll`: nothing cached after two minutes, so the app didn't work offline), and the
hero list's images queued behind it. Measured with `web/e2e/scripts/first-load.mjs` (the site served
like Pages, gzip and ETag, through one throttled link; HTTP/1.1, so request-heavy phases are
pessimistic next to Pages' HTTP/2). Median of 3, empty cache, until the Heroes list is usable / its
images are in / the app works offline:

| | before | after |
|---|---|---|
| WebKit iPhone 15, Fast 3G (1.44 Mbit/s, 562 ms) | 16.2 s / 17.8 s / never | 12.5 s / 14.8 s / 48 s |
| Chromium Pixel 7, Fast 3G | 16.6 s / 25.2 s / 88 s | 12.4 s / 17.9 s / 46 s |
| WebKit iPhone 15, 4G (9 Mbit/s, 170 ms) | 4.2 s / 14.5 s / 14.5 s | 3.7 s / 4.0 s / 15.4 s |
| Chromium Pixel 7, 4G | 4.2 s / 6.3 s / 26 s | 3.6 s / 5.0 s / 15.7 s |

Bytes on the wire until the list is usable: 2.0–2.5 MB → 1.3 MB.
**Decision:** (1) **app.js** 5.34 MB → 3.77 MB (gzipped 1.38 → 1.03 MB): the Compose compiler's
source information and trace markers are off for the browser (tooling strings, ~0.6 MB); ES2015
output (classes, ES modules; iOS 17 Safari runs ES2022), also for the engine worker (1.33 → 1.25 MB);
the QR libraries (jsQR, qrcode-generator) are `import()`ed on first use into webpack chunks
(`<id>.chunk.js`, precached for offline). Whole-program granularity and explicit ES modules were
tried and gave nothing more. kotlinx-datetime's js-joda (~190 KB minified) stays: it is core
code's dependency and needs no time-zone database. Kotlin/JS can't split our own screens into
chunks. (2) **Fonts:** WOFF2 subsets (Latin with Latin Extended for names, Greek, the punctuation,
arrow, maths and symbol blocks; no hinting; all layout features) made by
`web/app/fonts/subset_fonts.py` and committed: 1.0 MB → 350 KB. The three families are OFL 1.1
without Reserved Font Names. `checkWebFonts` stops the build when core/designsystem's TTFs change
without new subsets. (3) **Shell:** the UI icons' SVG files no longer ship (they are inline markup),
the PNG app icons aren't precached, goa.css ships without comments: 286 → 106 shell files.
(4) **Service worker:** on a first visit `sw.js` is registered once the first screen has drawn and
its images loaded (two quiet half-second checks, at most 8 s after `load`); a returning visit
registers at once (that is the update check). The install fetches file by file, four at a time,
keeps each as it arrives (a cut-short install resumes), checks each against the manifest's content
hash (a deploy landing mid-install can't mix builds) and copies a file whose hash didn't change from
the previous build's cache, so an update downloads only what changed. Revalidation is
`cache: "no-cache"` (ETag). (5) **Thumbnails:** `:tools:catalog-import:webThumbnails` writes
downscaled copies of the card scans (384 px wide) and deck symbols (96 px) to `official/thumbs/`;
the hero page's card grid, the draft's starting cards, the table's cards and the hero grid's symbols
offer them through `srcset` (`OfficialImg`), so the browser takes them when sharp enough (Arien's
page: 960 KB of scans → 537 KB). The card viewer, trivia proofs, hero header and portraits keep the
full images. The copies are an online speed-up: "Download everything" stores the full images only
(33 MB, unchanged) and an image whose copy can't load falls back to the full one; About says lists
show smaller copies. The official images themselves are unmodified. (6) A catalog `<link
rel=preload>` was tried and dropped: WebKit downloaded the file twice.
**Consequences:** F2's "Assets" and "Service worker" items are amended as above. GitHub Pages can't
serve Brotli or precompressed files (no headers), so gzip stays. The first visit still downloads
app.js before anything is usable (1 MB gzipped: ~7 s on Fast 3G); the next step would be Wasm or a
second, lighter entry, not worth it today. Tests: `r3-first-load.spec.ts` (images before the
precache, WOFF2 only, no QR chunk until Invite, an update re-downloads nothing unchanged, the copies
and their fallback), `ThumbnailsTest`, `OfflinePlanTest`, `WebThumbnailsTest`.

**Addendum (R3 hands-on, 2026-10-26):** A game night played on the web as a group would (WebKit
iPhone 15 from the Home Screen and a 375 × 667 SE in Safari, a local `server/relay`, the phone's sync
code on the JVM before and after; `web/e2e/scripts/r3-game-night.mjs`). Join from the phone's invite,
ratings, draft, the timer with the screen off two minutes mid-phase (it counted from its timestamps),
the result synced to the other iPhone and the phone with the same ratings, trivia, board, the computer
at 5 and 10, a puzzle with nudges, offline and back all worked. What a player hit, now fixed:
1. **One Tie Breaker coin.** Match setup and the draft's coin step drew ◆ / ●; `CoinFace` now draws the
   game table's `TieBreakerCoin` (the printed face, ADR-042) on its bronze disc.
2. **Spaces offered alike read apart** (shared `TableUi.label`, so the phone too): when two offered
   spaces read the same ("Lane Zone 2 · 1 space from Brogan"), each adds what stands next to it,
   heroes first. VoiceOver, the Confirm button and a nudge's hint named three identical spaces before.
3. **Screens that swap their body start at the top** (`ScrollToTopOnStep`): New game's options,
   trivia's results and the finished draft opened at the old scroll offset.
4. **Class names are per stream where looks differ.** Play's `.goa-radio-row` and `.goa-card` restyled
   the catalog's Sort sheet and every `GoaCard`; they are `.goa-play-radio-row` / `.goa-play-card` now.
5. **Focus never stops under a bar:** the sticky top bar, the draft's banner and the pinned footers
   publish their heights (`publishHeight`), and the page's `scroll-padding` follows them, so a control
   reached by VoiceOver, Tab or the keyboard's next-field arrows is scrolled into the free part.
6. **Small screens:** the running timer's bar moves Levels and the view switch into More below 30rem
   (it cut "Round 1"); on a phone on its side the tab bar is compact (48px, label beside the icon) and
   New game's step bar scrolls with the page; at 200 % text chips and section notes wrap instead of
   pushing the page sideways; the game panel's Hide has a 44pt hit area.
Not changed: the map's floating Fit / Flip buttons can sit over a piece at the screen's edge (as on the
phone; pan or Fit); the on-screen keyboard itself can't be emulated in Playwright, so fields in bottom
sheets above it are left for the device pass.
## ADR-044 — A hero's game state: the hero sheet answers what a player asks, and a long press reaches it (2026-10-26)
**Context:** The owner: "Include game state information about the enemy or player when clicking on their
character e.g. item and played cards." The hero sheet listed sections (level, coins, an items line, played,
resolved, discarded…) but never showed an enemy's or a teammate's items: the screen read `HeroView.items`
(the tucked card ids, the owner's only) instead of the public `itemStats`. It did not say where the hero
stood in the turn, and when a hero's piece was a decision option (a target) a tap answered the question,
so the sheet could not be opened from the map at all.
**Decision:**
1. **No contract change.** Items are open as their icon only (p.16 "only the item section of the card is
   visible", "Your items must be clearly visible to the opposing team"; p.4 "the part of the card covered
   by your hero dashboard" is hidden; designer, BGG 3590819). `HeroView.itemStats` already carries every
   hero's icons, built in `Views` for every seat, the review and puzzles; `items` stays the owner's. A test
   (`HeroStateViewTest`) pins both and that games differing only in which card of a pair was tucked look
   the same to every other seat. One leak found and fixed: Min's Perfect Self named the Tier II card it
   tucks in the (public) log; it now says the item it gives, like the level-up line.
2. **The sheet is a game state, most asked first** (`play/table/HeroState.kt`): where the hero is in this
   turn — the card large (a card back before the reveal unless it is the person's), after the reveal the
   turn track's state (ADR-041: NOW / NEXT / LATER / DONE / PASS / OUT), the action chosen and the
   initiative as it counts with the printed one when they differ; this round's four Turn slots as on the
   dashboard and the discard; items as the official icons with what they add ("+1 Defense ×2"), the tucked
   cards for the owner; where the hero stands (Zone, or off the board and when it may respawn, p.7); then
   the Ultimate, Active effects, markers and tokens, spellbook and hand. Everything comes from the view and
   the turn track, so the sheet cannot name more than the table shows; a screen test checks an enemy's
   tucked cards, hand and facedown card are never on it. Landscape puts this turn beside the round.
3. **Reaching it:** a long press on any hero's piece (or another figure of that hero) opens the sheet, even
   when a tap there answers the question — the tap keeps answering (rejected: a second tap
   target or a menu would slow every answer). Detected in the map's own gesture loop, only on a hero's
   space, so pans, pinches and double taps are unchanged; a haptic tick confirms it and the rest of the
   press does nothing else. TalkBack gets "Show <hero>'s game state" as a custom action on the hero's
   space, and the same words on the hero strip and the turn track. Discoverable without a tutorial: when a
   hero's piece is an option, the board hint adds "Long-press a hero for their game state." The moment
   card's recap of the turn track no longer offers a long press that did nothing.
**Consequences:** the hero and spellbook sheet screenshots and the screens whose hint gained the line were
re-recorded. The sheet's hero name is the sheet title only (the header repeated it). A future "table
rules" switch (ADR-037) would hide only earlier rounds; this turn and the dashboard are what the table shows.
**Extended after the hands-on pass (2026-10-26, `fix/v08-table-polish`):**
4. **The hand is not buried.** On Gydion's own sheet the hand sat under 20+ spell cards, about three
   screens down (`41-gydion-own-sheet.png`). The hand now follows this turn's card (in landscape, in its
   column), and where the Spellbook sheet is one tap away (the live table and puzzles) the SPELLBOOK
   section is a summary: each group's count, the facedown note for anyone else, "Open the spellbook"
   (the whole card is the button). What each seat may see is unchanged: the counts were already open
   (ADR-040); the cast spells, open too, are on the Spellbook sheet. The review's Now tab, which has no
   sheet, keeps the cards.
5. **The pieces a question asks about are in view.** In an initiative tie Gydion's piece lay under the
   panel and Brogan's under the turn track; a Move 3's far spaces under the track (`47-lp-option.png`,
   `51-move.png`, `70-move3.png`). Two causes: the table framed the options when the question came but
   not again when the turn track, which appears at the reveal with the question, made the top taller
   (ADR-041's "the map's inset follows it" held for the Lane view, not for the framing); and a region too
   big for 38 dp hexes was centred on, its edges left under the overlays. Now the framing runs again as
   the top, the panel or the map buttons settle — unless the person has dragged, pinched or double-tapped
   since the question came (`MapViewport.gestures`, compared with its value when the question arrived),
   so it never fights their pan; it keeps the options clear of the map buttons' column when they fit
   beside it (`reveal(…, clearEnd)`); and it may shrink hexes to 80 % (about 30 dp, `shrink`) so all the
   options fit. The sandbox's framing is unchanged (defaults). Rejected: smaller overlays (the turn
   track's cards are ADR-041's point), a fixed bigger top inset (wrong before the reveal and in
   landscape).

## ADR-045 — Level up: see the upgrade cards before choosing what to upgrade (2026-10-26)
**Context:** The owner: "When upgrading cards it is important to facilitate viewing the potential
upgrade cards BEFORE we select the chosen upgrade colour." Level up (pp.15–16) asked UPGRADE_CARD
("choose a card to upgrade": the lowest-Tier coloured hand cards) and only then KEEP_UPGRADE (the two
next-Tier cards of that colour; the one not kept becomes an item). The question's row showed the hand
cards only; the two cards each would become were three taps away (zoom one card, read its small
related thumbnails, back, repeat per colour), and the app computed them itself from the catalog, apart
from the engine's own selection.
**Decision:**
1. **The engine previews the choice it is about to offer.** `DecisionContext.upgrades` (UPGRADE_CARD
   only): per option card, the next Tier's cards of its colour in the deciding hero's deck, in the order
   KEEP_UPGRADE offers them (CONTRACT-CHANGES.md). `Flow.kt`'s `upgradeable` (the options) and
   `upgradesOf` (the pair) are the only selection: the question, its preview, the Keep question and
   the AI's level-up score (`StaticPolicy`) all read them, so the preview can't drift from what follows.
   `UpgradePreviewTest` levels every playable hero from 1 to 8 in one round and checks, for every
   option of every question, that its preview is exactly the Keep question it leads to.
2. **Visibility.** The rule has the player search their own deck ("Find two Action cards in your deck
   that have the same color as the chosen card but are one Tier higher", p.15), so the preview is part
   of the deciding hero's own question and the app shows it only with that question (the decision panel
   is drawn for the person's own seats, `TableUi.mine`, as before; a computer's level up shows "Arien is
   choosing" and nothing of its deck). It also tells no one anything hidden: the next Tier's two cards
   of a colour are always both in the deck (a Tier is reached only through the one below), the deck
   list is the hero's printed list, and what was kept or tucked earlier (hidden, BGG 3590819) doesn't
   change it. The AI's samples (`determinize`) build it from the sample's own deck; two games differing
   only in a hidden upgrade history give the same samples (no-peeking test).
3. **The question as rows.** UPGRADE_CARD shows one row per card that may be upgraded: the hand card
   (framed in its colour: the choice), an arrow, then the two cards it would become as official scans
   with the item icon each gives if it is the one not kept (p.16): colours compare at a glance, with no
   tap. Cards are as large as three fit across the panel (60–100 dp; the panel scrolls), the same in
   portrait, landscape and at font scale 2. Hand cards the question doesn't offer (Gold, Silver, a
   higher Tier) are no longer repeated here; the hand strip under the panel shows them.
4. **Card focus without ambiguity.** Tapping any card opens the viewer over the rows in order (each hand
   card followed by its upgrades), so a swipe walks through every colour. The hand card keeps the
   convention: "Tap the card again to upgrade Liquid Leap" and its button; its sheet names the pair
   ("… is replaced by Magical Current or Arcane Whirlpool: you keep one, the other becomes an item
   (p.15, p.16). Swipe to see them.") instead of the small thumbnails it had, which the next pages now
   show large. An upgrade card is captioned "Upgrade of Liquid Leap", is not veiled (it is not a wrong
   answer, it is what an answer leads to), says which card to choose ("Upgrade Liquid Leap to choose
   between this card and Rogue Wave next; the other becomes an item"), and in place of Confirm offers
   "Go to Liquid Leap"; a second tap on it shakes and answers nothing. `FocusCard.answeredBy` (the key of
   the card that answers for it) carries this; TalkBack has "Go to …" as an action.
5. **KEEP_UPGRADE unchanged:** the two cards large with the item icon under each, the viewer's "… goes
   to your hand" / "… becomes an item: +1 Defense (p.16)".
**Consequences:** the level-up panel is taller (three rows of three cards); the board stays above it and
the panel scrolls. Several levels in one round ask again with a fresh preview (the deck as the previous
level left it); a level with one card left to upgrade is still answered by the engine (its Keep question
shows the pair) and level 8 (the Ultimate) asks nothing, as before. Pass-and-play shows each question to
the phone as every other question is shown. A puzzle that runs to the end of the round (p43, p48) can
reach a level up when a hero gained the coins; it asks through the same panel (puzzle hands are open).

**Extended after the hands-on pass (2026-10-26, `fix/v08-upgrade-polish`):**
6. **The spells a card casts come with it.** For Gydion, Lesser Evocation vs Lesser Necromancy is
   Burning Hands / Fireball vs Vampiric Touch / Create Undead; the rows showed only the deck cards. Each
   card in the level-up rows (the hand card and both upgrades) and in the Keep row now has the spell
   cards it names under it, small and landscape as printed, each tappable into the viewer; in the viewer
   each card is followed by its spells as pages of their own ("A spell Lesser Evocation casts"; not
   veiled, never an answer, "Go to" the card that is: the hand card when upgrading, the card itself when
   keeping), and the card's sheet lists them small ("The spells it chooses from:"), a tap goes to one.
   The link is the printed text and the catalog only (`NamedCards.kt`): a name the card puts in quotes
   matched, by its letters and digits, to an extra card of the same hero ("Midas Touch" on the card is
   the spell card "Midas' Touch"). `NamedCardsTest`: every quoted name on Gydion's 18 cards finds its
   spell card, Tier I names one, Tier II two, Tier III three, and no other hero's card names an extra
   card. Generic: any future card that names its hero's extra cards gets the same. Visibility as in 2:
   only with the deciding hero's own question, and the spell cards themselves are the hero's printed
   list (nothing says whether a spell is in the spellbook).
7. **The card shrinks before a line is squeezed.** The viewer's portrait sheet is measured for every card
   it holds (collapsed; the tallest counts, so the card keeps one size while swiping) and the card gets
   what is left, up to its share and down to 30 % of the height (24 % above font scale 1.3); only then
   does the sheet scroll. With large text a card an answer leads to says what to choose in the sheet
   (it scrolls) and its bar is the button alone; the "Tap the card again to …" hint is left out (the
   button says it). At Keep the card's own "As an item" line is left out: the note says what the other
   card becomes, the row shows each card's item.
8. **The question before the round's summary.** During the person's level up the end-of-round summary
   follows the rows instead of preceding them (at font scale 2 it filled the panel).
9. **Official item icons.** Item badges outside card text are the official icons the cards print (ADR-042;
   the app's backpack-and-glyph badge only while one loads), under a card with the stat in words
   ("+1 Initiative"), so the hourglass on the card is the hourglass under it.

**Extended after the hands-on re-check (2026-10-27, `fix/v08-handson-2`):** §8 now holds for every
question (ADR-041 §7). The viewer's "Card 3 of 24" counted every spell as a card: it counts the cards
and says a spell as its card's ("Card 2 of 9 · spell 2 of 2", TalkBack the same; `focusPosition`, any
viewer whose pages name other pages).

## ADR-046 — The resolution flow: what each card did since your last choice, as cards (2026-10-27)
**Context:** The owner: "We need be more clear with resolving effects, a expandable flow of what happened
due to enemy cards for example. I shouldn't need to go into logs to see what card was discarded to defend
against my attack." The panel showed `RecentLines`: up to four flat log sentences since the person's last
answer, the rest only in the log sheet. Between two of the person's answers the computer may resolve up
to five other heroes' cards (3v3 and bigger, which is how the owner plays), a defense, forced discards,
pushes and the end of the round; the card an enemy discarded to defend was one sentence, could be trimmed
away, and was never shown as the card.
**Decision:**
1. **One entry per card resolution.** `play/table/ResolutionFlow.kt` groups the log (pure Kotlin, in the
   view model, from the events only) into entries: a hero's card resolution from its respawn (`Placed` of
   a hero from off the board) or its `ActionChosen` to the next one, so a defense, a forced discard, a
   push or a defeat caused by a card sits in that card's entry; the end of a round from its "End of round
   N." note; the turn's start when something happened there before the first card. Entries with
   something new since the log's size **before** the person's last answer are shown, oldest first, at
   most 8 (the rest are counted, "in the game log"). Starting before the answer keeps the person's own
   attack and its result together (the attack is part of the answer's events, the enemy's defense comes
   after the computer's own question); the person's own entries need more than their own choices (a
   move) to count as new, another hero's card counts even for a move ("moved 3"). Nothing new: the last
   entry before, collapsed and marked earlier.
2. **Collapsed: who, which card, what came of it.** The hero's portrait, the card as its official
   thumbnail (ADR-042), and a few words built from the events, most telling first and three at most:
   each attack's result paired with the defense that answered it ("Wasp defended with Lift Up (4 vs 4)",
   "Wasp blocked with Dodge", "Wasp defeated: Lift Up fell short (5 vs 6)", "Red melee minion defeated"),
   a spell cast, defeats, discards ("Arien discarded Liquid Leap", "… a facedown card"), Life counters,
   Lane pushes, level ups; else moved N / fast travelled to a Zone / pushed / coins / held. The end of a
   round: "Minion Battle: Red removes 1 · Blue pushed the Lane · Arien reached level 2".
3. **Expanded: the steps in the engine's words,** each event's own sentence (verified wording, page
   references kept), with cards where a step has them: the action chosen with its card, the defending
   card (its "discards" line folded into the defense step) with its Defense sum and "Defended" /
   "Defeated" in words and shape, the open card of a discard, a retrieve, a swap, a cast. A card opens the
   existing card focus viewer, the defense captioned with the Attack it answered.
4. **Impossible to miss:** an entry in which an enemy hero defended against, or was defeated by, one of
   the person's heroes starts open (and its line names the defense card). What `RecentLines` marked
   important (a hero defeated, a Life counter, a Lane push, a level up, the Minion Battle) makes the
   entry's border bronze and its line semibold. The flow sits right under the person's question (ADR-041
   §7 keeps the question first), before the moment, whose turn-over cards the entries already show.
5. **Engine: structured fields, additive, public only** (CONTRACT-CHANGES.md 2026-10-27).
   `CardsChanged.cards` (the cards the sentence names, only open ones, p.4) and `.discarded` (those that
   went to the discard pile), filled in `Game.discard` / `retrieve` / `swapCards`, Gydion's cast and
   Takahide's swaps; `Defended.attackerId`. Never a new event, never a new question: the events are
   re-derived by the replay, so old saves show the flow too. A facedown card discarded or retrieved
   leaves the fields empty, as its sentence never names it (RULINGS 51/53).
6. **No peeking.** The flow reads only events, never a view's hand: every card it shows is a card its
   step's sentence names (`ResolutionFlowTest`, at every question of a random 3v3 game for the asking
   seat), and the engine fills the fields only with cards its text names (`ResolutionEventsTest`, random
   3v3 games, plus facedown discards and retrieves). A facedown *defense* card cannot happen: p.14 has the
   defender reveal the card and discard it.
7. **TalkBack:** each entry is one button read as a sentence ("Brogan, your hero, played Onslaught: Wasp
   defended with Lift Up (4 against 4).") with "Expanded" / "Collapsed" and the action "Expand" /
   "Collapse"; each step's text is readable, each card a button ("Wasp's defense card: Lift Up, …").
**Considered:** reusing the grouped entries in the log sheet and the review's Turns tab. The review
already groups by turn with the cards at the reveal (ADR-037) and the log sheet's job is every line, so
both stay; the builder is a plain function either could call later. A new "resolution started" event
would have made grouping exact without heuristics, but it changes the log of every game and the web
client's event set; the respawn / action / "stays off the board" boundaries cover every way a card is
resolved (p.7), and end-of-turn effects simply join the turn's last card.
**Consequences:** the panel is taller after a busy stretch (five collapsed lines in a 3v3 turn, about
56 dp each); it scrolls as before and the question stays at its top. The hidden panel's peek still reads
the last recent line. Screens whose panel showed the recent lines were re-recorded.

## ADR-047 — A computer that holds up at 3v3 and bigger: teams, search and a learned evaluation (2026-10-27)

### ADR-047 part A — teams and search (`feature/v09-ai-teams`)
**Context:** The owner beat strength 10 "easily", by hero kills and pushing the lane, in 3v3 or
bigger; the top strength may think up to about 2 s per card play on the S25 Ultra. Every AI
measurement and the timing table were 2v2 (ADR-039). Four suspects: the phone's cap starving the
search in big teams, caution tuned away by self-play, lane weights calibrated for 2v2, no focus fire.
**Decision:**
- **Measure at the owner's sizes.** The AI harness plays 3v3 (Forgotten Island, the app's default
  map), 4v4 (Forgotten Island and the double lane the rulebook requires from 8 players) and 5v5, on
  mixed line-ups seating every hero equally, mirrored, seeded; tournaments report defeats per game
  (and with an empty hand) and how each side won. A deterministic work budget (engine answers in
  playouts) stands in for the phone's wall clock. The answers to the four suspects are in AI.md
  "Team sizes": starvation is real in 4v4 at 2 s, not at today's 4 s; self-play still prefers little
  caution; the lane projection over-counted three heroes' Push Potential; kills set up over two turns
  are the gap.
- **Two 3v3 evaluation changes, together** (`TUNED`, per team size, so 5–10 play 3v3 this way and
  2v2/4v4 as before): each attack card left counts 0.35 of a minion of Push Potential instead of 0.5
  (`pushPerAttackBySize`: the same minions, hunted by three heroes), and a hero with no card left to
  defend with counts its full exposure (`defenselessBySize`: stripped one turn, hit the next, beyond
  the playouts' horizon). The pair beat the v0.8 strength 10 55.5% (50.5–60.3%, 384 held-out 3v3
  games over two line-up sets: 57.8% and 53.1%) with fewer heroes lost (1.79 against 1.88 a game; a
  third fewer with an empty hand), and against the kill-hunting exploiter it held (54.2%, 2.06 heroes
  lost a game, against 55.2% and 2.14 for the v0.8 10). The Push Potential alone beat today's 10 as
  well (57.8%) but lost more heroes to the exploiter (43.8%, 2.31 a game), so it ships only with the
  floor. 2v2 and 4v4 measured even or worse with a lower Push Potential and keep 0.5.
- **Budgets:** strength 10 thinks at most 2 s per card play (was 4 s), 9 1.5 s, 8 1 s (other
  decisions a third); measured times per team size in AI.md "Budgets". The phone factor stays an
  assumption (3–4× the desktop JVM; no device measurement in this round).
- **The same search on three threads.** The samples of one answer run through a small `SampleRunner`
  interface (the engine stays thread-free for the web build, ADR-043; sequential default); the app
  supplies three daemon threads (`AiSampleThreads`, 2.15× on the desktop). Answers combine in sample
  order, so an uncapped answer is the same with any runner, and strength 10 gets about the samples it
  had in 4 s within 2 s. Search copies build no player explanations and forks answered at once share
  state (same answers for every seed, about a quarter faster).
- **No other evaluation or search change ships.** The other candidates (doubled exposure, a
  focus-fire threat model, other lane weights, racing of candidates, the defenseless floor without the
  Push Potential) did not beat today's 10 with the interval's lower end above 50% (AI.md "Team
  sizes"); racing and focus fire stay knobs.
- **A stand-in for the owner:** an exploiter profile (`Hunt`: strength 10 with a one-sided taste for
  kills) is kept as a test tool; no such style beat strength 10, so it measures robustness only.
- **Engine fix found by the 3v3 tournaments:** a Spawn point under a token is not offered when an
  effect makes it an obstacle for the unit (Stunt Doubles beyond Static Barrier crashed the engine).
**Alternatives:** a bigger budget (over the owner's ceiling); more samples (v0.7: flat); the Push
Potential alone (stronger against itself, weaker against a kill-hunter); a Push Potential scaled by
2 / heroes a side (4v4 at 0.25 measured 42.7%); joint team planning of card plays (too expensive for
the phone; part B's learned evaluation is the other route).
**Consequences:** Strength 10 (and 5–9, which share `TUNED`) plays 3v3 with the two changes and
answers exactly as before in 2v2 and 4v4 (since the merge only 5–9 do: strength 10 keeps v0.8's
knobs beside the net, "ADR-047 together" below); on the phone it thinks half as long for about the same
search in 3v3, and in 4v4 a slow card play is still cut to 65–80% of its
samples at a 4× phone. Saves are unaffected (no question added or removed; the engine fix only removes
an option that crashed). How a human beats the AI is still known only from the owner's report: the AI
does not plan kills over two turns or keep a defender back for a teammate.

### ADR-047 part B — learned evaluation (`feature/v09-ai-learned`)
**Context:** The owner beat strength 10 easily (hero kills and lane pushes, 3v3 or bigger) and asked
for an ML route "akin to chess" that does not load the phone. AI.md's own conclusion after v0.7: the
top end is flat; more search bought nothing, the evaluation is the limit. Every earlier measurement
was 2v2.
**Decision:**
- **Engine-style, not end-to-end:** keep the search; score the end of each playout with a small net
  trained offline on self-play (NNUE-style: cheap inference, offline training, iterated). Strength
  10 uses it at playout ends (`AiPlayers.LEARNED_FROM`, `EvalSource.LEAVES`); the one-ply looks inside
  playouts, the static policy and opponent model, strengths 1–9 and the coach (its thresholds and
  reasons) keep the hand evaluation. Given to 5–10 the net made each of them stronger but compressed
  the ladder's steps (6 over 5 55.7%, 8 over 7 56.8%, 10 over 9 51.6%); at the top alone it keeps
  the measured ladder 1–9 and makes the top step the biggest (10 over 9 75.0% (68.4–80.6%), 192 games).
- **Features** (`Features.kt`): 52 numbers per hero pooled per team as sum and max, 40 global ones,
  the hand evaluation's twelve terms among them; team-size invariant (one net, 1v1–5v5); read from the
  determinized copy like `Evaluator` (no hidden information). **Net** (`LearnedEval.kt`): 248 → 64 →
  32 → 1, ReLU, plus a linear skip that starts as the hand evaluation; P(Red) = σ(N(Red) − N(Blue)),
  exactly antisymmetric; logit × the hand evaluation's fitted scale = coin-equivalents, so the
  search's settings keep their meaning.
- **Weights in source** (`LearnedWeights.kt`, generated FloatArray literals, the feature-schema hash;
  `LearnedNetTest` fails on a mismatch): pure Kotlin, so the web build (ADR-043) shares them.
- **Training** (opt-in tests, pure Kotlin, seeded, bit-for-bit reproducible): self-play at strength 7
  and variants (a noisy one, an aggressive kill-seeker that ignores its own exposure, 6, 8) across
  2v2–5v5 weighted to 3v3+; targets are λ-returns (λ 0.7 per recorded position) bootstrapped from the
  hand evaluation; AdamW with early stopping on held-out line-ups. Generation 1 played with the
  generation-0 net and was kept (58.3% against it); generation 2 measured no better (52.6%, 47.9%) and
  was dropped.
- **Measured** on line-ups never used for training or tuning, mirrored, 192 games each, 95% Wilson:
  strength 10 with the net against the strength 10 before it — 3v3 67.7% (60.8–73.9%), 2v2 67.2%
  (60.3–73.4%), 4v4 65.1% (58.1–71.5%); over strength 9 75.0% (68.4–80.6%).
- **Found on the way** (self-play and tournaments over all 32 heroes at 3v3+): two engine crashes next
  to Takahide's Spinning Blade — Wasp's Telekinesis offering a unit with no space it could enter, Razzle's
  Stunt Doubles spawning into a token's spawn point the blade turns into an obstacle once the token is
  removed (p.19) — fixed with `WaspTest` / `RazzleTest` cases.
**Alternatives (measured and dropped, AI.md "Learned evaluation"):** training on the game result alone
(the best held-out log-loss, 37.5% in play: the search exploits a sharp, noisy evaluation); larger λ
(0.85: 58.9%, 0.95: 51.6% at strength 7); the net also in the one-ply looks (45.3%); a third
generation; iterating the teacher on the same games (no gain beyond noise); the net at strengths
5–10 (each stronger, the ladder's steps compressed).
**Consequences:** Strength 10 (Expert, and a save's Expert) plays stronger at every team size;
strengths 1–9, the coach and saves are unchanged (no engine contract change). An evaluation costs
about twice the hand one (about 40 µs against 21 µs for a 3v3 position on the desktop); decision
times at 3v3 are the same with and without it (card plays 395 / 833 ms mean / p95 against 415 / 822
ms on the desktop, uncapped); 3v3's own cost is part A's budget question. A change to the features
needs a retrain (one command, AI.md "How to retrain"); the training games live outside the repo
(`D:\.goa-qa\v09\a2\data`) and are reproducible from their commands.

### ADR-047 together — the merged top strength (`feature/v0.9`, 2026-10-28)
**Context:** Part A tuned two hand terms for 3v3 with the hand evaluation at the playout leaves;
part B's net was trained beside v0.8's knobs and judges strength 10's leaves. Both terms are among
the net's inputs, so the knobs could have moved its inputs off what it was trained on.
**Decision:**
- **The net keeps its own frozen knob set.** Its inputs are computed with `Features.KNOBS` (the
  defaults) and `Features.SCALES` (v0.8's `TUNED` scales), never a profile's; the training teacher
  uses the same set. (This was already true of the code by construction; it is now explicit and
  tested, so a later change to `TUNED` cannot shift the net's inputs silently.)
- **Strength 10's hand parts keep v0.8's knobs too** (`AiPlayers.TUNED_WITH_NET`: its one-ply looks
  inside playouts, static policy and opponent model); strengths 5–9 keep part A's 3v3 knobs. Measured
  on fresh 3v3 line-ups: the net with part A's knobs beside it against the net with v0.8's, 45.8%
  (38.9–52.9%, 192 games) — no gain, so the simpler composition the net was trained in ships.
- **Kept from part A for strength 10:** the 2 s budget, the three sample threads, the quiet search
  copies, the harness, the engine fixes.
- **Measured against v0.8's strength 10** (its exact answers, deterministic; 192 mirrored games per
  size on line-ups 2000–2095, which no stream tuned or trained on): 3v3 64.6% (57.6–71.0%), 2v2 69.3%
  (62.4–75.4%), 4v4 60.9% (53.9–67.6%); against part A's kill-hunting exploiter 66.1% (59.2–72.5%) where v0.8's 10 won
  51.6% (44.5–58.5%) on the same 192 games; ladder in 3v3: 10 over 9
  67.7% (57.8–76.2%), 9 over 8 61.5% (51.5–70.6%).
**Alternatives:** (a) part A's knobs beside the net (measured no better, above); retraining the net
with part A's knobs in its inputs and teacher (a new generation of self-play; not needed while (b)
holds, and the knobs only help the hand evaluation's own search); the net for 5–9 as well (part B:
it compresses the ladder).
**Consequences:** The merged strength 10 wins mostly by pushing and loses more heroes than v0.8's 10
(3v3: 1.98 against 1.29 a game): it trades heroes for the lane. Against the kill-hunter it wins far more often
than v0.8's 10 but loses about as many heroes to it (2.25 against 2.10 a game). How a human who hunts kills fares against it is the device game night's question (ROADMAP
M20c). Timing (desktop, three threads, the 2 s cap): card play p95 256 ms in 3v3 and 417 ms in 4v4,
≈ 1.0 s and ≈ 1.7 s at a 4× phone, inside the owner's ~2 s; the net costs nothing measurable per
decision (the hand evaluation on the same 3v3 games: 262 ms).

## ADR-048 — The Android APK on GitHub Pages (2026-10-28)
**Context:** Friends got the APK through a Drive link and the owner through the private
`goa-companion-releases` repository; neither is a stable public link. The web app (ADR-043) owns
`https://quintond.github.io/goa-companion/` but has not been deployed from main yet, so the Pages
site was empty (404).
**Decision:** The signed APK is an asset of a release of the public `QuintonD/goa-companion`
repository (tag `vX.Y.Z`, `GoA-Companion-X.Y.Z.apk`), never a file in git. An orphan branch
`pages` holds a download page (`site/android/index.html`, colours from DESIGN) and a workflow that
fetches the newest release's APK, fills in version, size, date and SHA-256, and deploys the site:
`/android/` is the page, `/android/GoA-Companion.apk` always the newest APK, and the root redirects
to `/android/` until the web app takes it. The `github-pages` environment allows `main` and
`pages`.
**Consequences:** One link for every friend, updated by a release plus a push to `pages`. A Pages
deploy replaces the whole site, so before the web app's first deploy from main, `web-pages.yml`
must carry `android/` the same way (fetch the newest release's APK) or the download disappears.
The APK is public, like the repository: the owner accepted publishing the official assets when the
repository went public (2026-10-25, the web app's ADR-043 on `feature/web`), which relaxes ADR-034.

**Addendum (with the web app's first deploy, 2026-10-28):** The web app now owns the site, so the
download moved into its deploy: `web/android/index.html` (the page) and `web/android/add_download.py`
(fetches the newest release's APK into the built site's `android/`, fills in version, size, date and
SHA-256, and the release's notes through GitHub's Markdown API without their title and Install
sections) run in `web-pages.yml` on main, after the tests, before the site is uploaded. The web
app's service worker leaves `android/` alone (an installed web app would otherwise answer the
download page's address with itself), and nothing there is precached. The `pages` branch and its
workflow are retired and `github-pages` deploys from `main` only again. A new release reaches the
page by running the workflow on main (`gh workflow run web-pages.yml --ref main`); the download page
links the web app for iPhones, the root is the web app.


## ADR-051: The coach suggests and reviews, with a fitted chance (v0.10)
**Status:** accepted, 2026-10-31.
**Context:** The owner: "The suggestions should be more vast and specific." The coach only reacted after a choice, spoke on 2.5% of decisions, had seven kinds of reason, never said what it would do, and its σ(score / 15) said 96% where 81% won.
**Decision:** Additive on `Coach` with defaults, so the web and existing callers keep working: `suggest` (ranked options, chance, confidence, line, reasons, threats, round plan, the hero's official tips) and `review` (every decision of a game marked, from the save). `prepare` stays as it was and pays for no words; `suggest` adds samples on the same seeds. Win chance by Platt scaling per team size on stored self-play, shown to the nearest 5, used by the turning points too. The coach keeps the hand evaluation (`learned = HAND`). Confidence from the paired samples: "too close to rank" rather than ranking noise. Reasons only from events and printed values, each with its page, and silence stays allowed. `Hero.advice` joins the catalog through the importer, verbatim from source 3 (dataVersion 5). Text in the engine, as the nudges' is; the sheet's own words in string resources (the first in `:feature:board`). Android only: the web table keeps compiling and its controller ignores the new actions.
**Consequences:** A strength-4 player following the top suggestion wins 79.7% (68.3–87.7%) against strength 6 in 3v3. The sheet's advice is as strong as a strength-8 look: it lifts a weak player and does not improve a strong one (AI.md "Known weaknesses"). Three in four decisions are honestly "too close to rank". Marks are relative to that look, so strength 10 is told of mistakes too. On a slow phone fewer samples and then no round plan, never a late sheet. The phone factor is still an assumption. Android builds of a checkout on C: with output on D: fail in Hilt's KSP ("this and base files have different roots"): this stream built Android from a detached checkout on D:.
**Rules audit (independent, same day):** 22 findings, all fixed with `CoachTruthTest` holding the worst. Teammates' hidden cards reached the text and the chances (only enemies were resampled, so `NoPeekingTest` missed it: the coach now guesses teammates too). The Life cost ignored card text such as the Bounty marker and could hide a game loss. Block cards counted as "no defense"; threats' numbers now come from the Defend question's own previews, immunity removes a threat this turn, and a card whose text sets what it takes gets no number. "But Y is" could name a card that also falls. Also: token placements read as the hero moving, the Pity coin as card text, persistent runes as going back, the Minion Battle's removals past what a team has, and wording throughout.

## ADR-053 — The game's own look: the painted board and the rulebook's parts as the app's frames (v0.11, 2026-11-01)
**Context:** The owner: "Can you get closer to the original game aesthetics within the app? Using the original
assets e.g. board, cards etc." Mock-ups (`design/mockups/original-look/`) were approved: "This is the right
direction. Create and implement a visual overhaul... For the dashboard you can have a setting to switch between
the two styles you presented." ADR-042 had put the cards and a steel-coloured banner in, inside our own frames, on
a board the app drew. The two styles shown were the board's (screens 1 and 2), so "the dashboard" was read as that.

**Decision:**
1. **The painting is the board.** Each map has `BoardMap.art`: an image in a frame that lines up with the plain
   hex layout, placed through `HexLayout`'s rotation (`artPlacement`, tested against every space on every map in
   every orientation). Forgotten Island is the top-down art the map import checked space by space; the other
   three are the checked photos of the mats, flattened by their homographies (`MapPainting`, the `mat` outlines in
   `overrides.json`). This supersedes ADR-033 point 5. The drawn map stays as the fallback while it loads and if
   it fails, and the map's rules data is untouched: the art is a picture under the same spaces.
2. **Spaces past a photo's edge** (25 on Across the River, 12 on Magma and Ice) take their ground from a nearby
   space of their Zone, hex onto hex so the printed lattice carries on, keeping whatever the photo does show. Their
   Spawn points and Zone edges are drawn by the app from the data (`art.uncovered`), so nothing printed there is
   made up and no space is missing.
3. **Lighting is the board's language**, from rulebook p.8: the Battle Zone in full colour with a thick white edge,
   the rest dimmed and desaturated; a question's spaces take the light the same way (`MapLighting`). Overlays use one
   theme-independent palette (`ArtBoardPalette`) with a dark halo, checked against the paintings: the printed
   art under them doesn't change with the theme.
4. **A setting between two board looks:** `AppSettings.boardStyle` (device preference, in the backup like
   `timerLayout`): **Miniatures**, no grid, the rulebook's minion miniatures with a small type badge, because
   Blue's Melee and Heavy are too alike at board size without it; **Grid and discs**, hex hairlines and the discs.
   Heroes are portrait tokens in both: only one hero miniature appears in the rulebook.
5. **The rulebook's and the cards' parts are the app's frames**, through the importer, by PDF page and object
   (`LookAssets`, `official/SOURCES.md`): the real banner, the slate plate and its brackets, the title plate, the
   coloured text boxes, ribbons, Life and Wave counters, the coin, action symbols, the dashboard frame, the
   battlefield silhouette, each hero's card back from source 2. This relaxes the asset policy's "our own frames".
   Three things go beyond a crop, each recorded in `SOURCES.md`: the banner is composed from a footer's band and a
   header's medallion, the miniatures are toned as the page prints them (the PDF holds them grey and colours them with
   a blend), and the title plate and brackets are masked. Fonts stay OFL stand-ins (ADR-042).
6. **Plates are dark in both themes**, like the banner and the cards themselves; what sits on one is themed dark
   (`GoaPlateTheme`, `GoaPlate`, `GoaSheet`; web: the tokens are set on `.goa-plate`, `.goa-card`, `.goa-sheet`). The
   light theme keeps its warm page around them. The running timer stays dark in both themes, so it doesn't light up a
   dim room. Rules pages read on the dimmed parchment in both.
7. **The official gear and star are the team marks** (`TeamMark`), replacing the diamond and disc: shape as well as
   colour, the game's own. **Contrast is checked on the art**, not only on tokens (`LookArtContrastTest`): the slate at
   its lightest pixels, the parchment at its darkest. It moved dark team red to `#E76C61`. Surfaces moved from navy to the
   slate's tone (`#1E2327`, `#2A3136`); the canvas stays navy.
8. **Web:** the same parts in CSS, with the painting in its own composited layer under the SVG board, because a gesture
   rewrites the SVG's transform every frame. `official/ui/` and the team marks are in the shell's precache; maps load on demand.

**Deviations kept on purpose:** dark canvas; the zoom cap on art maps (88 dp a hex, 120 before) because the paintings go
soft; the top bar's width rule gives way to the medallion, so some actions move into More on narrow phones; deck rows stay
three named columns rather than the mock-up's five; the turn track keeps hero names.

**Consequences:** About 2 MB more assets (36 MB of official images, from 34). The catalog fingerprint in `GameParityTest` was re-pinned for the maps' art (no
transcript of play changed). Every screenshot baseline changed. The Forgotten Island source is a community repo
(CasperCB/Guards_Replay, pinned by commit in `overrides.json`); the three flattened maps are a BGG user's photographs of
the mats (attributed in `SOURCES.md`), so those are a person's photographs of Wolff Designa's art, on the public site: a
higher-quality file from Wolff Designa would replace them with no code change, because `BoardMap.art` is all the app reads.
**To verify on hardware:** panning a double-lane map with about 30 miniatures on the S25 Ultra; panning and memory (about 15 MB) on
an iPhone; slate-card scrolling on an iPhone (Playwright's software WebKit measured 72 ms a frame on the match log, which may overstate it).

## ADR-052 — Full-round puzzles: what is known about the enemy, and how far (2026-10-31)
**Context:** The owner: "The puzzles should be expanded to a full round." Every puzzle was a turn or less.
The round's plan was to add four-turn puzzles with the enemy's *cards* known and everything else
adversarial, and to let a feasibility spike set the budgets. The spike found that model out of reach.

**What the spike measured** (2v2, positions mined at round starts of self-play games; desktop, 4 threads):

| Test | Result |
|------|--------|
| The current solver, cards known, 1 M nodes a position | 20 positions: 5 proven, all trivial (5–49 nodes, goal met in turn 1–2); 15 out of budget at 60–1 700 s |
| df-pn with weak sums and the 1+ε trick, 6 M engine runs | The same 5; the other 15 out of budget at ~1 M positions |
| A prover that tries a sibling's plan first (`PlanProver`), 10 M engine runs | Nothing past turn 2 |
| One rigid player plan, every enemy answer open: distinct positions | Over 4 M, with most of turn 1's branches not yet visited: 12 of 12 positions hit the cap |

So one proof of a four-turn goal against enemies free in everything but their cards is far beyond the whole
budget (4 threads × 12 h × ~20 000 engine runs/s ≈ 3.5 × 10⁹ runs). Most enemy answers don't merge: two heroes
at 5–20 options a turn over three or four turns.

**Decision:**
1. **The enemy's plays are known in more detail than planned: its cards all round, and also what it does with
   them up to a turn.** From that turn on (`openFrom`, shown on every card), and at every defense and every question
   asked while someone else resolves a card, and whenever the player makes a known answer impossible, the enemy answers
   as hard as it can. This goes further than the plan's "enemies answer adversarially in everything else": *on the known
   turns they don't*, unless disrupted. It is the smallest change the numbers allowed, and the app says so to the player.
   The known actions are the ones the self-play game really played, so positions and plays are legal by construction.
2. **2v2, the player on both heroes.** No friends: a teammate answered in the player's favour makes a four-turn plan
   unreadable. 3v3 was not tried: 2v2 gave enough survivors, and the owner can read the plan of two heroes on a phone.
3. **A proof, as before, and only ever a proof:** a plan that reaches the goal against every answer that is still open.
4. **The filter** rejects: a solution ending before turn 4; a goal forced by the end of turn 2 or 3; every first card
   working for both heroes; a turn with no choice that matters; `s7` or `s3` solving it; the first option at every
   decision solving it. Mining's budgets leave too much unknown, so a second pass with longer ones
   (`FullRoundDeepTest`) decides: it cut 14 of the first 40 survivors, and STATUS.md shows its table.
5. **Answer keys hold one line, and the proof is a certificate in test resources.** Off the line the status comes from a
   budgeted solve (500 expansions and 350 ms an answer, none in turns 1–2), so a losing line may stay PLAYING until the
   solver proves it or the round ends. An off-line win counts. Try again takes back a turn at a time.
6. **`PlanProver` replaces the proposed df-pn** (kept in test sources for the measurement): its history table is what
   works. The AI's static policy as move order made proofs slower and larger, so it is off, and the search doesn't move
   when the value stream changes the evaluation.

**Tried and dropped:**

| Tried | Why dropped |
|-------|-------------|
| Enemy free in everything but its cards (the plan) | The table above |
| df-pn | No proof the plan-first prover didn't find faster; more code |
| The static policy as move order | 577 933 runs and 19 738 positions against 220 452 and 2 416 on the same position |
| `Survive` as a mined goal | 37 of 37 out of budget in the sample, none survived: left out (it stays available to a hand-made puzzle) |
| Double oracle | The known actions removed the need |

**Consequences:** Puzzles teach a real thing: a card played or spent now for a turn later, an enemy's spare card stripped
so it can't defend in turn 4, the Minion Battle counted from turn 1. The weaker statement has a price. In the known
turns the enemy doesn't react to the player, so a plan can lean on an enemy walking into it. Off the shipped line, MISSED
comes late. No first-turn option has been *proven* to lose in any puzzle (that proof is out of budget): what is proven is
how many win, and the text never says a first card loses unless it is proven. No one has played these on the S25 Ultra,
and no hands-on pass happened on the emulator (`device_open`: "Android emulator video needs working ffmpeg with the libx264
encoder", still so after ffmpeg was installed: the app's local server needs a restart): `FullRoundFlowTest` on `goa_s25b` and
the screenshots stand in, and neither plays a whole round by hand.

**The audit (2026-10-31).** An independent audit of r01–r23 found the proofs and positions sound and 18 puzzles with a false
sentence or premise. What changed:

1. **The note says what is true.** The enemy doesn't always "answer as hard as it can": off the key it uses the static policy
   in turns 1–2 and when the budget runs out, so a win off the line may not be a forced one. The screen says that, and every
   later turn's plan is one tap away ("Show later turns"): a plan four turns long needs them.
2. **The gate that let it through is closed** (ENCODING.md, `FullRoundGateTest`): a proven loss in turn 3, each claim of the
   text taken away and asked again, random clicks, all recorded in `rounds/gate.txt` and held by a test. What the probe can
   and can't say: a win without the idea forbids the claim; no plan found only means none was found in 120 s. Nothing proves
   an idea necessary. Building this took three tries: a ban on a choice does nothing where an attack has a single target
   (never asked), and a goal met by the banned defeat itself counted as a win. So probes forbid what happens on the board.
3. **Titles say what holds.** Removing the idea still won for most of the book. Puzzles stayed when something else could be
   claimed truthfully: their text says "other plans win" (each one recorded in `rounds/claims.txt`) and calls only measured
   decisions proven losses. Cut: r09, r11, r22, r23 (the lead's); r02, r03, r13 (no proven loss in turn 3, even at 60 s an
   option); r05, r06, r16 (every claimed idea won without it); r08 (nothing could be claimed). Added, mined or from the pool,
   against this gate: r24, r25, r27, r28, r31–r33, r35–r37, r39. Tried and failed the gate unshipped: r26, r29, r30, r34, r38.
4. **Grades come from what is measured**, not from `openFrom` (ENCODING.md).
5. **Strength sentences are gone from the text**: STATUS.md has the table with its date.

Still true after this: many puzzles have several winning plans, so they teach one way, and say so. Ten of the 23 have only
"holding this card, or skipping what it offers, loses" as their turn-3 losses on the line: real, but thin proof that the turn
matters. Strength 10 solves 8 of the 23 with the v0.10 net (`gate.txt` is measured on it).

If the convention is rejected, the book's second part can be dropped by emptying `Puzzles.fullRounds`: nothing else
depends on it, and the 50 and their keys are untouched.

**Second audit (independent, same day):** the proofs and every "proven to lose" sentence held. Fixed: a plan's space under "Show later turns" pointed at nothing, so the later plans are now outlined while they are shown; the enemy's fifth card was never on screen though defenses rest on it, so it now shows, marked "–" (`PuzzleInfo.keeps`); r33 is cut (no Tree is needed at all), which leaves Mortimer in one puzzle; four titles that claimed an idea the prover doesn't need are renamed; "what they share" became "every plan we found", since nothing proves it of all plans; and several sentences now say "on this line".

## ADR-049 — A net that knows heroes, cards and pieces (v0.10, 2026-10-31)
**Context:** The owner asked for a stronger computer with every hero, and beats strength 10 by hero kills
and pushing the lane in 3v3 or bigger. v0.9's net pools 52 generic numbers per hero per team, so it
cannot tell what a hero or a token is for; it wins by pushing and loses heroes (ADR-047 together).
**Decision:**
- **Extend the net, keep what measured:** N(team) = MLP(pooled features) + linear skip + a per-hero linear
  correction on each of the team's heroes' 52 numbers + a value per card id and place (in hand, played,
  resolved, item, extra place). The tables start at zero and decay towards it. New inputs: per team, each
  piece kind's count and nearness to the Battle Zone and to enemy heroes, markers per kind, counters per
  key. P(Red) = σ(N(Red) − N(Blue)), the coin scale, λ 0.7 targets from the hand evaluation, team-size
  invariance and "reads only the determinized copy" all stay. Tables are data: no logic depends on a hero,
  and a hero or card they do not know adds nothing.
- **Trained** on the 6 399 stored games and 4 000 new ones (the net in self-play, low-uplift heroes
  seated more often, kill-punishing variants in 40% of the mix). The checked-in net is seed 3 of three.
- **Weights as Base64 text in Kotlin source** (exact bits, 209 KB of source for 33 900 floats; the
  FloatArray literals took 243 KB for 18 300). An evaluation costs 1.34× v0.9's.
- **v0.9's net stays playable in test sources** (`net=v09`, the same answers, `FingerprintTest`): every
  later measurement can compare with it.
- **Only strength 10 changes.** Strengths 1–9 and the coach keep the hand evaluation; `Evaluator` is
  untouched.
- **Measured** at the phone's work on line-ups never used for training or choosing, against v0.9's 10: 3v3
  60.5% (55.6–65.2%, 400 games), 1.71 heroes lost a game against 1.96; 2v2 59.4% (52.3–66.1%, 192), 0.91
  against 1.16; 4v4 56.8% (49.7–63.6%, 192), 2.29 against 2.49. Against the kill-hunter
  74.0% (67.3–79.7%, 192) where v0.9's won 62.0% (54.9–68.5%), 2.10 heroes lost a game against its 1.70 (v0.9's: 2.27 against 1.49).
  10 over 9 in 3v3 84.4% (75.8–90.3%, 96). No hero's uplift over v0.9 is negative in 400 games; the
  set-up heroes gained most (Gydion +41%, Trinkets +28%, NebKher +20%, ±22 points).
**Alternatives (measured and dropped, AI.md "v0.10"):** a retrain with neither new part (48.4%, so the
parts are what pays); per-hero upgrade tables by Monte Carlo control (138 946 explored answers; "which
to upgrade" showed nothing beyond chance, a table of "which to keep" 50.6% over 1 000 games); searching a
tied answer again to the end of the next turn (48.3% over 1 000 games, at strength 7 only); other
λ, table decay, data subsets. A second new generation was not played: generation 2's net did not beat
generation 1's head to head (46.9%), it only lost fewer heroes.
**Consequences:** A feature change needs a retrain (AI.md "How to retrain") and re-pinning
`GameParityTest`; the JVM and Node agree on the new transcript. Training data outside the repo:
`D:\.goa-qa\v09\a2\data` and `D:\.goa-qa\v10\value\data`, reproducible from their commands. Not
measured: the real phone's factor and decision times on the new net (`TimingTest` was not rerun; the
extra cost is one evaluation per playout), and whether a human hunting kills fares worse, which is the
device game night's question. In a one-ply look inside a playout the hand evaluation still answers, so
where a token goes in a playout is chosen without the net's knowledge.

## ADR-050 — Deeper search does not pay; the phone's speed gets measured (v0.10, 2026-10-31)
**Status:** accepted.
**Context:** Strength 10 is flat Monte Carlo: one ply at the root, playouts to the end of the turn. The owner's kills
are set up over two turns, past that horizon. The plan: approximate policy iteration, a learned move policy to make deep
playouts affordable, then deeper horizons and perhaps a tree, each kept only if it measures better. The first step
was a gate: with no time limit and good later turns, does looking further win at all? The 3–4× phone factor behind every
budget had never been measured, and no agent has the phone.
**Decision:** Deep search is out, so the policy has no job, and neither it nor the deeper search was built. Strength 10
plays as before. What ships is the measure: `AiBenchmark` in `:core:game` (pure Kotlin, the same seeded 3v3 card plays on any
device, cancellable) and a plain row in Settings → Data, with a line to copy and send back. The work counter became atomic,
so a threaded run counts every answer; answers are unchanged.
**Evidence (3v3, tune family, mirrored, AI.md "Depth and speed"):** the end of the next turn with later cards chosen by
a small search, against today's 10: 22.7% (12.8–37.0%, 44 games) on the v0.10 net, 38.2% (23.9–55.0%, 34) on v0.9's, at about
15 thread-minutes a game against about 2. Without that search: 33.3% (24.7–43.2%, 96) and 23.8% (15.8–34.1%, 80). Double the
search at the phone's work: 42.2% (35.4–49.3%, 192) and 43.8% (34.3–53.7%, 96 on v0.10). Half the work: the full budget
won only 46.9% (37.2–56.8%, 96 on v0.9). Several of the deep runs were stopped by a 2-hour limit before their 96 games.
**Alternatives:** Training the policy anyway: it could only approximate a search that already loses. A horizon at the
end of the round: built, not played, for the same reason. A tree over the team's own choices (ISMCTS): not tried, as the
plan kept it for when cheaper, deeper playouts had shown that the root's one ply was the limit. Variants kept in commit
`7477dbcd`, out of production.
**Consequences:** The next gain is expected in what judges a position, not in more search; that is a reading, not a proof.
Two-turn kills stay unplanned, so what the owner exploits is not answered here. Since half the budget lost nothing
measurable, a slower phone than assumed costs wait, not visible strength, within that test's wide interval. The phone
factor stays an assumption until the owner sends back the line: run it twice and keep the higher, as one desktop run in
five read 45% low for an unknown reason. Not on a device or an emulator yet.

## ADR-054 — Snorri's runes on the table: below the Turn slots, in the game's own tokens (2026-11-01)
**Context:** Owner: "Look into snorri and how we can better represent his totems in the ui" (Snorri has runes; Totems are
Tali's), then "Good go ahead" on the proposal. The hero sheet printed the marker kind ("Marker_rune_axe marker · from Snorri"),
the view dropped each rune's Turn slot, and nothing said which rune was active, though most of his cards read it. A test
fixture used a kind the engine never gives (`poison`), which hid the raw names; Poison and Bounty had them too.

**Decision:**
1. The marker tokens come from the pinned Stats-of-Atlantis commit through the importer (`MARKER_ICONS`,
   `official/icons/marker-*.webp`, listed in `official/SOURCES.md`).
2. `MarkerView.slot` carries the Turn slot, generically: the UI draws any marker that has one below its slot and names no
   hero. The words and the rule "the marker below the current turn's slot is active" are in `core:play` (`MarkerFacts.kt`),
   shared by the phone and the web. Between turns (end of round, game over) none is shown as active: no action reads it then.
3. The rune questions carry their tokens in `DecisionContext.optionMarkers`, not on `Choice.Option`: answers in a saved game
   are compared with the options, so a new field on the option would stop old answers matching.
4. A card in the hand says whether it has a line for the active rune, read from the catalog's `{rune_*}` markup: nothing is
   hand-written per card. The Defend question needs no such note: its Block preview already says when an Oath falls (`SnorriTest`).
5. Runes are not drawn on the map: they lie on the dashboard, not on the board.

**Consequences:** Inline symbols in card text are still the Material stand-ins (`GameIcons`): the source has the plain rune art
(`rune_axe.png`…), not imported, as that is a separate change to how card text draws icons. The tokens are small on a phone (about
22 dp on the dashboard, 17 dp on the chip), so the words under the frame carry the detail; not yet read on the S25 Ultra. No
`SyncDocument.VERSION` bump: no synced type changed.

## ADR-055 — The Play tab: Board and Card trivia in the bottom bar (2026-11-02)
**Context:** Owner: "Lets move the board and card trivia down into the bottom bar under a 'play' icon". Both sat on the Heroes
top bar, on a phone behind "More options", so the app's biggest features took three taps to find.

**Decision:**
1. A fifth tab, Play, between Draft and Players (`TopLevelTab.PLAY`, web `Tab.PLAY`), with its own back stack like the others
   (ADR-020). Its first screen (`PlayHomeRoute`, `#/play/home`) has two cards: Board, whose text names the games against the
   computer and the puzzles that still live on Boards, and Card trivia. Games and puzzles stay on Boards: moving them was not asked for.
2. The Heroes top bar is Layout, Rules, Settings. With two icons gone, "More options" held only the layout switch, in the same
   width as the switch itself, so it goes too, on both platforms.
3. A hero's "Learn the numbers" stays on the Heroes tab, as a board opened from a draft or a match stays on its tab on Android:
   Back returns to the hero. On the web, where a route names its tab, `Trivia(heroId)` is on Heroes, and the quiz and the
   leaderboard stay on the tab that opened them. Older ADRs that place these on the Heroes tab describe their time.
4. Five labels share a phone's width: at large text they share one size, capped by the screen's width, so none loses letters.

**Consequences:** One more tap to a board from Heroes on a wide screen, where the icon was on the bar; one fewer on a phone.

## ADR-056 — Online games: the server runs the rules, Pages carries everything static (2026-11-02)
**Context:** Owner: full served PvP with public leaderboards, GitHub Pages as the primary host and oldboi as backup and overflow. GitHub Pages serves files only: it cannot run a game, hold a hidden card or check a result, so a live game always needs a machine. ADR-036 kept the rules on the phones because the sync server was only a mailbox for friends who trust each other; opponents on their own phones cannot hold each other's hands.
**Decision:** Details and the wire contract are in [ONLINE.md](ONLINE.md).
1. **Hosting.** Pages carries the app, the APK, `network.json` and the leaderboard snapshot; oldboi runs only live rooms (`goa-game`, `/game` on the relay's public port 8443; 443 and 10000 are other apps'). When oldboi is down leaderboards still read from Pages, and running games wait and resume. This is the nearest honest reading of "Pages first": oldboi is not a spare for live games, it is the only machine that can run them.
2. **The server is authoritative for online games only.** ADR-036 stands for group sync, the relay is untouched and local play stays on the phone.
3. **Publishing is a pull.** A scheduled Action in the separate repo `goa-leaderboards` fetches, validates and commits JSON only. oldboi holds no GitHub credential: Pages sites of one account share a browser origin with the PWA's IndexedDB, so a publishing token on the home server would be a path to group keys.
4. **Accounts carry no personal data:** a display name, hashed token and recovery code. No email or third-party sign-in, so nothing to configure with Google or Apple and less to safeguard. The cost: losing the code loses the account, and one person can make several (limited per client; the board needs 5 rated games).
5. **Rated games are server-played only.** Ratings stay derived from the ordered log (AGENTS.md). Group match logs never feed the public board: they are written by clients and could be forged.
6. **Clients present `GameUiState`** through an online driver; `GameViewModel` and `GameController` are untouched. A remote `GameSession` was rejected (synchronous API; fork, save and undo need a whole game).
**Rejected:** a phone hosting the game with oldboi only as signalling and fallback. It would make oldboi a true backup but the host could read every hand, a backgrounded host stops the game, and rated results could not be trusted. GitHub Issues or Actions as a game backend: against GitHub's terms and too slow.
**Consequences:** oldboi down means no online play. A deploy needs a root build under `goa-gradle` and waits for running games. A rules fix can void a running game, in words, unrated. Nothing stops a player consulting an AI on another device: the board is community fun. ADR-034's note stands: a public release with official assets needs Wolff Designa's permission, which only the owner can get.

**Addendum (hardening, 2026-11-02):** after an adversarial review of the server, in [ONLINE.md](ONLINE.md). Running games and open rooms have separate budgets, and a room nobody joined closes in 10 minutes. A game that can't be restored is voided alone. A team's question goes to a teammate who is there (`Decision.teamDecision`, the engine's seat unchanged). Being away is durable. Health is outside the rate limits and socket upgrades have their own. A long catch-up comes in pages (`Table.more`, a plain added field: the driver needs to tell a page from news). A socket links only the games it names. Unrated: a team with no answer of a person's own, and the eleventh meeting of two people in 7 days, read from the log. No kick in v1. Tokens can't be revoked except by deleting the account.
**Addendum (Web, 2026-11-02):** The PWA side, in `web/app/.../play/online/`; details in [ONLINE.md](ONLINE.md) "The web client". (1) `GameScreen` split: a `GameTable` draws a `PlayUi` for whoever runs the game, and both `GameController` and `OnlineGameDriver` feed it, so the online table can't drift from the local one. Take back, Coach and the computer's speed hide when `play.online` is set. (2) The resolution flow view (ADR-046) is ported, and shows when `play.flow` isn't empty: online always, locally not until `GameController` publishes a flow, which this stream was told not to change. (3) A host only `network.json` names is skipped rather than tried, because this build's CSP can't reach it and every browser would otherwise fail on it. (4) The server's REST errors carry a code and no words, and `onlineFailure` reads only `Refusal` codes, so `bad_recovery_code`, `bad_name`, `bad_room` and `map_unavailable` would all read "can't be reached", and `unauthorized` would never reach the home screen's `BAD_TOKEN` path. `WebOnlineGateway` handles these for now; the shared `OnlineGateway.kt` is the better home, so Android doesn't redo it. (5) The fake game server of `online.spec.ts` plays a recording of the real engine (`fixtures/online-game.json`, re-recorded with `GOA_WRITE_ONLINE_FIXTURE=1 :web:app:jsNodeTest`); `OnlineRecordedGameTest` decodes it with this build's wire types and drives the real driver with it, so the fake can't drift from the contract unnoticed. `online-real.spec.ts` plays the real rules when `GOA_GAME_SERVER_URL` names a local `:server:game:run`.
**Addendum (Android, 2026-11-02):** `core:data` implements the seams of `core:play`, so it now depends on it (`core:play` depends only on `core:data-contracts`, so no cycle). The account lives in `noBackupFilesDir` rather than under an exclude rule: Android guarantees that directory is never backed up, whatever the rules become, and `no_backup` isn't a domain a rule could name anyway. Invites use the custom scheme `goa-companion://play/<code>`: a verified App Link needs `assetlinks.json` at the origin's root, which a project's Pages site can't serve; any app can fire the link, and all it does is seat the person in a room they can leave, since a game can't start until they say Ready. The server's REST errors carry a code and no words, so the words are the client's (`OnlineWords.apiError`). The QR and scanner code is a small copy of feature/sync's, because features don't depend on each other. Details in [ONLINE.md](ONLINE.md) "On Android".

## ADR-057 — Smoothness: a Baseline Profile, one decode per image, nothing per pan step (2026-11-02)
**Context:** Owner: "see if we can make any efficiency gains/optimisations to smoothen the app ux". We measured before
changing anything. The release APK had only the libraries' profile (`baseline.prof` 13 KB), so all the app's own code ran
interpreted and JITted at every first use. A screen of 40 plates asked Coil for 200 images. On the web, one pointer move of
a pan on the board recomposed the whole map. The list screens, the card scans (Coil sizes them to the tile), the catalog
parse, the ratings replay and the engine were already off the main thread or sized correctly.

**Decision:**
1. **Baseline Profile.** `:baselineprofile` (`com.android.test`, `androidx.baselineprofile` 1.5, which works with AGP 9.4)
   collects a player's first minutes: the start and the Heroes tab (also the startup profile, which orders the dex), the hero
   page, every tab, Puzzles and a game on the painted board. The result is committed in
   `app/src/release/generated/baselineProfiles/`; regenerate it for a release with `:app:generateBaselineProfile` on an
   emulator (stale rules are ignored, new code just isn't precompiled). `profileinstaller` is declared directly: the APK is
   sideloaded (ADR-048), so no store delivers the profile; the phone applies it at its next idle maintenance. The measuring
   build types the plugin adds (`benchmarkRelease`, `nonMinifiedRelease`) sign with the debug key and install as
   `dev.quinton.goa.bench`, beside the release app and its data.
2. **`ReportDrawnWhen`** on the Heroes list, so "fully drawn" means something to the system and the startup measure.
3. **`OfficialBitmaps`** (`OfficialArt.kt`): one load per image however many parts ask, off the composition. It decodes at the
   file's own size because slices and tiling are in source pixels, whatever size the art grows to.
4. **`slatePlate`** is a modifier node, so plates in lists add nothing to composition.
5. **`TableUi`** builds `occupancy`, `pieces`, `spaceOptions` and `pieceOptions` once per table (the board's nodes asked per space).
6. **Map paintings** come from Coil's memory cache on the first composition, and New game and New board decode the chosen map
   ahead of time, so the table isn't composed twice (vector map and drawn pieces, then the painted board). A painting not yet
   decoded still shows the vector map, as ADR-053 says; Coil's cache holds it, so nothing new stays in memory.
7. **EmojiCompat isn't initialised.** The app's words have no emoji; it cost a font lookup and a relayout of every text.
   A very new emoji in a player's name on an old phone may now show as a box.
8. **The catalog parse starts in `MainActivity.onCreate`**, not when the first frame has subscribed.
9. **Web board:** which spaces are in view is derived state, in the phone's reading order (map units, so a pan doesn't
   reorder the hidden buttons); the table's NOW tag reads the camera in a composable of its own.

**Measured.** Startup on the `goa_s25a` emulator (x86_64, software GPU, median of 10, other builds running: compare one
column, not with a phone). The "libraries only" column is 0.12.0's state after the phone's maintenance:

| Cold start | no compiled code | libraries only | + the app's profile |
|---|---|---|---|
| Time to first display | 1841 ms | 1580 ms | 1448 ms |
| Time to the hero list | 2809 ms | 2414 ms | 2176 ms |
| Main thread CPU | 1105 ms | 782 ms | 602 ms |
| JIT CPU (methods compiled) | 243 ms (110) | 71 ms (37) | 28 ms (12) |

| Other | before | after | how |
|---|---|---|---|
| Coil requests for 40 plates | 200 | 5 | Robolectric; `OfficialBitmapsTest` holds it |
| Entering a screen of 40 plates, art cached | 18.4 ms | 13.3 ms | Robolectric, JIT warmed |
| The board's nodes, one pass over 210 spaces | 0.41 ms | 0.013 ms | JVM, real game, 41 options |
| Map recomposition on a selection / a pan step | 2.72 / 2.43 ms | 2.50 / 2.11 ms | Robolectric |
| Text measures in a cold start | 78 | 40 | emulator traces, without EmojiCompat |
| First frame to the hero list | 1096 ms | 1032 ms | emulator, noisy; 1300 to 1047 ms with no compiled code |
| Web: script per pan step | 56.4 ms | 14.3 ms | `web/e2e/scripts/pan-cost.mjs`, Chromium at 4x CPU slowdown |
| Web: the same with a hero selected | 50.3 ms | 24.5 ms | same; layout per step 5.0 to 0.8 ms |

**Not measured:** frame timing while scrolling or panning on Android. `device_open` refuses the emulator on this machine
(ffmpeg with libx264 isn't on the T3 server's path), so nothing UI-driven was timed there; the emulator's software GPU would
say little anyway (shader compiles alone took 450 ms of a first frame). No number here comes from the S25 Ultra or an iPhone.

**Left as they are, on purpose:** the running timer recomposes at each 100 ms tick (2.5 ms per tick on the JVM: well under a
frame, and splitting its state is a refactor nobody would notice); `BevelText`'s two Texts (composed once, not per frame);
the painted map's clip path while panning (a GPU cost the emulator can't measure); the AI's threads' priority (changing it
would change how much it searches in its think time); web first load (R3 in ADR-043 already took it as far as Kotlin/JS goes).

**Consequences:** One more module; about 7 MB of profile text in the repo, regenerated per release. `:app:assembleRelease` is
unchanged for the release key. Gradle's own pull of the benchmark's traces fails on Windows here (the path is too long); the
results JSON still arrives. The draft board's screenshot flake (a few hundred pixels in a 30 px team gear, largest colour
difference 30) is more frequent: that screen asks for one image at five sizes and Coil's memory cache serves whichever decoded
first, so a capture depends on load order; with the crowd of plate requests gone the order shifted. `main` passed 3 of 3 runs of
the module alone, this branch failed 4 of 4, with a different set of `board*` tests. The screenshot tests' image loader
(`BundledAssetImages`) now has no memory cache, which removes that race from every module.

## ADR-058 — Frames the print has too few pixels for are redrawn (2026-11-02)
**Context:** Owner, with screenshots of the banner's medallion and a title plate's gear: "improving the quality of assets either through higher quality scrapes or if needed recreation... not all the assets just those of very low resolution". The cards, portraits and boards are good. An audit against what each part is drawn at on a 1080 and a 1440 wide phone found the real sizes: the banner is 827 x 45 in the PDF (object 8861, on every page) with a medallion of about 60 x 45, so our 6x page render gained nothing and a phone scales it nearly 4x; the title plate's gear is 40 px, JPEG artefacts included; the text boxes are 234 to 350 px wide; the brackets 30 px. The nine-slice also squashed the gear to about 25 x 30 dp. Counters and action icons (66 to 80 px, drawn at 26 to 28 dp) hold up and stay. The largest layers in the PDF are 1.3x at best; web searches found no sharper official file; the scans of the cards hold a tier numeral in the gear and text on the plate and tabs.

**Decision:**
1. The banner, title plate, five text boxes and four plate brackets are redrawn by `design/look/render_parts.py`: signed distance fields and height maps lit like metal, from the printed geometry, colours and motifs, supersampled 3x. Deterministic, needs numpy and Pillow. Masters are committed in `design/look/parts/` and come through the import like every other asset (`LookAssets.REDRAWN`), each recorded in `official/SOURCES.md` as redrawn, with the page it is drawn after. This narrows the asset policy's "don't redraw official art" for frames only: never a card, a portrait, a symbol or a board, and never anything carrying game data.
2. A master is its part's size at 4x, not as large as possible: a bilinear draw aliases thin rims when it shrinks a bitmap much past 2x, and these bitmaps are all in memory while on screen.
3. The title plate's slices (52, 31, 132, 31) scale alike at its minimum height, so the gear is round; its right inset grows from 25 to 30 dp on the large plate and 18 to 22 on a tile, which the gear now really fills. All five boxes share one geometry, so the per-colour slice tables go.
4. The dashboard frame (821 x 416, 1.3x to 1.75x on a phone) and the cover's silhouette (830 wide, as wide as a phone) are illustrations, not suited to this method. They are upscaled from the PDF's own objects with Real-ESRGAN (x4plus: the anime model drew hard outlines the print doesn't have), to 1600 wide, with the same masters and record. The Turn slots are placed by fractions of the frame, so its size doesn't move them. The tool is a one-off on this PC (`design/README.md` has the command), not a build dependency.

**Consequences:** The whole app's top bar and plates change, so every screenshot baseline is re-recorded once. The art is ours in execution but still derives from Wolff Designa's design: ADR-034's permission note covers it as before. A new printing's frames need a look by eye, as the renderer doesn't read the PDF. Decoded memory while on screen: the banner 1.8 MB (was 1 MB), the dashboard frame 5.2 MB (was 1.4 MB), only while a hero sheet is open.

## ADR-059 — A donate link to the maker's Ko-fi (2026-11-03)
**Context:** Owner: "include an update to the app and web app with my donate link https://ko-fi.com/quintonde". The app is
free, has no ads and is shared with fans of the game; it bundles Wolff Designa's cards and art for non-commercial play
(ADR-034), and the online games run on the owner's own server (ADR-056).

**Decision:** One row, "Support the app", on About (under "A free fan companion") and in Settings beside About, on Android
and the web. It opens `https://ko-fi.com/quintonde` outside the app (Android: the browser through `LocalUriHandler`; web: a
new tab, `rel="noopener"`, through `ListRow(href = …)`). Nothing is locked behind it, nothing asks twice, nothing is counted.

**Consequences:** The app stays free and unchanged for anyone who doesn't give. Taking money near Wolff Designa's assets
leans on "non-commercial": the row is worded as a coffee for the maker, never as payment for the game's content, and
ADR-034's permission note stands. The About and Settings screenshot baselines are re-recorded.

## ADR-060 — Strength 10 averages three seed nets, also in its one-ply looks (v0.14, 2026-11-04)
**Status:** accepted (stream A of the v0.14 AI round; the integrator re-measures on the test family).
**Context:** The owner wants a stronger strength 10 with every hero in 3v3 and bigger. v0.10 read that a search which
averages harder finds what the evaluation overrates (double the samples lost 42.2%), so the gain was looked for in what
judges a position. Three remedies against that overrating were tried, and the hero knowledge of the net was tried in
more of the search (its one-ply looks inside playouts). The work measure counts engine answers only, so every variant's
cost per answer was timed as well.
**Decision:** Strength 10 scores the end of every playout, and the one-ply looks inside its playouts, with the mean of
three nets: v0.10's (`b1s3`) and its two seed siblings from the same training run (`b1s2`, `b1`), the features extracted
once (`LearnedNet.ENSEMBLE`, `NetEvaluator(data, nets)`, `LearnedWeights2.kt`, `LearnedWeights3.kt`). Everything else is
unchanged: the search, the static policy and opponent model on the hand evaluation, strengths 1–9 and the coach. v0.10's
net alone stays playable as `net=v10`. The trainer gains auxiliary heads (`AI_AUX`), the harness ensembles
(`net=avg(…)`, `lcb<k>(…)`, `min(…)`), a separate evaluator for the one-ply looks (`inner=`,
`LevelProfile.innerEvaluator`, tests only), the seeds' spread (`AI_SPREAD`) and the time per answer at the same work
(`CostTest`).
**Evidence (3v3, tune family, mirrored, AI.md "The evaluation the search exploits less"):** the cost per engine answer
at the same work: ×1.04 for three nets at the playout ends, ×1.97 with them in the one-ply looks too. Strength 7 screens
against `b1s3`: the mean of three 58.5% (51.9–64.7%, 224 games). Strength 10 at the phone's work against v0.10's 10: the
mean at the playout ends 46–18 at the same work (71.9%, 59.9–81.4%, the test decided after 64 games), then 75–53 on the
next 64 line-ups at the time-fair work (58.6%, 49.9–66.8%): 121–71 together, 63.0% (56.0–69.5%), heroes lost 1.58 a game
against 1.90. The mean in the one-ply looks too, against the mean at the ends: 214–170 at the same work (55.7%,
50.7–60.6%, 384) and 184–136 at the same wall clock, with half the work (57.5%, 52.0–62.8%, 320), heroes lost 1.77
against 1.92. v0.10's net alone in the one-ply looks against v0.10's 10, same work: 56.6% (50.8–62.2%, 288).
**Alternatives:** The mean less one standard deviation of the seeds (pessimism where they disagree): 55.7% (50.7–60.6%,
384 games) at strength 7, not better than the plain mean's 58.5%. Another seed in the one-ply looks than at the playout
ends (a double estimator): 57.1% at strength 7 with one-ply playouts, but more heroes lost (1.72 against 1.61) and ×1.42
the time. Auxiliary heads (kills this round, the next push, the final Life margin): a better typical seed (52.2% against
`b1s3` where the plain seeds made 45.5%) and fewer heroes lost, but their three-seed mean was exactly even with the
plain one (50.0%, 384), so averaging already takes what they add.
**Consequences:** Strength 10's answers change (`GameParityTest` re-pinned; JVM and Node agree); strengths 1–9 and
v0.10's net through `net=v10` give the same answers as before (fingerprints). An engine answer costs about twice as
much: under the 2 s cap the slowest card plays search about half as much (what the time-fair run measured), and the
speed measure is now version 2, its phone-factor divisor about 20 800 instead of 41 000; the source grows by 418 KB and
the web engine worker by 334 KB (239 KB gzipped, measured on `:web:app:site`). Not measured on the test family, on a
phone or by a human: whether the owner's kill-hunting play still beats it is open. A future retrain trains three seeds,
not one, and may use the auxiliary heads.

## ADR-061 — Team play: joint card plays, two-turn team kills and mixed card plays, measured (v0.14 stream B, 2026-11-04)
**Status:** accepted.
**Context:** The owner beats strength 10 by hero kills and pushes in 3v3 and bigger, and asked for "coordination between
players ... assuming everyone is playing for optimal results (game theory) and thus a free kill could be missed even if
two characters together could secure it". Each AI seat searched its own card with teammates playing their static card in
the playouts; kills set up over two turns were not planned (AI.md "Known weaknesses"); STRATEGY §4.2's regret matching
was never built. AI teammates may plan aloud before the reveal (p.4; STRATEGY §0 point 5).
**Decision:** Build all three as `LevelProfile` knobs and keep only what measures better at the phone's work. None did,
so no strength turns any on and every strength answers as before.
1. Joint team card play (`joint=N`): the own card times the best N cards of each AI teammate still to play this turn,
   played out together on every sample, sharing the same work budget; we play our part of the best plan. Recomputed by
   each seat, nothing stored.
2. Team kills across the horizon (`TeamKills`, `kill=1|2`): when a card-play playout ends its turn and either team can
   kill an enemy hero on the next turn with more attackers in reach than the target will hold cards (printed values
   only, nothing named), the playout runs on through that turn with the attackers playing their kill cards.
3. Mixed card plays by regret matching (`rm=x`): a restricted Nash response over our cards and the enemy cards the
   samples played, the enemy best-responding with weight x; we draw from the mix instead of the softmax.
4. Tests only: the oracle exploiter (`oracle/<variant>`), which predicts the enemy's card plays by running a copy of
   the enemy's own player on the real game, and `AI_KILLS=1`, which counts the team kills open and taken.
**Evidence (3v3, tune line-ups, mirrored, `work=15500` on both sides; AI.md "Team play, two-turn kills and mixing"):**
joint play 49.5% (42.5–56.5%, 192 games, undecided); the kill extension 46.0% (38.8–53.4%, 176, SPRT H0) for 17% more
work per card play; regret matching 49.5% (42.5–56.5%, 192), losing 1.56 heroes a game against 1.79. The oracle, which
knows strength 10's card plays before the reveal 88.9% of the time, beat it 60.9% (54.8–66.7%, 256 games); against
regret matching it named 85.0% and won 55.5% (49.3–61.4%, 256), a difference of 5.5 points (−2.7 to +13.7) from the
mirrored pairs: not clearly less exploitable, so regret matching is dropped too. Strength 10 takes 10–15% of the
two-hero kills a crude count sees open, about a third of the one-hero ones; the kill extension took 17.3% against 15.1%
in the same games and still did not win more.
**Alternatives:** A nested joint search inside every extended playout (several times the playout's cost); a tree over
the team's choices (ISMCTS); `kill=2`, `jointThreat`, other mixing weights: built or one word away, not played for lack
of compute.
**Consequences:** Strength 10 is unchanged (`FingerprintTest`: strength 10 in two 3v3 games, 9 in one, 7 in two 2v2
games, hashes equal at e69a3c54 and at this branch). Strength 10 is measurably exploitable by a player who reads its
card plays (about +75 Elo for perfect reading); mixing that keeps its strength is the open lever, and the knobs, the
oracle and the kill counter stay in the code to try the next variants (`rm=1`, `kill=2`, `jointThreat`) as one-word
changes. The owner's concern is answered with numbers but not fixed: most two-hero kill chances are still not taken, and
the attempts this round made did not turn them into wins. Nothing here ran on a device or an emulator; all of it is JVM
tournaments.

---

## ADR-062 — Strength 10 knows the cards in the enemies' hands; a learned guess of the card played (2026-11-03)
**Context:** Owner, for the v0.14 AI round: "At the hardest difficulty I would also expect the AI to know the values of
the cards in the enemy hand, of course not which they have face down and ready to play but it is general knowledge."
Until now no strength read anything hidden (ADR-035 point 3). The determinizer dealt enemy hands from every upgrade
history consistent with public facts; strengths 9–10 also remember the cards shown since an enemy's last level up. What
stayed hidden was mostly which of two Tier II/III cards an enemy kept at a level up: the designer rules that the kept
card and the tucked item are not public, only the item's icon (BGG 3590819). Separately, the opponent model that guesses
an enemy's unrevealed card is a softmax of the hero's static card scores, the same for every hero.

**Decision:**
1. **This departs from the designer's ruling on purpose, at the owner's request, at strength 10 only.** A
   `LevelProfile.knowHands` switch, on at strength 10 alone: its determinized copies keep each enemy's real
   hand-plus-played pool, and so the upgrade history it pins down (items follow, except which Tier II card was tucked
   under a Tier III, which no hand tells). Which card of the pool was played facedown is still dealt again from the pool
   by the opponent model until the reveal; facedown cards and facedown tokens stay hidden, as do Gydion's spellbook and
   other places that are not the hand. Strengths 1–9 and the coach keep the rules as before (`NoPeekingTest` proves the
   three cases; `FingerprintTest` hashes for strengths 7 and 9 and for strength 10 without the switch equal the base
   commit's). The words for strength 10 in the app and the web say so.
2. **A learned guess of the card played, per hero** (Rebstock et al. 2019, policy-based inference in Skat):
   `CardPlayModel`, a conditional logit over the hand with shared weights on 40 numbers of each card in the state (its
   printed numbers, today's static score, what it reaches, the hero's danger, the turn) plus per-hero weights and a
   per-card bias and turn slope, data keyed by id, pure Kotlin, its weights as source (`CardPlayWeights`). A hero or card
   the tables do not know adds nothing. It was gated offline first and then measured in play; it is **not kept**: it
   lives in the test sources behind a tests-only hook (`LevelProfile.playModel`, variant `cards=learned`).

**Measured** (3v3, tune line-ups, mirrored, the same work on both sides, `s10+work=15500`; core/game/ai/AI.md "v0.14:
hand knowledge and card inference"):
- What knowing hands removes: over 152 202 looks at enemy heroes in 400 stored 3v3 games, strength 9–10's memory left
  1.20 consistent upgrade histories on average and the hand pool unknown in 14.6% of looks (29.8% at level 2); knowing
  hands leaves one history (the hand is always right).
- Strength 10 knowing hands against not: 197–187, 51.3% (95% 46.3–56.3%; pairs 46.8–55.8%), undecided after 384 games;
  heroes lost a game 1.71 against 1.94, games won on Life counters 78 against 46. Even on wins; it kills more and is
  killed less. Kept as the owner's request, measuring no worse.
- The learned card guess, offline (43 102 held-out plays of strength 7–8 searchers): log-loss 1.119 and top-1 44.6%
  against today's model 1.272 / 41.0% (refitted 1.199; uniform 1.214), better for all 32 heroes. In play: strength 7
  47.8% (41.3–54.3%, the test decided H0 after 224 games); strength 10, both knowing hands, 302–290 over 592 games,
  51.0% (47.0–55.0%). Dropped.

**Consequences:** Against strength 10 a player's hand is open; the facedown card is not. The coach and strengths 1–9 still
read nothing hidden, and `NoPeekingTest` says exactly which strength may read what. Strength 10's answers change from
the first level up on (round 1's hands are already known by elimination, so `GameParityTest` did not move); the
integrator re-pins whatever the merge changes. Today's opponent model guesses worse than uniform and a far better guess
bought nothing in play, so the next gains are not in the guess of the enemy's card. Built and not measured: the learned
model as our own playout policy; training it on strength-10 games.

## ADR-063 — A per-hero bench, per-hero scales tuned on wins, learned exploiters (2026-11-04)
**Context:** v0.14 AI round, stream D. Owner: a stronger computer with every hero at strength 10, in 3v3 and bigger, where
the owner wins by hero kills and lane pushes. The stored games say hero win rates differ reliably (Trinkets and NebKher
about 39%, Brogan 59%) while per-hero uplift scorecards sit at noise level, and the only opponent built to punish the AI
(`Hunt`) was made by hand.

**Decision:**
1. A per-hero bench in test sources (`HeroBenchTest`, `HeroRating`, `Teams.seating`): mirrored pairs with every hero seated
   equally often, or a chosen hero in every line-up, and a logistic rating fit over the seats (hero strength θ and each
   side's per-hero gain, with team-mates, enemies, side and coin held apart; contrasts with intervals). The round's
   baseline is s7 over s5 on the tune family (`D:\.goa-qa\v14\d\bench-baseline.txt`): s10 at the phone's work would
   have taken about 90 hours.
2. Two generic fields of `EvalKnobs`: `heroScales` (per hero id, multipliers of the terms that concern that hero, applied
   where the evaluation scores it, either team) and `termsByTeam` (the same for one team's heroes, through `Hunt.ownTerms`).
   Data only, nothing names a hero, a hero not in a table is not multiplied at all. No strength sets either, so
   every strength answers as before.
3. NTBEA (Lucas, Liu and Perez-Liebana 2018) in test sources as the tuner, on win rates of games seating the tuned hero
   (screened at s7, held-out line-ups, SPRT 0.55). Seven heroes were tuned (Trinkets, NebKher, Tigerclaw, Swift, Gydion,
   then Whisper and Razzle from the bench); no row held on fresh line-ups (35.9% to 52.2%), so **no per-hero table ships**.
4. Learned exploiters: the same NTBEA over a strength-10 side's knobs (the `Hunt` taste, focus fire, exposure and Life
   scales, its own heroes' presence and opportunity, temperature, kill tempo, net or hand leaves) against
   `s10+work=15500` at the same work, 240 games. The variants averaged 0.392. Three are kept as a named suite in test
   sources (`HeroBenchTest.EXPLOITERS`, `@life`, `@hunter`, `@bold` in any tournament string): 55.2%, 46.9% and 50.0%
   over 96 fresh games each, their 528 games and the 192 below stored as `GameRecord`s under `D:\.goa-qa\v14\d\`
   for a later net. `@life` (Life counters × 2 in the hand parts) was then tried as strength 10 itself: 51.6% over
   192 more games, SPRT H0; not kept.

**Consequences:** Strength 1–10 and the coach answer exactly as before (`GameParityTest`'s pinned strength 8 and 10
games unchanged on the JVM and Node; no profile carries a table or a team scale). The bench gives the integrator one
command per player for the final hero ratings. Per-hero knowledge stays with the net's per-hero table (ADR-049):
hand-tuned multipliers did not measure. Strength 10 at the phone's work held against every taste the search found; the
suite is data and a yardstick for later rounds, not a stand-in for the owner.

## ADR-064 — v0.14 together: strength 10 with three nets and known hands (2026-11-04)
**Context:** The owner asked to execute the round's plan (a stronger computer with every hero, ADR-060 to 063), with
three requirements: AI teammates should coordinate so a kill two heroes could make is not missed, the hardest
strength should know the cards in the enemies' hands but not the one played facedown, and nothing should run on
emulators. Four streams ran in parallel worktrees; this records what they make together.
**Decision:**
- Strength 10 ships the mean of three seed nets, at playout ends and in the one-ply looks (ADR-060), and knows the
  enemies' hands (ADR-062). Strengths 1–9 and the coach answer as before.
- Team play (joint card plays, the team kill extension, regret matching; ADR-061) and the per-hero scales (ADR-063)
  stay as switches that are off: none beat strength 10. Two more joint variants measured during integration, with
  each teammate's threat card (53.6%, 48.6–58.6%, 384 games) and with the kill extension too (50.0%, 256), are off.
- The harness scores mirrored games by pairs (the pentanomial interval and SPRT, `Tournament.Sprt.verdict(score)`):
  on the v0.10 logs it needs 17–21% fewer games for the same precision.
**Measured** on the test family against the 0.13.0 strength 10 (`s10+net=v10+hands=false`), at the same time (the
new 10 at half the work: it costs 1.97× per answer): 3v3 62.5% (54.4–70.0%, SPRT H1 after 144 games), at the same work
60.7% (H1 after 112); 2v2 56.3% (49.2–63.1%, 192); 4v4 57.3% (50.2–64.1%, 192) with 2.14 heroes lost a game against
2.52. Against stream D's exploiters 39.6%, 29.2% and 37.5% for them (they made 55.2%, 46.9% and 50.0% against the old
10), against v0.10's kill-hunter 24.0% for it; the oracle, which names the new 10's card 88.9% of the time, 41.7%
(32.3–51.7%, 96) where it made 60.9% against the old, though it takes more heroes than it loses (1.92 against 1.40). Card plays at 3v3 take 256 / 477 / 1 507 ms (mean /
p95 / max) on the desktop with the 2 s cap and three threads, about twice v0.10's. AI.md "v0.14 together".
**Consequences:** The coordination the owner asked for is built and measured, and does not win more games yet: by a
crude count strength 10 takes 10–18% of the two-hero kills it has, with or without the joint plan. At a 3–4× phone a
3v3 card play waits about 1 s on average where it waited about 0.5 s; 4v4's slowest fifth reach the 2 s cap. The web
worker grows by 334 KB (239 KB gzipped). Not measured: 10 over 9, the per-hero bench at strength 10, a phone's speed,
a human game. Nothing here ran on an emulator or a device.

## ADR-065 — The game log reads newest first, and a fading feed shows what just happened (2026-11-03)
**Context:** Owner: "Update the in game log so it shows the latest moves first. Lets also make it more clear what actions
have been performed last. A fading history in a notification style". The log sheet listed every event oldest first,
newest at the bottom; the panel's resolution flow (ADR-046) tells what happened since the person last chose, but leaves
the actions and moves to the board, and with the panel hidden only its one-line peek remains.

**Decision:** The log sheet orders by turn, the latest first, and each turn's events newest first under its heading; a
run of headings ("Round 2 begins.", "Turn 1 of round 2.") stays together, in its own order (`newestFirst`, `core:play`).
A review's marker still finds its line by its log index. Over the map, under the round at a glance and beside the map
buttons, a **feed** shows each new log line as a notice (`EventFeed`, Android and web): the actions and moves too, not
the headings, the reveal or the cards played facedown (`LogLine.notice`). The newest is on top; at most 3 at once, each
older one dimmer, gone after 6 s; a line not to miss (`important`, `LogLine.strong`) is semibold with a bronze edge and
stays 9 s (`FeedPacing`, shared). It shows only what happens while it is on screen: a resumed game starts empty and a
take back clears it. It takes no taps and screen readers skip it; the existing announcement speaks.

**Consequences:** The feed and the resolution flow overlap while the panel is open; the feed is brief and on the map,
the flow is the full account. `logLines` takes the game's hero ids, for which defeats are strong. The puzzle log reads
newest first too (the same `EventLog`); the puzzles get no feed. Screenshot baselines of the log sheet are re-recorded; the table's are unchanged (the feed
starts empty).

## ADR-066 — A UI/UX hill climb with two judges; generated art for the app's own decoration (2026-11-07)
**Context:** Owner: "Set up a hill climb with the goal of improving this apps UI and UX. Use both opus 5.5 high & 6.1 sol
high as judges. Climb until both give 9/10 scores for all aspects of the ui & ux." They also opened image generation
(gpt-image) for recreating assets in the game's style. Round 0 scored 7.4 (gpt-6.1-sol) and 7.0 (Claude Opus).

**Decision:** `tools/ui-hillclimb/`: a corpus of about 70 Roborazzi screens in flow order with captions, one judge brief
with 12 aspects, and two blind judges (gpt-6.1-sol, reasoning high, on Azure AI Foundry; Claude Opus 5.5, effort high, as an
agent reading the same images). Work packages run in parallel worktrees (builds queue on one lock, ADR-038); a package is
kept only when both judges prefer it side by side with left and right shuffled, and its regressions are fixed before the
merge. Stop when both score every aspect 9 or more. Generated painted art (`hc.py imagegen`) is allowed for the app's
own decoration only (the Play hub's scenes), recorded with model and prompt in `third_party/ASSETS.md`; never for
anything that carries game data (cards, portraits, symbols, boards), which stays official (ADR-034, ADR-053, ADR-058).

**Consequences:** The key lives outside the repo (`~/.config/goa-hillclimb/azure_key`). Screens are judged from
Robolectric renders, so the table's motion, haptics and device performance are outside the score. Web (`web/`) did not
follow in round 1.

## ADR-067 — Five tabs with More, two glyphs a top bar, a painted Play hub (2026-11-07)
**Context:** Both judges (ADR-066): Rules, Group sync and Settings hid behind unlabelled glyphs, top bars carried up to four
of them, and the Play tab buried Play vs computer and Puzzles under Board.

**Decision:** The bottom bar is Heroes, Play, Timer, Players, More. More lists Draft, Rules, Group sync, Backup,
Settings and About as labelled rows. The Draft keeps a back stack of its own without an item (More is lit; back on its
root returns to its opener), so Draft → Set up match → Timer and the match log's "open draft" are unchanged; Timer start
offers "Draft heroes first". Top bars show at most two glyphs, each labelled (TalkBack and a long-press tooltip), the rest
in a labelled overflow (`BarActions`). The banner medallion stays as toned ornament (ADR-058). The Play tab opens on
Resume, then plates with painted scenes: Play vs computer, Puzzles, Board sandbox, Online, Card trivia
(`PlayHomeViewModel`); Board sandbox lists saved boards only. Supersedes ADR-055's two-card Play home.

**Consequences:** Draft takes one more tap from the bar. The web app keeps the old tabs until it follows.

## ADR-068 — The light theme is the rulebook's page (2026-11-07)
**Context:** ADR-053 kept plates dark in both themes, so the light theme only changed the canvas; both judges called it
broken.

**Decision:** Plates follow the theme: slate when dark, white paper with a steel edge and ink text when light
(`GoaTheme.colors.plate`). `GoaDarkTheme` keeps the running timer, what floats over the painted map and a card's own
frame dark in both. Plates come as Primary, Secondary and Well; a plate inside a plate draws as a well. One selection
look everywhere (`SelectablePlate`, `GoaPlate(selected =)`: bronze edge, bronze wash, bronze radio), one section head
(`SectionHeader`, copper Cinzel with a hairline; `SubHeader` inside a plate), one figure style for ratings and scores
(`GoaTextStyles.score`, Inter tabular). The title plate's gear is drawn as vectors at a fixed size, text padded clear.
A disabled metal button is a flat, unlit slate. Supersedes ADR-053's "plates are dark in both themes".

**Consequences:** `ContrastTest` checks text on the plate, the well and the selected tint in both themes. The web
keeps dark plates and the old title-plate border image until it follows.

## ADR-069 — Choose, then commit: a card tap never answers (2026-11-07)
**Context:** A tap on a card in the table's panel opened it, and a second tap on the same card committed a discard or
a defence; both judges flagged an accidental commit.

**Decision:** A tap on a card chooses it (lifted, bronze edge, a tick; `TableUi.selected`) or, when chosen, opens it to
read. Only a bronze button that names the move answers ("Defend with …", "Discard …"), in the panel and in the viewer.
The defence choice shows its outcome from the engine's numbers only ("Defense 3 = card 2 + minion 1 against Attack 6");
a card decided by its text shows that text verbatim. The game log keeps turns newest first (ADR-065) but each turn's
events in play order, one plate per turn with portrait, team mark and an icon; bookkeeping folds under Details. The HUD
labels its counters, the turn track shows portrait, initiative, name and the card played.

**Consequences:** Playing a card is still two taps. Revises ADR-065's order within a turn. The web keeps the old
order and titles until it follows.

## ADR-070 — The draft speaks in team colours; player crests are team-neutral (2026-11-07)
**Context:** The draft mixed "Team A/B" with red and blue; player crests were tinted red, blue, teal or purple, so a red
crest sat on the Blue team.

**Decision:** Once the Tie Breaker coin is flipped the draft says only colours with team marks ("Red picks 2 · Step 4 of
8"); "A" and "B" stay in the method editor, mapped once ("A is the team the Tie Breaker coin shows"). Player crests are
one bronze glyph in a steel ring everywhere; red and blue mean teams. `Player.color` stays in the model and in sync
(older phones and the web still read it), but the phone neither draws nor asks for it; no `SyncDocument.VERSION` bump.

**Consequences:** A player's identity is the crest's shape plus the name.

## ADR-071 — Section navigation on long pages; card scans at most 1.6× their pixels (2026-11-07)
**Decision:** The hero page has sticky Overview · Deck · FAQ anchors and the deck a row of colour jump chips; a long
rules topic has a sticky row of section chips labelled only by the rulebook's own headings, "Diagrams", or a boxed
passage's own first words, never a paraphrase (a test checks every label against its passage). The card viewer never
draws a scan larger than 1.6 times its own pixels, with "Read the card as text" as a full-width button beneath.

**Consequences:** A sharper source exists (Stats-of-Atlantis, 775×1071 against our 546×768); using it means raising the
import's 768 px cap and re-running `import-catalog`.

## ADR-072 — Decide first: whose decision, outcomes on the button, look before you pick (2026-11-07)
**Context:** Round 2 of the UI hill climb (ADR-066). Both judges: in the game and puzzle panels the choices fell below the
fold, the header named one hero while the footer showed another's hand, defence options weren't comparable, and in the
draft a tap on a pool tile could start a pick while one meant to look.

**Decision:** At 100 % on a 411 dp phone every choice and the commit button show without scrolling. The panel strip names
the deciding seat with portrait and team mark ("Wasp decides · Space"); only that seat's hand shows, hidden while the
computer decides. A card-asked action question has no prompt plate. Every defence option states its engine verdict
("Defeated", "Defends", "Blocks it", "Its text decides") and the commit label carries it. Choosable cards carry a 14 sp
name and catalog numbers, with Read card beside the commit button. A puzzle's setup moves to a Setup sheet, verbatim and
never truncated. Steel controls follow the theme. In the draft a pool tile's tap opens the hero sheet; its pinned Pick or
Ban commits (the confirm dialog is gone; still two taps). Recording a result: winner radio cards and a pinned bronze Save,
off until valid with the reason under it. Extends ADR-068 and ADR-069.

**Consequences:** The shared defence labels in `core:play` read "Defends"/"Defeated", so the web's text changes too.

## ADR-073 — One frame, one choice look (2026-11-07)
**Decision:** A section is one steel plate with brackets; rows inside it have no ground or border of their own (a hairline
`PlateRowDivider` between them), and a selected row inside a plate is full width with a bronze wash, a 3 dp bronze bar at
its leading edge and its radio. Every selection (chip, segment, plate, tab, tile) is bronze edge, bronze wash and a check
or radio. A disabled button is a filled unlit slab with its reason under it (`DisabledReason`), never an outline that
reads as a text field; a disabled banner icon is white at 40 % with a dark halo. Overlines are at least 13 sp. One hero stat
readout (`HeroStatBlock`). The hero page's Overview, Deck and FAQ are real tabs.

## ADR-074 — Crest shields, podiums, and the table's own strip and dashboard (2026-11-07)
**Decision:** Player crests are filled heraldic shields (bronze in steel or steel in bronze, alternating; still team-neutral,
ADR-070), generated from the line masters by `design/tools/crest_shields.py`; online accounts show a steel shield with an
initial. Leaderboards stand their top three on a `Podium` (tied places on equal steps; rows from font scale 1.3) and end
short lists in `BattlefieldFoot`; "Provisional" is said once when it applies to all. The turn track has its own opaque
strip under the HUD; card names take two lines before shrinking. Look-alike minions in a question are numbered on the map
and in the list. The hero dashboard is redrawn as vectors after p.16 (ADR-058): steel frame, title plate, parchment Turn
tabs, Level and Coins as chips; the upscaled frame image stays for the web. The map's NOW tag is bronze.

## ADR-075 — Compact bars, and card scans at their own size (2026-11-07)
**Decision:** Bars narrower than 380 dp or at text scale 1.5× and above end in the banner's plain rounded end without the
medallion (`bannerCompact`); regular bars keep it (refines ADR-058, ADR-067). Card scans are bundled at the pinned
dmrediger/goa2 size, 729×1026, instead of 546×768; the viewer's cap (ADR-071) follows. **Corrects ADR-071:** the
Stats-of-Atlantis images are frameless card art, not scans, so they cannot replace ours.

**Consequences:** Card assets grow from about 33 MB to 61 MB; a release APK from about 43 MB to about 71 MB, under the
~100 MB ceiling in ARCHITECTURE.md.

## ADR-076 — Map first, numbers on the cards, pages as pills (2026-11-07)
**Context:** Round 3 of the UI hill climb (ADR-066). The game table's chrome took about 60 % of the height; "NOW" and
"who must answer" competed; card numbers were unreadable; "(p.7)" was on every control; Respawn sat under an ATTACK
plate; minions showed team by colour only.

**Decision:** The HUD and the turn strip are one plate of about 136 dp: four equal cells, each with portrait,
initiative, name and the card played (card names take two lines, never cut). While another hero must answer, the strip
says RESOLVING and DEFENDS or ANSWERS, and the panel title names both ("Tigerclaw defends against Arien"). The hand is a
tab pinned at the panel's foot, naming whose hand. Sideways, the turn order is a column beside the map and short screens
put the actions two to a row. Defence shows each card's total against the attack ("Def 2 vs 6"); nothing is
preselected, and when no card saves the hero "Don't defend · keep your cards" is the primary. Choosable cards carry a
number strip under the scan (initiative, the action's value, range, movement, with the game's item icons). Page
references are small bronze pills on actions and heads, never inline text. Decision plates are named by decision type.
Minions carry the gear or star. Game over is a stat grid with Rematch and Done pinned. Hero pickers are five columns,
all 32 on one screen. Refines ADR-069 and ADR-072.

## ADR-077 — The game's own controls, a dark reader, faces and paintings (2026-11-07)
**Decision:** Switches, segmented bars, chips and secondary buttons come from the design system (`GoaSwitch`,
`GoaSegmentedRow`, `selectableChipBorder`, `GoaOutlinedButton`); Material's segmented button stays only where a segment is
a team colour. Sideways-scrolling rows fade at their edge. The gear and the bracketed plate are for game states; routine
rows use the quiet plate; catalog tiles have no gear. Meaningful bronze on cream uses `bronzeInk`. In the dark theme the
rules reader is a dark parchment page; long topics have a Contents sheet; the level table sits behind "Compare all
levels". Catalog search splits into All, Cards and Heroes; tier chips filter; decks count "18 cards + Handicap". A player
is shown as their most-played hero (derived from the log, never stored; no two players in a list share a face; only at
40 dp and above on player-centred screens; the crest elsewhere). Leaderboards end in a hall of banners and group sync in
beacon towers (generated, decoration only); the timer keeps the battlefield. Group sync names its transport
(phone-to-phone is the normal way) and arms hosting as "Sync automatically when ready".

## ADR-078 — One next step at the table: timer start, draft, trivia, game night (2026-11-07)
**Decision:** Timer start is one plate with one Start button; the preset is a row that opens the presets, its phases a
labelled grid with tonight's change tagged. The running timer's bar keeps the coin chip and a menu of named tools. The
draft board shows the pool right after the pick banner, the rosters folded into one bar; swapping seats is an explicit
mode with Cancel; a finished draft has one primary action. "Team A/B" are "coin team" and "other team". Trivia asks
Practice or Challenge first and Start names the mode; the quiz header is pinned. The Play hub gains Game night (Draft →
Match setup → Timer); Draft stays in More. Refines ADR-067 and ADR-070.

## ADR-079 — The table layers, the map makes room, the defeat is shown (2026-11-07)
**Context:** Round 4 of the UI hill climb (ADR-066). The table's chrome still left a shallow map; the header didn't say
whether a decision was the person's or the computer's; map targets were small and the floating buttons sat on pieces;
the defend panel didn't say what not defending costs.

**Decision:** While a space is chosen the panel opens at a peek (owner, instruction, "12 spaces · tap a lit one",
Confirm); piece questions such as the Minion Battle open whole. The header is two lines in near-white with a team bar:
the owner ("You choose · Wasp", "Computer · Wasp acting", an online name) and the instruction; it is a live region. The
hero strip keeps the turn track's cells in every state; State is in the bar in both orientations. A question's spaces are
framed at about 48 dp when they fit, else numbered on the map with a matching list; framing keeps the options, the actor
and a hint's target fully in view and only nudges pieces clear of the docked Fit/Flip column. The sandbox shows one overlay
at a time with a docked key. When no card saves the hero, the engine plays "don't defend" out on a copy of the game and
the panel shows the result ("Defeated · Blue −1 (1 left) · Arien +2"); the button reads "Accept defeat · keep cards".
Confirm is one line ("Move here · 3"). Game options show the starting Waves and Lives. Refines ADR-072 and ADR-076.

## ADR-080 — One identity, one label per action, rules every screen inherits (2026-11-07)
**Decision:** A player is their crest everywhere, with their most-played hero as a small badge only at 40 dp and above
(derived from the log, nothing stored); round 3's hero-portrait faces are withdrawn (revises ADR-077). "Who is this
phone" is one shared `IdentitySelector`. An action keeps one label on every screen ("Open match setup", "Open in
sandbox"), and a blocked action states its reason beside it. Shared rules: chips at least 48 dp that wrap; sideways rows
start on the gutter and fade under a chevron in their own edge strip, six items or fewer wrap; secondary text 14 sp at
7:1; team words use `teamTextColor`; sliders and progress bars are bronze on steel (teal never means progress); one
bracketed section plate, no inner frames, the gear only on phase or outcome titles (revises ADR-077's quiet plate). The
hero stats are "Hero ratings · 1–8", not card values. The timer's sea and battlefield and the leaderboard and sync
paintings are repainted at full resolution (the silhouette replaces its Real-ESRGAN upscale).

**Consequences:** On a 384 dp phone (the S25 Ultra) the Heroes grid shows two columns at the 14 sp name floor.

## ADR-081 — Round 5: one command per state, lists for every map choice, rosters first (2026-11-08)
**Context:** Round 5 of the UI hill climb (ADR-066). sol, the stricter judge, kept flagging issues that earlier rounds had
only half fixed (the sync host's button four rounds running), so its own suggested fixes were implemented as described.

**Decision:** The sync host's button only shows a state the player can act on: disabled "Waiting for Cid · 60%", then
"Merge data from 2 phones"; auto-start is a separate switch. Every map choice can be answered from a list: a List chip,
lettered rows and the same letter on the map; an ambiguous tap asks "Which one?"; step counts are numerals on dark disks,
never confused with letters. Defend is a list of one-line rows with the summary said once and "Don't defend" as its own
row. The draft numbers its steps with counts ("4 · ◆ Red picks 2") and says whose turn it is; recording a result asks the
winner first, then shows one-line rosters. Done, past and empty states lose decoration, never legibility (muted text ≥4.5:1,
muted outline ≥3:1); a tag inside a frame is a tint, not an outline. One tab bar (`GoaTabRow`), one card-title face
(`CardTitle`), one icon per destination (`Destination`). Online Join is disabled until a valid code. Refines ADR-072 to ADR-080.

## ADR-082 — Test screenshots stay local; AI services through one client and a secrets folder (2026-11-08)
**Context:** The UI hill climb (ADR-066) re-recorded hundreds of Roborazzi PNGs every round; the history grew to ~21 GB
and GitHub refused the push, so 0.15.0 had to be squashed. The climb's Azure key sat in a one-off path, and each script
did its own HTTP and retries.

**Decision:** Test screenshots are git-ignored and untracked: Roborazzi baselines (`**/src/test/screenshots/`), its
outputs and compare images, Playwright results. Each checkout records its own baselines (`recordRoborazziDebug`,
from the last release on a fresh checkout) and verifies against them; the ship-check says so. Secrets live outside the
repo in `~/.config/goa-companion/secrets/` (`azure-ai.env`, template `tools/ai/azure-ai.env.example`), and `.gitignore`
refuses `secrets/`, `.secrets/` and `*.env`. All agent calls to Azure AI Foundry go through `tools/ai/azure_ai.py`: it
reads the secrets file, keeps a machine-wide rolling budget (gpt-6.1-sol 333,000 tokens per minute, gpt-image 4 images
per minute) in `~/.cache/goa-companion`, and on HTTP 429 waits a minute and retries. Claude Code wraps it in two
skills: `sol-review` (adapted from Theo Browne's tstack `council`/`sol-loop`, MIT) and `imagegen`. The hill-climb
harness uses the same client.

**Consequences:** A screenshot regression is caught on the machine that recorded the baselines, not across machines;
a fresh checkout (Megalithic after pulling this) records first. Pulling this commit deletes the tracked PNGs from other
checkouts' working trees. Old screenshots remain in history (0.15.0 and earlier).

## ADR-083 — The play table's top as small widgets, not one box (2026-11-08)
**Context:** The owner's S25 Ultra screenshot of Play against the computer: the top bar's labelled controls, the score
bar (LIVES / WAVES / TURN / TIE BREAKER over their counters) with the turn track's cells (portrait, initiative, hero
name, card name, DONE / NOW / NEXT bands) and the "Lit: pick one" key took ~45 % of the screen before the map, the
panel most of the rest. "Show, don't tell": no sub-text for every item.

**Decision:** What floats over the map is a few small plates, icons and numbers only, TalkBack hearing each in full.
The score is one 32 dp pill (Life counters with the team's mark, Wave counters, turn pips, the Tie Breaker coin);
the heroes are one plate of portrait chips with the initiative (before the reveal the level, coins and hand), the
turn's state shown by size, a bronze ring and glow (acts or answers now), a teal ring (next), dimming and a tick
(done); names and cards are a tap away (the card focus viewer), the hero a long press away. They sit at the top start,
side by side when they fit, the map's controls (40 dp glyphs, 48 dp touch) at the top end; the map key is behind an
info glyph on those controls; the top bar's controls are glyphs alone with tooltips. Sideways with the panel shown the
chips are an 88 dp column at the map's edge (was 148 dp) and the score floats over the map instead of heading the panel.
Three arrangements were recorded at 384 dp (dark, light, font scale 2): the two plates stacked at the top start
(kept); one full-width strip with both (as tall, wider, nothing gained); the score alone at the top with the chips as
a column at the end edge over the controls (the most map height, but it covers the board's end side and at large text
pushes Fit and Flip down into the panel).

**Consequences:** At 384 dp the overlay under the top bar drops from about 180 dp to about 90 dp. A player reads who
acts from the ring and glow, not a word; hero and card names need a tap. The game review keeps the labelled
`TableHud` and turn track cells. Refines ADR-041's turn track and the hill climb's score bar (UI hill climb, round 4).

## ADR-084 — Show, don't tell on the play table's decision panel (2026-11-08)
**Context:** The owner, on an S25 Ultra: the play-against-the-computer panel was "way too bloated". A tied initiative
stacked three headers ("You choose · Ursafar", a TIED INITIATIVE plate, a "Who acts first?" box), an echo line
("Chosen: Ursafar"), a List button, a "Choose · Ursafar" button, chips saying the same, and a rules paragraph with
p.7. Every action chip carried a rule line and a page pill; board questions a "12 spaces · tap a lit one" hint.

**Decision:** The question is said once, in a one-line head (portrait + the shortest form of the engine's prompt;
someone else's question as "Computer · choosing an action"); no title plate or prompt box under it. No echo lines and
no tap hints: the map's lit spaces and selection outline show them, Confirm says what it does. Rules no card prints
are on demand: an info mark at the head's end opens them with their pages (`decisionRules`); the rule data and
TalkBack's full words stay. Action chips are glyph + value; the actions a card prints but can't take now are dimmed
chips whose reason is a tap away (replacing the Note box). A board question's commit is one row: the asking card as a
thumbnail, List, Confirm. One step where the confirm added nothing: who acts first is a portrait button per tied hero,
and a hero or token named on a chip answers in one tap; spaces, map taps, cards and defences keep choose-then-commit
(a space's route, a card's text, a defence's outcome must be seen first). Smaller: Read card is the book alone, the
Defend attack is a row not a box, the Coach drops its "Coach:" prefix and "Your choice" echo, Waiting its rule line.

**Consequences:** The panel is shorter in every state and the map gets the room. Discoverability of rules moves to one
icon; anything needed to decide stays visible (Defense totals and outcomes, what not defending costs, what the card
action casts). Refines ADR-041 (only what no card says), ADR-072 and ADR-081 (List per map choice, Defend list).
The web app's DecisionPanel (ADR-043) is unchanged and now differs; port it when the Android form settles.

## ADR-085 — A heuristic computer opponent: a general playbook and one per hero (2026-11-20)
**Context:** The owner asked to abandon the search-and-learned-net computer player for a traditional,
explainable one. "Improve the AI. Abandon the current approach in favour of more traditional approaches.
Start with a robust series of heuristics: first a general set, then character-specific sets." The search
(determinized playouts, a tuned evaluation, a learned net) is strong and slow, and a hero's plan is not
something a person can read or a later agent can edit one file at a time.

**Decision:** The computer player is `HeuristicAi`. `AiPlayers.forApp`, `forStrength`, `deterministic`
and `forLevel` return it; their signatures stay, so the app, the web worker and the server's takeover
do not change. A general playbook scores every `DecisionKind` in coin-equivalents. Each hero has its
own file (`HeroHeuristics`: a style, an optional hard choice, a score adjustment, its own evaluation
terms, a threat adjustment) registered once. Strength 1–10 turns layers on: slips and no threat map at
the bottom, then exposure, hero notes and a turn plan, then initiative and focus fire, then two-turn
and lane timing, and at 10 the enemies' hands (ADR-062). One ply through the engine is allowed for a
choice whose text the scores cannot read. No playouts. Answers stay deterministic and read only a
determinized view; enemy threats use the public possible cards, not the one sampled hand. The coach
and the puzzle solver keep the search. The old player stays as `AiPlayers.searchDeterministic` and
`searchForStrength` so a tournament can still measure the book against it.

**Consequences:** A hero agent edits one file and does not touch the general book or another hero.
The search code stays in the tree until the coach and the puzzles move. Saves and the strength slider
mean the same bands (Easy 2, Normal 6, Hard 8, Expert 10). The book has to be measured against the old
player; it does not inherit that player's ladder. `core/game/ai/heuristic/DESIGN.md` is the contract.

General playbook v2 (2026-11-21): GENERAL.md's rules are implemented one file per `DecisionKind`
(`PlayRules`, `ActionRules`, `SpaceRules`, `UnitRules`, `DefendRules`, `CardRules`, `MiscRules`; each
rule tagged `G<n>`, the ones left out say why). Three measured changes carry most of the strength:
the card play looks at its own action through the engine (`CardSim`: the card resolved alone, once
per action, scored by `HEval` with the enemies' threat split by who may act first; no other card is
played, an attack on a hidden hand is priced from the pool), a minion in reach is priced by what its
kill does to the lane, and defenses look ahead. Strength 9 plays without temperature (a look often
ties, and a temperature turns a tie into a coin). `HContext` grew only additively (`exposureSplit`,
`defeatBefore`, `actsBefore`, `defenseless`, `stillToAct`, `goalZone`, `nextBattleZone`,
`laneKillValue`, `lastLifeWorth`, `spareWeight`, a `stateOverride` constructor argument), and
`playsLeft` now also counts this turn's card for a hero who has not played (same values in a real
game). `HeuristicProfile.tune` holds measurement knobs; play leaves it empty. Measured on held-out
line-ups (300–395, 192 mirrored 2v2 games each): h10 against the old search s5 80.7%, s8 46.9%
(54.7% on the tuning line-ups; the foundation made 14.6%), s10 17.2% (s10 answers in 386 ms); the ladder h10 > h8 56.3%, h8 > h5 56.3%,
h5 > h3 91.1%, h3 > h1 68.8%. Answers average about 5 ms (p95 20 ms) on oldboi.

Integration with the 32 hero playbooks (2026-11-21, `core/game/ai/heuristic/RESULTS.md`): merged as built,
h10 made 47.9% against s8 on the held-out line-ups and the playbooks beat the bare general book by a
non-significant 52.1%. Four shared flaws were fixed in the general book: a card that only makes a hero
discard no longer counts minions as targets (`HCard.hitsMinions`); a card's own space with no unit named
is probed once through the engine, so a Turret, Barrier or grenade space is no hero's placement
(`HContext.placedHero`); the answer always comes from the real question (it already did;
`HeuristicLegalityTest` holds it); a floor under the research lane weights measured worse and was not
kept. Hero notes that corrected the old static strike estimate now return 0 when they are added to an
engine look (`HContext.patches`): the card play's value is the engine's, and a correction there counted the
hit twice (measured even, kept for correctness). A computer teammate's known card that acts first is
resolved before our card's look (G14, from strength 7). The lane is worth 1.4 times more in `HEval`, the one
change that moved the needle (49.7% to 54.3% against s8 on development line-ups). Per-hero ablation at
strength 8: mean 50.6%, every hero at or above 47% after re-measuring the low ones on fresh line-ups
(Widget's and Misa's minion bullets, Hanu's style fixed). Final, held out: h10 against s8 55.2% (300–395)
and 53.1% (600–695), 54.2% (49.2–59.1) over both; against s5 81.8%; against s10 15.6% (s10 wins most by the Throne); in 3v3 against s8
49.0% (96 games). The ladder: h8 > h5 60.4%, h5 > h3 93.2%, h3 > h1 59.9%, but h10 and h8 are even (50.5%):
the layers from 9 up add nothing measurable. Answers average 5–7 ms (p95 20–25 ms); the longest single
answer was 540–580 ms with six games running at once (a cold JVM and shared cores; warm and alone, the longest 3v3 answer was 46 ms). The old search stays the coach, the puzzle
solver and the yardstick. Still weak: empty-hand defeats (h10 loses about 1.5 times as many heroes with no
card to defend as s8), and 3v3.

Independent review (gpt-6.1-sol, 2026-11-21, ledgers `core/game/ai/heuristic/REVIEW-core.md` and
`REVIEW-heroes.md`): round 1 scored 6/10 with 29 findings (reliance on the one sampled copy where public
knowledge is required, double-counted targets on two-target cards, wrong repeat and splash conditions, a
reversed next-zone guess for enemies); 27 were fixed and 2 were disproved from the engine. Round 2 scored
7/10; its last small items were fixed. Left as a follow-up: inside a one-ply look the engine can settle an
enemy's response by itself (a forced discard of the last card, a colour-matched "discard or be defeated"),
so that response follows the sampled copy. That is the bias of reasoning on one determinized sample, not a
leak of the real cards (`NoPeekingTest` holds); removing it needs a "stop before a hidden-dependent
resolution" hook in `EngineSession`. Strength against s8 was unchanged by the fixes (51.6–55.7% on
development line-ups, within noise).

Addendum, wave 3 track C (2026-11-22): **strength 10 is a search over the book.** `AiPlayers.forStrength(10, …)`
(and `forApp`, `deterministic`, `forLevel` at Expert) returns `HybridAi` (`ai/hybrid/`, REVIEW-2-search.md's
`x10`); 1–9 stay `HeuristicAi`. Every question with two or more options (but act-first) is searched: up to 24
determinizations from the deciding team's view (strength 10's: enemy hand pools known, ADR-062), merged where they
deal the same position; on each, the book's own answer and its best few (all cards at a card play; 8 spaces, 6
units, 4 of anything else by static score) are answered on a fork and played to the end of the turn by the book
exactly as h10 plays it for every seat. At a card play with an enemy still to choose, each sample is also played
with three enemy cards drawn from the book's opponent model, so the search is not tuned to one deterministic
reply. The leaf is the old learned ensemble (`AiPlayers.SEARCH_10_LEAF = HybridLeaf.NET`: one switch; `HEVAL` is
the book's own position value). The best weighted mean wins; the book's answer keeps a tie. A transposition
memo keeps playout values for the real turn. Answers are a function of the seed, the decision and the session on
any `SampleRunner`; `NoPeekingTest` and `HybridSearchTest` hold it. No wall clock (the owner: "regardless of the
device"), so the same strength on every device; `cancelled()` stops it. The server's takeover keeps strength 4.
Measured (RESULTS.md "Wave 3 — Track C"): merging identical samples cut the time 4.8× with the same answers;
against the old strength 10 on held-out line-ups 300–395 these knobs (W2) made 54.2% (47.1–61.1, 192 games). The old
search stays the coach, the puzzle solver, `AiBenchmark` and the yardstick. The owner's ruling (2026-11-22): the
leaf that ships is whichever measures strongest (Track B's HEval or a retrained net as another `HybridLeaf`), so the
leaf stays one switch. After the reveal the samples merge into one known position; a minimax over the rest of the
turn there (the tree, `td` 2 / `tw` 3: our choices maximise, the enemy's minimise, over the book's own answer and its best two
by static score, alpha-beta, book playouts at its frontier, the memo shared) beat W2 56.6% (50.5–62.6, 256
development games) with the net leaf and 55.9% (49.7–61.8, 256) with HEval, and is part of `SEARCH_10` (W2T).
W2T against the old strength 10 on held-out checkpoint line-ups: 56.8% in 2v2 (600–695, 192 games, 49.7–63.6) and
61.5% in 3v3 (300–347, 96 games); against h10 95.8%. One thread: card play 510 ms mean, 1.7 s p95, 6.1 s max; three
threads 222 ms / 0.7 s / 1.8 s; 3v3 on the loaded machine peaked at 22 s. A depth-3 tree and a round horizon
measured worse. Below the owner's 65% target; the next levers are the leaf and Track A's stronger book in the
playouts (`r.`/`p.` knobs give the root and the playouts different book settings).

## ADR-086 — Strength 10 made faster only by changes that keep every answer (2026-11-25)
**Context:** The owner asked to make the best computer player (wave 4's strength 10, 75% against the old
strength 10) more efficient "without diminishing results". Its time is almost all the book's rest-of-turn look
inside the playouts and the engine's step re-runs; on Kotlin/JS two runtime costs came on top (a property
reference built on every read of a delegated property, a stack trace captured by every engine signal).
**Decision:** Only exact speed-ups: memos of pure per-decision facts in `HContext`, score-once sorting, a per-map
zone-distance table, list-free hand counts, forks that skip a copy they would replace, and in determinized copies
re-runs that trust answers already accepted on the same step start with the same answers before them
(`EngineSession.trusted`; a determinization under the real step's answers or an edited view trusts none). On JS, backing fields
instead of `by lazy` on hot paths and `withoutStackTraces` around the AI's `choose`. No knob, leaf, sample count
or budget changed. Proof: on the 211-position decision set every answer, every candidate's exact score and the
work count are identical to the baseline; the JVM and Node parity transcripts are unchanged.
**Consequences:** The same strength 10 in 1.56× less time on the JVM and about 5× less on Node (RESULTS.md
"Efficiency"); with the app's 2 s budget fewer card plays are cut, most of all in the browser. Code that
mutates a state an `HContext` is reading would now be wrong in more places (it already was for the card and
threat caches); the engine's determinism (ENGINE.md) is what makes trusted re-runs exact. The JS signals inside
the AI have no stack traces; errors there were already caught and counted as fallbacks.

## ADR-087 — Strength 11: an all-seeing computer (2026-11-26)

**Context:** The owner asked for a computer above strength 10 that is given every piece of information,
deliberately unfair, shipped quickly.

**Decision:** `AiStrength.MAX` is 11 (`AiStrength.ALL_SEEING`). Strength 11 is strength 10's search
(`HybridAi`, same knobs and think time) with the book knob `omni`: `HeuristicProfile.omniscient` makes
`Determinizer.Options.omniscient` return the true state (enemy hands, facedown played cards, upgrade
histories, facedown tokens), the search deals cards only to enemies still to choose (facedown ones stay real), the opponent model is the
real played card, and the threat map reads an enemy's facedown card as already revealed. The enemies inside its
playouts still play from their own honest view. ADR-062's "the facedown card stays hidden" holds for 1–10 only.

Knowing the state is worth little on its own: strength 10 already knows the hands, and the engine asks for cards
in seat order (Red's seats first), so an all-seeing Red seat chose before any enemy card was down. So
`GameSetup.allSeeingLast()` (applied by `GameEngine.newGame` and the new-game form) lists the team with a
strength-11 seat after the other one: it is asked for its cards last and sees every enemy card of the turn.
Pick order within a team is kept (the opening places by it); nothing else reads the order across teams (the AI
indexes by `stepSeat`, the learned features pool by team and hero id). The cards are revealed together, so the
order changes no rule.

**Consequences:** The slider and stored setting go to 11 (Expert band). NoPeekingTest still covers 1–10.
Measured (`AllSeeingTest`, `AI_ALL_SEEING=24 AI_ALL_SEEING_MS=250`, paired line-ups and coins): before the
reordering 11 won 3/6, 2/6 and 8/12 against 10; after it 18/24 (75%, 9 as Red and 9 as Blue), with 0 of 1158
card plays made before every enemy had played. A game with a strength-11 seat lists that team last in its setup
and save. A second run of the same: 15/24, so 33/48 (69%) in all. The tree under card plays (`tc=2`), affordable now
that a card play has one known position, measured 12/24 (8 as Red, 4 as Blue) at 250 ms and is not shipped; untried
at the app's 2 s.

## ADR-088 — Strategy layers in the heuristic book: team play, waves, the team plan (2026-11-28)

**Context.** The owner (2026-11-27) asked to go deep on three themes: team play with computer teammates' cards known
(combos, working together); wave management (gold from minions unless the kill is real, reposition when a wave is
lost, no double push); and a win condition (the squad's strengths, a plan, upgrades aligned with teammates). A
behaviour audit (`StrategyAuditTest`) showed the book at strength 9 poking (72–85% of hero attacks killed nobody),
losing the next wave after a push, and stranding heroes on the wrong side.

**Decision.** Three layers, each behind a master knob (`team`, `wave`, `plan`; with all three off the book gives
exactly the old answers, proven by answer digests), all on from strength 9 only (strengths 1–8 unchanged):
- `team` (G113–G118, `TeamPlay.kt`): a computer teammate's facedown card is known and played in initiative order
  inside the card look, before and after ours; the first teammate to choose plays its half of the best card pair;
  a turn-4 finisher is kept; same-team ties are played out both ways. A human teammate's card stays hidden.
- `wave` (G120–G124): one look horizon for hero and minion targets (the poke's main cause), farm first unless the
  kill is real, the next push priced by who stands in the zone it lands in, a wave projection per lane that
  repositions a hero when the wave is being lost.
- `plan` (G140–G148, `TeamStrategy.kt`): composition, a KILL / PUSH / SCALE plan and a job per hero; style and Life
  race (2v2 only: in 3v3 they lost 22–42), upgrades and items by job and team gaps, the level-5 and Pity economy.
Strength 10 keeps `wave` and `plan` in its book and `team=0` (with it, a pinned last-push position flipped).

**Measured** (sealed line-ups, mirrored, against the same book with the three layers off): h9 2v2 139/256 (54.3%,
48.2–60.3), 3v3 78/128 (60.9%, 52.3–69.0), together 56.5% (51.5–61.4); h7 with the plan on from 5/7 48.4% (128),
hence strength 9 only; strength 10 50/96 (52.1%, 42.2–61.8) — neutral. Pokes −38%, pushes suffered −17%, next wave
lost too −45%, heroes stranded −33% (2v2). Details: `core/game/ai/heuristic/RESULTS.md` "Strategy round".

**Consequences.** Book play is measurably more wave- and team-aware at strength 9; strength 10's strength is still
set by its search and learned leaf, so these layers barely move it. Combo kills (strip-then-finish) did not rise:
the team layer's gain is fewer pokes, not more combos. Open: team play at strength 10 (re-check game 613), the
base item values' Defense bias (G108), 3v3 jobs, a defense debuff set up for a teammate, escape-line blocking.

## ADR-089 — Strength 11 plays out with the learned leaf and a soft enemy tree (2026-12-02)

**Context.** The owner (2026-12-01): "Hill climb on the ai performance and efficiency. The goal is the best performing
ai regardless of rules." Read as: the strongest computer may break the information rules (strength 11, ADR-087) but
plays only legal moves; strength 10 stays the fair one. A diagnosis first: at a card play strength 11 searches one
known position (it sees every card and chooses last), so it used about 0.15 s of its 2 s; ten times more search there
(the team's cards searched together, the best cards searched again under a tree, the next turn looked at, the last-wave
round played out) measured level. What limits it is the quality of its playouts and how it models the enemy's answers.

**Decision.** Strength 11 = strength 10's search (`SEARCH_10`) + `AiPlayers.SEARCH_11`:
- `nl=6`, `nlc=0`: the book that plays the playouts scores the end of each rest-of-turn look with the six learned nets
  (NET6, the leaf) instead of HEval, with nothing of the book's own added (`HeuristicProfile.lookScore`). As a player
  alone this book beats the HEval book 64.5% (200 games); every seat in strength 11's playouts plays it.
- `td=3`, `tm=0.5`: the tree after the reveal is three choices deep, and an enemy's node is worth half its book answer
  and half the worst answer for us (`HybridConfig.treeMix`), not the worst alone. Plain minimax at depth 3 had lost
  (wave 3); softened, depth 3 is worth it and depth 4 adds nothing (53/64 both).
- With a think time, a tree deeper than two first answers at depth 2 (iterative deepening), so the app's budget cuts
  the deep tree, never the answer.

For every searched strength, an exact speed-up: after the reveal the book's own answer is played first and every other
candidate is searched only as far as it can still beat it (`rw`, alpha-beta from the root). Same answers (checked on
whole games and in `HybridSearchTest`), about 20% less time on non-card questions. Strength 10's answers do not change.

**Measured** (`ClimbBench`, 2v2 mirrored, paired line-ups; RESULTS.md "Hill climb"): against strength 10, 117/192
(60.9%) for the old strength 11 and **144/192 (75.0%)** for the new one on the same games (59 games only the new
one won, 32 only the old one; sign test p ≈ 0.006); against a lighter strength 10
(`deal=2+K=8`) 80/128 (62.5%) and 103/128 (80.5%). At the app's 2 s budget on one capped core: 26/32. The same two
changes in strength 10 made 103/192 (53.6%) against strength 10: not shipped there. Cost: about 2.4× the old
strength 11's think time unbudgeted (it was using little of its budget); card plays 0.2 s mean.

**Consequences.** Strength 11 thinks longer per answer and answers differently; strength 10 and below are unchanged
(the parity transcripts hold). Kept as knobs, measured level or worse and off: `joint` (the team's cards together),
`st`/`std` (staged tree), `nt` (next turn), `act` (searched initiative ties), `lw=3` on the last wave. Retrained nets
(on-policy games of the net-scored book) did not beat NET6. 3v3 is not measured; nothing is verified on the device.

## ADR-090 — The ladder climb: strength 11's learned looks in strengths 7–9, a calibrated opponent model in 10 (2026-12-02)

**Context.** The owner (2026-12-02): "use strength 11 and the learnings we got there to improve the other ai strengths
too. Hill climb on this." Strength 11's levers (ADR-089) were the playout book's looks scored by the learned leaf
(NET6) and a soft enemy tree; the same two knobs in strength 10 had measured level (103/192) at 1.6× the time. The
reason: strength 11 chooses its cards last and knows them, so the play after the reveal limits it; strength 10 must
still guess the enemy's card. Strengths 1–9 are the book alone, whose looks are scored by HEval.

**Decision.**
- **Strength 10's opponent model** (how it deals the enemy's hidden card at a card play) uses the book's card looks
  (`model` 2) at a soft temperature (`tau` 8) instead of its static card scores at 2. Checked offline first
  (`ModelProbe`, the probability given to the card a strength-10 search really played, 20,662 card plays of 448
  recorded games): the old model −1.456 nats a play, worse than a uniform guess (−1.213); the new one −1.053, top-1
  57% against 45%. The learned leaf in those looks added little (−1.047) at three times the cost: not used.
- **The book (strengths 7–9) scores its looks with the learned leaf** (`NetLook`, `HeuristicProfile.netLooks`, knob
  `nl`; per-strength knob values in `HeuristicProfile.defaults`). 9: the rest-of-turn looks (F1) scored by NET6 with no
  book extras, half of each card look (`nla` 0.5), and the look plays through an enemy's defense or discard with the
  hand its determinized copy holds (`restHidden`), not priced from the pool. 8: the rest-of-turn look itself (until now
  9's alone), scored by NET6, half of each card look, and 9's `wave.even` (a hit on a hero whose defense is hidden plays
  the turn on instead of stopping there). 7: NET6 scores half of the look at the rest of its own action (`nlt` 0.5).
  Strengths 1–6 are unchanged: the same recipe measured level at 5 and 6 (51.0%, 200 games each), whose looks stop at
  the end of an action.
- A look scored by the leaf alone can miss what only the round's end shows: in `LastPushBookTest`'s last-wave position
  the first 8 (rest look without `wave.even`: the hero line stopped at the hidden defense, the minion line reached the
  lost push) and a 7 with the leaf at full weight (its look ends with our action) hit the hero and lost the game. Hence
  `wave.even` at 8 and half weight at 7; the test now checks 5, 7, 8, 9 and 10.
- Before the climb 8 and 7 differed only in their noise (8 against 7 47.0%, 200 games): no step. With the net in its
  own-action look 7 matched an 8 built the same way (48.5%), so 8 takes the rest-of-turn look, the next layer of 9.

**Measured** (`ClimbBench`, mirrored line-ups, paired; RESULTS.md "Ladder climb"):

| | 2v2 | 3v3 |
|---|---|---|
| new 10 vs old 10 | **112/192 (58.3%)**, both games of a line-up 29, neither 13 (sign test p ≈ 0.02) | 27/48 (56.3%) |
| new 9 vs old 9 | 136/200 (68.0%) held out (135/200 on the screen) | 72/100 |
| new 8 vs old 8 | **152/200 (76.0%)** | |
| new 7 vs old 7 | 134/200 (67.0%) | |
| ladder: 10 > 9 | 56/64 (87.5%) | |
| 9 > 8 / 8 > 7 / 7 > 6 | 118/200 (59.0%) / 111/200 (55.5%) / 147/200 (73.5%) | 123/200 / 119/200 / — |

Cost: strength 10 +2.5% think time (93 against 90 s a game); the book 7 to 23 ms an answer on the desktop JVM (was
4 to 13), card plays 8–41 ms.

**Consequences.** Strengths 7–10 answer differently; 1–6 and 11 do not (11 sees the enemy's cards, its deals rarely
apply). The parity transcripts were re-pinned (JVM = Node). The learned nets now run inside the book on the phone and
in the browser for 7–9. Knobs kept off: `nlv` (the leaf in one-ply looks), `nla` 1, `branch` 2 at 9 (no gain over the
chosen rows). The 3v3 rows for 7–9 against their old selves were measured with the first 7 and 8 (72/100, 64/100,
66/100). 3v3 strength 10: 27/48 (line-ups 1200–1223, one core at night). Nothing is verified on the device.

## ADR-091 — Card trivia plays as a game: the day's session, Survival, points and four kinds of question (2026-12-03)

**Context.** Card trivia (ADR-028, ADR-032) taught the numbers but played like a form: a setup to fill in before
every round, Next after every answer, a streak count as the only tension, nothing that said what to practise today
or brought a player back tomorrow, and two kinds of question. The owner asked for a hill climb so it feels like a
game while it still measurably teaches. Each round was scored on a rubric of seven parts, 0–10 each: the next action
is obvious; feedback is quick; a run builds tension; progress pulls you back; a miss teaches; variety; accessibility
in both themes. Before: 36/70.

**Decision.**
- **The day's session** is Practice's Start (and the Today plate on the home, and a tap on a hero's row for that hero
  alone): `TriviaPlanner` plans 12 numbers, the ones whose rest is over first, then new ones from one hero at a time
  in deck order (the hero already started, else the first with numbers left), at least 4 new when there are any,
  alternating so it never opens on a wall of unknowns. A miss comes back a few questions later in place of a later
  number. The quiz of the player's own making stays, folded into "Custom quiz" with its own Start.
- **Spaced review** (`TriviaSchedule`): a number rests after its last answer by its box — 0 (missed), 4 hours, 1, 3,
  7 and 21 days — then it is *due*. Nothing new is stored: the due time follows from the box and `lastSeenAt` the
  progress already records, so progress saved by earlier versions is scheduled as it stands. Weighted draws favour a
  due number (weight 5, between missed 6 and new 3).
- **The daily goal**: 20 right answers a day, shown as a ring on the Today plate and in the summary, with the run of
  days it was met (a flame). It counts answers of this phone's own player only, like mastery.
- **Survival**: three lives, no end but the last one. Uniform over every owned hero's cards, nothing asked twice; the
  cards open with Basic and Tier I, add Tier II at level 2 and the rest from level 3; from level 4 a number is
  recalled from the whole range. A level is 5 right answers and gives a lost life back (never more than three). A
  clock per question: 15 seconds at level 1, a second less per level down to 8, 5 more for recall; it stops while the
  screen is away and doesn't run with a screen reader on. The best run is kept on this phone.
- **Points** in every round but the Challenge: 100 a right answer times the combo (×2 after three in a row, up to ×5,
  back to ×1 on a miss), +50 for an answer under 2.5 s, +20 under 5 s. The Challenge keeps its draw and ranks by right
  answers and answer time (ADR-032), never points, so old and new rounds compare.
- **Four kinds of question**: the card's number (as before), the initiative duel (as before), *which of this hero's
  cards has Attack 4?* (four of its cards that print the stat, each with a different value, the nearest values
  first; each choice shows the card's painting, the window of its scan above the printed numbers, so it never shows
  the answer) and *whose card is this?* (four heroes of the round; never beside a hero with a card of the same name — two
  heroes print "High Ground"). The two new kinds are asked only about a number met before, at 15% and 10% of
  questions where possible (duels 15%), and like a duel they don't move mastery: picking from four is recognition.
  The setup's old "Initiative duels" switch is now "Mixed questions" (stored name `duels`).
- **Adaptive answers**: four choices while a number is new, every possible number once it is half learned (box 2);
  the day's session uses it, the custom quiz offers it next to 4 choices and Recall.
- **Quick feedback**: a right answer moves on by itself after 1.1 s (a hairline fills on Next; a cleared Survival
  level stays twice as long); a miss always waits for Next. Off with the setup's "Auto-next" switch, and always off
  while a screen reader is on (Android: touch exploration).
- **A miss teaches the card**: after any answer every number the card prints shows under the verdict, each with its
  stat's official icon, the one asked ringed; then the scan, as before. The summary lists each missed question once,
  "×3" when missed three times.
- **Medals per hero**: bronze from a quarter of the deck learned, silver from 60%, gold for all of it, on the hero's
  row; the summary shows the heroes whose learned numbers moved (before → after) and a medal won.
- **Stored**: this phone's daily count, day streak and best Survival run are one JSON document next to the mastery
  (`trivia_stats_json` in the phone's trivia DataStore, `trivia/stats` in the web app's IndexedDB): not synced, not in
  the backup file, like the mastery. A missing or unreadable document reads as "no habit yet". Nothing is migrated or
  dropped: mastery, the saved setup (new fields default), rounds and the leaderboard are as they were. A quiz route
  carries a `mode` ("" practice, "today", "survival"), defaulted, so older routes and web addresses still open.

**Consequences.** Practice's Start no longer opens the setup's quiz; the setup's count and "why Start is off" moved
under Custom quiz. A hero row's tap asks that hero's whole deck, whatever the custom setup leaves out. The engine's
parity transcripts (JVM = Node) gained a seeded run of the new rounds. Survival's points and the day's goal are
local; the leaderboard is unchanged. Rubric after the climb: 56/70 (ROADMAP M38).
