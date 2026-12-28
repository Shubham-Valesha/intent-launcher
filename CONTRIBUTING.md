# Contributing

Thanks for taking an interest in Intent Launcher. This project is small on purpose, so a few
ground rules keep it coherent.

## Ground rules

1. **The intent engine stays deterministic and offline.** No LLM calls, no network lookups, no
   telemetry. New phrases belong in `IntentParser` / `AppAliases`, with tests.
2. **No new permissions without discussion.** See [SECURITY.md](SECURITY.md) for the current scope. A change that adds
   a permission needs a strong justification in the issue first.
3. **Failures are values, not crashes.** Follow the `ExecutionResult` pattern in
   `execution/ActionExecutor.kt`.
4. **Keep the launcher contract.** Back must never exit the Home activity, and Home must return to
   a clean question.

## Development setup

Requirements:

- JDK 17
- Android SDK with platform 35 and build-tools 35.0.0
- An emulator or device on Android 10+ (API 29+)

Create `local.properties` with your SDK path:

```properties
sdk.dir=/path/to/android-sdk
```

Build and test:

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

On Windows use `gradlew.bat`.

## Project layout

| Path | Contents |
| --- | --- |
| `intent/` | Pure Kotlin parsing — no Android imports allowed |
| `apps/` | PackageManager discovery, matching, launching |
| `execution/` | Intent → action, typed results |
| `launcher/` | Home role APIs |
| `voice/` | Optional speech and planning, separate from the deterministic parser. Require review before executing a proposal. |
| `ui/` | Compose screen, view model, theme |
| `app/src/test/` | JVM unit tests |

## Making a change

1. Open an issue for anything larger than a typo or a small fix.
2. Fork, then branch from `main`:
   `feat/app-icons`, `fix/back-exits`, `docs/readme`.
3. Keep commits in [Conventional Commits](https://www.conventionalcommits.org/) style:
   `feat: show app icons on suggestions`, `fix: keep role notice after cancel`.
4. Add or update unit tests for parser and matching changes.
5. Run `./gradlew testDebugUnitTest assembleDebug` before opening the PR.

## Pull request checklist

- [ ] Build and unit tests pass.
- [ ] Parser behaviour is covered by a test (including the negative case).
- [ ] No new permissions, network calls, or background services.
- [ ] Back/Home behaviour still matches the launcher contract.
- [ ] README or CHANGELOG updated when user-visible behaviour changes.

## Reporting bugs

Use the issue template and include:

- device and Android version,
- the exact text you typed,
- what you expected versus what happened,
- `adb logcat` output if the app crashed.

Security issues should not be filed publicly — see [SECURITY.md](SECURITY.md).
