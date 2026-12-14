# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Planned

- App icons on suggestion chips
- Recent and frequent intentions on the empty state
- Compound command support with disambiguation
- Localisation beyond English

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
