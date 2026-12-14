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
