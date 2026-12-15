# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Planned

- Compound command support with disambiguation
- Localisation beyond English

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
