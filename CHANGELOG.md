# Changelog

## 3.3.0 · Unreleased

- Teach a spoken name or nickname by choosing a contact number once. Repeat the command to call directly on an unlocked device with Phone access.
- Group duplicate phone numbers under the longest contact name. Distinct numbers remain selectable.
- Run Qwen3 0.6B with LiteRT-LM 0.19.1. Preserve the original capitalization of validated model arguments.
- Add synthetic speech, physical microphone and intercepted call tests. Separate missing device results from failed speech trials.


All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Compound messaging requests with app selection, optional local contact matching, Android’s one-number picker, and editable WhatsApp, WhatsApp Business or SMS drafts. Sending stays in the destination app.

- A blue glass Home screen with animated native battery and year progress widgets. The day count includes today and refreshes at local midnight.
- Optional “Hey Intent” on unlocked Home, tap-to-speak and typed commands. Local and agent actions run directly without a separate **Review action** dialog.
- Experimental offline English recognition with Vosk and local planning with FunctionGemma 270M. A debug installer verifies the model separately from the APK.
- Optional OpenRouter planning with an Android Keystore-protected credential; model results are validated before running.
- Direct volume, brightness, rotation and timeout controls plus Android settings panels.
- Calculator requests to copy a result or GST total after a tap, and new widget, voice and device tests.

### Fixed

- Short offline messaging requests such as “Message Mom on WhatsApp” keep the recipient, channel and draft when Vosk spells WhatsApp as “what’s up”, “what sir”, “what surf” or “what’s that”, or merges the joining word. Ambiguous merged recipients are rejected instead of guessed.

### Planned

- Compound command support with disambiguation
- Localisation beyond English

## [3.2] - 2026-12-15

Everyday Android actions built on the 3.1 Action Engine: timer and alarm hand-offs, maps
lookups, and confirmed note/reminder creation. Everything stays local, deterministic, and free of
runtime permissions.

### Added

- **Timer hand-off.** `Set a timer for 15 minutes` (or `Set a 15 minute timer called Tea`)
  validates seconds, minutes, and hours up to a documented **24-hour (86,400 s) maximum**, then
  builds `AlarmClock.ACTION_SET_TIMER` with `EXTRA_LENGTH` and optional `EXTRA_MESSAGE`. It never
  sets `EXTRA_SKIP_UI=true`; feedback says the clock app was opened and asks the user to confirm
  there.
- **Alarm hand-off.** `Set an alarm for 7 AM` / `Wake me up at 6:30 PM` validates explicit
  12-hour AM/PM or 24-hour times, rejects bare ambiguous hours, and builds
  `AlarmClock.ACTION_SET_ALARM` with `EXTRA_HOUR`, `EXTRA_MINUTES`, and optional
  `EXTRA_MESSAGE`. No date, repeat pattern, or `EXTRA_SKIP_UI` is invented.
- **Maps lookup.** `Navigate to <place>` / `Directions to <place>` builds a documented
  `ACTION_VIEW` `geo:0,0?q=<encoded destination>` URI with Android `Uri.Builder` helpers. No
  coordinates, geocoding, or current location are used. Multiple handlers get the system chooser,
  no app is silently forced (the Google-specific URI is used only when the user explicitly asks for
  Google Maps), and the result reads `Opening <destination> in Maps.` rather than claiming
  navigation started.
- **Notes with preview and confirmation.** `Save a note about Android development` /
  `Create a note titled Groceries with body milk and eggs` shows a **NOTE PREVIEW** before any
  hand-off. Only an explicit **Share note** tap opens the system share chooser with
  `Intent.ACTION_SEND`, MIME type `text/plain`, `EXTRA_SUBJECT` for the title, and `EXTRA_TEXT`
  for the body. This interoperability path was verified on a physical device to prefill Google
  Keep's share receiver with the previewed title and body; no package is forced and other receivers
  may present or ignore fields differently. Feedback asks the user to pick an app and save there,
  and never claims the note was transferred or saved.
- **Reminders with confirmation, calendar dates, and expiry safety.** `Remind me to call Mom` and
  confident times such as `tomorrow at 5 PM`, `tomorrow at 18:30`, `in 30 minutes`, or calendar
  dates such as `25 December at 9 AM`, `25/12 at 18:30`, `25/12/2026 at 09:15` show
  **REMINDER DETAILS** with the interpreted date/time before hand-off. Numeric dates use the
  documented **DD/MM** convention; invalid days/months, non-four-digit years, bare weekday wording,
  a bare `tomorrow`, or a bare `at 5 PM` are rejected or ask for clarification instead of guessed.
  Yearless dates resolve to their next occurrence and the preview shows the full year; explicit
  past dates and past times today are rejected. Confirmation revalidates the planned timestamp
  against the current clock (`Clock` injectable for tests); an expired preview dispatches nothing,
  asks for a new time, and leaves the original reminder text in the input field. The confirmed
  action sends `Intent.ACTION_CREATE_REMINDER` with `EXTRA_TITLE`, optional `EXTRA_TEXT`, and
  optional `EXTRA_TIME` on **Android 11 (API 30) and newer**; API 29 explains the unsupported
  limit. The launcher has no background scheduler and says to save the reminder in the receiving
  app.
- **Dedicated handlers and platform boundary.** `SetTimerHandler`, `SetAlarmHandler`,
  `OpenNavigationHandler`, `CreateNoteHandler`, and `CreateReminderHandler` live under
  `action/handlers/`. A pure `PlatformIntentBuilder` describes actions/extras/URIs and API guards,
  while `AndroidPlatformDispatcher` performs `queryIntentActivities` resolution, chooser creation,
  `startActivity`, and typed `NoHandler` / `SecurityDenied` / `Failed` outcomes, including
  `ActivityNotFoundException` and `SecurityException` handling. The dispatcher is injectable for
  tests, and no third-party app is required by the test suite.
- **Explicit confirmation gate and new status.** `ExecutionStatus.HANDED_OFF` and
  `ExecutionResult.HandedOff` distinguish an accepted hand-off from confirmed execution.
  Notes and reminders use `REQUIRES_CONFIRMATION`; `ActionRegistry.executeConfirmed(plan)` runs
  only after an explicit UI confirmation. `NotSupported` and `Failed` carry optional recovery
  search fields so failures show safe alternatives.
- **Scoped platform access.** The manifest adds only the normal
  `com.android.alarm.permission.SET_ALARM` permission (required by clock timer/alarm intents) plus
  scoped `<queries>` entries for `SET_TIMER`, `SET_ALARM`, `SEND` (`text/plain`),
  `CREATE_REMINDER`, `geo`, and `google.navigation`. No `INTERNET`, `QUERY_ALL_PACKAGES`, location,
  contacts, or storage access was added.
- **Coverage.** **223 JVM unit tests pass**, adding duration/time parsing, 24-hour times,
  month-name/DD-MM/explicit-year dates, midnight/month/year rollovers, leap days, timezone-sensitive
  conversion, reminder ambiguity, expired-preview revalidation, parser precedence,
  validation/limits, API guards at 29/30/31/33/34/36, `ACTION_SEND` note extras, intent
  extras/URI construction, handlers, confirmation gating, and no-memory-persistence checks. Compose
  and executor instrumentation grows to **35 tests**, covering timer/alarm/maps feedback, note
  preview/share, reminder details, cancel/confirm, share-failure recovery, Back/Home clearing of
  pending confirmations, expired reminder previews, and fake-dispatcher executor flows. All 35 pass
  on the connected Nothing Phone 2 (Android 16 / API 36).

### Changed

- `IntentParser` runs anchored everyday-action detectors (`EverydayActionParser`) before generic
  open/search verbs, preserving precedence: `Calculate 15 * 20` stays a calculation,
  `Search for a timer app` and `Search for notes apps` stay searches, `Open Google Maps` and
  `Open my reminders app` stay app launches, and `Navigate to Google Maps` is navigation.
- Notes and reminders never store their title/body/time or destinations in optional launcher
  memory; hand-off results are not recorded as remembered destinations.
- Version is now 3.2 (versionCode 7).

### Limitations

- Note sharing uses `ACTION_SEND` `text/plain` with `EXTRA_SUBJECT` and `EXTRA_TEXT`. Google Keep
  was verified on a physical device to prefill its editor from these extras, but other receiving
  apps may present, combine, or ignore fields differently; Intent Launcher never forces a package
  and never claims the note was transferred or saved. The user picks the app and saves in it.
- Reminder dates without a year resolve deterministically to the next occurrence and the full
  interpreted date is shown in the preview before confirmation. Calendar support covers explicit
  dates recognized by the English parser (month names, `DD/MM`, `DD/MM/YYYY`); vague weekday wording
  and malformed or ambiguous numeric dates are rejected rather than guessed.
- API 29/30/31/33/34 runtime testing was not repeated for 3.2 because no emulator was available;
  those levels are covered by JVM API-guard tests at 29/30/31/33/34/36 and the minSdk 29 baseline.
  The debug build and all 35 instrumentation tests were verified on Android 16 / API 36.

## [3.1] - 2026-12-15

Action Engine foundation and the first built-in action: a local, bounded calculator. The launcher
remains deterministic, offline, and free of runtime permissions.

### Added

- **Action Engine foundation.** Typed `ActionPlan` (action id, validated parameters, confidence,
  resolution state, execution policy), an `ActionPlanner` that rejects unknown, invalid, and
  unsupported requests before execution, and an `ActionRegistry` mapping action ids to independent
  handlers. `ExecutionStatus` now includes `NOT_SUPPORTED` alongside `SUCCESS`,
  `NEEDS_USER_SELECTION`, `NOT_FOUND`, `NEEDS_CONFIRMATION`, and `FAILED`.
- **Pure destination resolution.** `ApplicationDestinationResolver` resolves exact/single app
  matches, ambiguity candidates, and camera fallback before any launch side effect.
- **Local calculator.** Safe arithmetic with `+`, `-`, `*`, `/`, parentheses, decimals, unary
  negatives, Unicode operators, and locale-aware number entry/formatting. Uses `BigDecimal`
  arithmetic with a small recursive-descent parser and AST evaluator - no `eval` or JavaScript.
- **Percentages and GST.** Percentage-of (`What is 18% of 5000?` -> 900), percentage
  increase/decrease (`Add 18% to 5000` -> 5,900), and GST calculations that show tax and total
  separately, state the tax-exclusive or tax-inclusive interpretation, and reject an unspecified
  basis instead of guessing.
- **Bounded calculator safety.** Enforces a 200-character input limit, 32-level nesting depth,
  and 10^18 numeric magnitude bound; division by zero, malformed expressions, unsupported functions,
  ambiguous GST wording, and invalid values return typed recovery messages.
- **In-launcher result card.** Compact result surface with expression, headline value, GST
  breakdown, stated assumption note, and **Copy result** action with copied confirmation.
- **Expanded automated coverage.** **182 JVM unit tests pass** (up from 124), including new
  calculator, parser precedence, Action Engine, executor, and memory tests. Compose instrumentation
  coverage grows from 11 to **20 tests** with calculator result UI, clipboard copy, keyboard
  dismissal, Back/Home reset, and retry-after-error cases; all 20 pass on a Nothing Phone 2
  (Android 16 / API 36). API 29 and API 31 emulator runs were not repeated for this release.

### Changed

- `IntentParser` routes calculator requests after open/camera/known-app/search handling and before
  the web-request fallback. App launch and web search now run through the Action Engine while
  preserving existing behavior and result APIs.
- Calculator results are shown locally with a null destination, so they are never recorded in
  optional launcher memory; raw calculator input/results are not stored.
- Version is now 3.1 (versionCode 6).
- No manifest, permission, package-visibility, or backup-storage changes were introduced.

## [3.0] - 2026-12-15

Major reliability and device-compatibility release. Natural-language parsing, installed-app matching,
default-browser resolution, and launcher focus/lifecycle behavior are hardened while preserving the
local-first, no-permissions design.

### Added

- **Dynamic browser discovery.** `browser`, `web browser`, and `default browser` resolve through the
  system's default HTTPS/VIEW handler. A single installed handler is selected automatically, while
  multiple handlers without an explicit default show a chooser instead of guessing Chrome.
- **Broader installed-app and alias coverage**, including Watched movie/TV aliases, regional and
  daily-use apps, package-name hints, and recognition of bare multi-word app names such as
  `Google Maps`, `YouTube Music`, and `Play Store`.
- **124 JVM unit tests** across parsing, matching, execution, and privacy behavior, plus **11 Compose
  instrumentation tests** covering the home screen, ambiguity selection, memory, settings, and
  caret placement.

### Changed

- Parser precedence now handles open verbs, camera phrases, known multi-word app names, search verbs,
  web-request phrases, and bare single-word app names consistently.
- Camera fallback uses an exact normalized query set and no longer treats arbitrary phrases containing
  `camera` or `photos` as camera requests.
- App matching normalizes package-name aliases, rejects longer requests that merely start with a
  shorter installed label (such as `phonepe` when only `phone` is installed), and refreshes the
  installed-app catalog when returning to Home.
- Settings closes with Done or Back restore input focus and the keyboard; landscape uses display
  orientation, the clock follows the 12/24-hour system setting, and prefilled suggestions place the
  caret at the end.
- Role request and fallback intents now preserve activity-result delivery, and the manifest includes
  `IMAGE_CAPTURE` package visibility for camera compatibility.
- Version is now 3.0 (versionCode 5).

### Fixed

- `photos` opens Google Photos and `gallery` opens Nothing Gallery directly when both are installed;
  missing results show Play Store/search recovery instead of falling back to the camera.
- Explicit web searches such as `search for movies` remain searches instead of being hijacked by
  app aliases.
- Closing in-app Settings via Done or Back reliably restores focus to the intention field.
- Removed silent Chrome fallback when multiple browsers are installed without an explicit default.
- Politeness stripping now handles trailing punctuation after polite openers.

## [0.2.1] - 2026-12-14

Stabilisation release. No changes to the core intent engine or the unlock experience; the focus is
on richer aliases, a usable landscape layout, safer history clearing, and release engineering.

### Added

- **Google Photos** and **Google Calendar** aliases, with resolver tests covering both the explicit
  phrases and the existing `photos` / `calendar` shortcuts.
- **Landscape two-pane layout.** The question, input and Continue button stay on the left while
  feedback, ambiguity candidates and suggestions are on the right. Each pane scrolls independently
  above the keyboard. Portrait is unchanged.
- **Confirmation before clearing all stored history.** The dialog states that the action cannot be
  undone and offers Cancel.
- **Release signing from external credentials** (`INTENT_LAUNCHER_RELEASE_*` environment variables).
  No keystore, password or key is stored in the repository. If credentials are absent, release
  builds produce an unsigned APK for verification.
- **R8 and resource shrinking** for release builds, with readable line numbers retained in stack
  traces and a generated deobfuscation mapping.

### Changed

- Version is now 0.2.1 (versionCode 4).
- The CI workflow now also runs `lintDebug` and validates the release/R8 build, with a per-ref
  concurrency group and a job timeout.

### Fixed

- Removed the redundant API-level guard around `RoleManager` (the app's minSdk is 29) and the
  redundant `-v26` resource qualifier.
- Removed the unused `launcher_foreground` colour resource.
- Documented the remaining lint warnings, which are dependency-update notices retained for
  compatibility during stabilisation.

## [0.2.0] - 2026-12-14

The launcher now knows *how sure* it is. App matching is confidence-aware, ambiguous requests ask
instead of guessing, suggestions show real icons, and an optional on-device memory brings back the
apps you actually use.

### Added

- **Confidence-aware app resolution.** Every request resolves to `ExactMatch`, `SingleMatch`,
  `Ambiguous`, or `NotFound`. `ExactMatch` launches immediately; `SingleMatch` requires a reliable
  score; `Ambiguous` shows the matching apps with their icons so you tap the right one.
- **Five execution statuses.** `SUCCESS`, `NEEDS_USER_SELECTION`, `NOT_FOUND`, `NEEDS_CONFIRMATION`,
  and `FAILED` replace the old yes/no result, so recovery copy and memory only react to real
  outcomes. `NEEDS_CONFIRMATION` is defined for future destructive actions and is never emitted yet.
- **Real app icons** on suggestion chips and selection rows, loaded once per package with a monogram
  fallback.
- **Optional recent/frequent shortcuts.** Off by default. When enabled, the empty state lists up to
  five recent destinations and the three most-used apps. Records contain only the package name, a
  display label, a count, and a timestamp — never the typed sentence or a search query.
- **Settings screen** with the memory toggle, **Clear recent history** (keeps aggregate frequency),
  and **Clear all stored history** (keeps the toggle). Turning memory off hides history without
  deleting it, and saved history is flagged in settings.
- **Expectation matching suggestions.** Static chips that cannot work on the device are dropped and
  replaced with installed apps, so the shortcut row is never dead.
- **Better natural language.** `i need`, `i need to`, `i wanna`, `let me`, and `let's` are treated as
  polite openers; `photograph`/`photographs`/`camera application` open the camera; vague targets such
  as “something” or “anything” resolve to UNKNOWN instead of launching a random app.
- **67 new JVM tests** (`AppResolver`, `ActionExecutor`, memory policy and codec, suggestion
  builder, parser v2) plus **7 Compose instrumentation tests** for the screen, ambiguity list, and
  memory states. The original 27 tests are unchanged: **94 JVM tests pass**.

### Fixed

- Submitting with the keyboard's Go action now dismisses the keyboard, so feedback, recovery
  buttons and the ambiguity list are no longer covered.

### Changed

- `execution/` is now a pure `ActionExecutor` over a small `ActionLauncher` interface, with the
  Android-specific launcher isolated in `AndroidActionLauncher`.
- App resolution moved from string scores inside `AppRepository` into a dedicated `AppResolver`;
  package-segment matches are treated as hints rather than exact names.
- “music” alone is no longer aliased to a single app: when several music apps are installed the
  launcher asks which one you meant.
- Version is now 0.2.0 (versionCode 3).

## [0.1.1] - 2026-12-14

Fixed the two dead ends users hit most: a clear request the launcher could not perform, and a
request for an app that isn't installed.

### Fixed

- **"write a poem about rain" was answered with "I'm not sure what you meant."** A new web-request
  tier recognises questions, writing, research and lookup phrasings (`write`, `explain`, `what is`,
  `how do i`, `best`, `weather in`, …) and sends the user's exact words to Google. The intention was
  never ambiguous — only the on-device capability was missing, so the copy no longer blames the user.
- **A missing app offered only a small text link.** `No app called "spotify" is installed.` now comes
  with a full-width **Get it on Play Store** button (`market://search`, with a
  `play.google.com/store/search` fallback) plus **Search Google instead**.
- The unknown-request panel now reads "I couldn't match that to an app." and its search recovery is a
  real button instead of a text link.
- `find me X` no longer searches for the word "me".

### Changed

- `market` scheme added to `<queries>` so the store intent resolves under Android 11+ package
  visibility.
- 4 new/better parser tests (questions, writing, research, and the guard that `watch YouTube` and a
  bare `weather` still resolve as app launches). Total: 27.

## [0.1.0] - 2026-12-14

First working release. Built, installed, and verified on a Nothing Phone 2 (Android 16 / API 36)
over wireless ADB.

### Added

- A single-screen Home app built with Kotlin, Jetpack Compose, and Material 3.
- Deterministic on-device intent parser for open verbs, search verbs, camera phrases, polite
  openers, article stripping, and a curated app alias table.
- Score-based app matching over installed launcher activities, with a minimum-score guard.
- Google search execution with proper query encoding in the default browser.
- Unknown-request handling that never launches an unrelated app and offers the next useful action.
- Missing-app handling with nearby installed apps and one-tap **Search Google instead**.
- `RoleManager.ROLE_HOME` setup flow, cancellation notice, and a direct Home-settings fallback.
- Autofocused, single-line intention field; keyboard Go and Continue submit.
- Dark-only Material 3 theme with a lime accent and an adaptive vector launcher icon.
- 23 JVM unit tests covering parsing, normalisation, and edge cases.
- README, screenshots, CI workflow, and repository documentation.

### Fixed

- Politeness stripping left punctuation behind (`"hey, open youtube"`).
- `"search for"` produced a search for the word *for* instead of an unknown intent.
- A bare verb (`"open"`) was treated as an app name.
- `resolveActivity` could report the app as default when it did not hold the Home role; RoleManager
  is now authoritative.
- Hardware Enter inserted a newline instead of submitting; the field is single-line and submit is
  explicit.
- Back finished the Home activity; it now clears the current question and stays put.
- Unknown requests offered no recovery action; they now offer a search for the typed words.
