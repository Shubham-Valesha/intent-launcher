<p align="center">
  <img src="docs/banner.svg" alt="Intent Launcher — type what you want to do. It opens." width="100%">
</p>

<p align="center">
  <a href="https://github.com/Shubham-Valesha/intent-launcher/actions/workflows/android.yml"><img alt="Build status" src="https://github.com/Shubham-Valesha/intent-launcher/actions/workflows/android.yml/badge.svg"></a>
  <img alt="Android 10+" src="https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin 2.0" src="https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white">
  <img alt="MIT license" src="https://img.shields.io/badge/license-MIT-D8FF63">
</p>

<p align="center">
  <b>Your phone has an app drawer. You have an intention.</b><br>
  Intent Launcher replaces icon hunting with one question:<br>
  <i>“What did you unlock your phone to do?”</i>
</p>

<p align="center">
  <a href="#install"><b>Install</b></a> ·
  <a href="#how-it-works"><b>How it works</b></a> ·
  <a href="#build-from-source"><b>Build</b></a> ·
  <a href="#roadmap"><b>Roadmap</b></a>
</p>

---

## The idea

Android home screens are filing cabinets: pages of icons, folders, and widgets. But you rarely
wake your phone to *browse apps* — you wake it to **do one thing**. Open WhatsApp. Take a photo.
Find out whether that restaurant is open.

Intent Launcher is a home screen built around that moment. Type the intention in plain English and
it either opens the right app or runs a Google search. No app drawer, no cloud AI, no account,
no waiting.

<p align="center">
  <img src="docs/demo.gif" width="300" alt="Typing open youtube music into Intent Launcher, tapping Continue, and YouTube Music opening">
</p>
<p align="center"><sub>Type it. It opens — no app drawer, no icons to hunt.</sub></p>

<p align="center">
  <img src="docs/screenshots/home.png" width="255" alt="Intent Launcher home screen with the question What's your intention and four suggestion chips">
  &nbsp;&nbsp;
  <img src="docs/screenshots/unknown.png" width="255" alt="An unclear request stays on the launcher and offers Search Google instead">
</p>
<p align="center"><sub>The launcher · an unclear request</sub></p>

## What you can type

| You type | What happens |
| --- | --- |
| `Open YouTube` | Launches YouTube |
| `open whatsapp` | Launches WhatsApp — case, articles, and “please” don’t matter |
| `Take a photo` | Opens the camera (falls back to the system camera intent) |
| `Search for AI news` | Opens Google with `q=AI news` in your default browser |
| `google best restaurants in Surat` | Encoded Google search for `best restaurants in Surat` |
| `I want to watch YouTube` | Understands the intent, launches YouTube |
| `open youtube music` | Multi-word app names resolve too — launches YouTube Music |
| `write a poem about rain` | No app can write a poem, so it searches Google for those exact words |
| `what is a black hole?` | Questions go straight to the web instead of dead-ending |
| `best restaurants in Surat` | Research phrases search for what you typed |
| `open an app you don't have` | Offers **Get it on Play Store** and **Search Google instead** |
| `open music` | If several music apps are installed, asks which one instead of guessing |

The engine is deliberately deterministic. It understands open verbs (`open`, `launch`, `start`,
`watch`, `go to`), search verbs (`search`, `google`, `find`, `look up`), camera phrases, polite
openers (`please`, `i need`, `i wanna`, …), and a curated alias table. Requests that only the web
can satisfy — questions, writing, research — become a search for your exact words, so a clear
intention never gets a shrug. Only genuinely ambiguous input resolves to **UNKNOWN**, and even then
it never launches a random app.

App matching is confidence-aware. A clear name (`WhatsApp`, `youtube music`) is an exact match and
opens instantly. A reliable partial name (`whatsa`) is a single match. A generic word (`music`) that
fits several installed apps becomes an **Ambiguous** result: the launcher shows the real apps with
their icons and waits for one tap. Loose guesses never launch anything.

## Memory (opt-in)

Turn on **Settings → Remember recent actions** and the empty state gains up to five **RECENT**
destinations and the three most-used apps. It is off by default, and the records it keeps are
deliberately minimal: destination kind, package name (or `google_search`), display label, use count,
and last-used time. **Typed intentions and search queries are never stored**, there is no cloud
sync, and the whole store lives in one local DataStore file that is never backed up.

**Clear recent history** removes recency but keeps how often you use an app; **Clear all stored
history** removes everything. Turning memory off hides saved history without deleting it, so you can
turn it back on or clear it explicitly.

## Why it feels different

- **Intention, not navigation.** One field, always focused, ready before your thumb reaches the screen.
- **100% on-device.** No LLM API, no backend, no analytics, no accounts. Airplane mode changes nothing.
- **No permissions.** The manifest requests zero runtime permissions and does not use
  `QUERY_ALL_PACKAGES`.
- **Instant and predictable.** Pure Kotlin rules instead of network round-trips; the same input always
  produces the same intent.
- **Respects the Home contract.** Back never exits the launcher, pressing Home returns to a clean
  question, and role cancellation degrades to a clear setup notice instead of a dead screen.
- **Fails honestly.** Missing app? Unclear request? You get a useful message plus a working way
  forward — **Get it on Play Store** or **Search Google instead** — never a dead end and never an
  unrelated launch.
- **Asks instead of guessing.** When a word fits several apps, you see the matches with their real
  icons and pick one. The launcher never silently chooses for you.

## How it works

```mermaid
flowchart LR
    A["Intention text"] --> B["IntentParser<br/>deterministic rules"]
    B -->|OPEN_APPLICATION| C["AppResolver<br/>confidence-aware match"]
    B -->|WEB_SEARCH| D["Google search URL<br/>properly encoded"]
    B -->|UNKNOWN| E["Feedback panel<br/>+ recovery actions"]
    C -->|Exact / Single| F["Launch app"]
    C -->|Ambiguous| G["Choose an app<br/>icons + tap"]
    C -->|NotFound| E
    E -->|tap| D
    F --> H["Optional memory<br/>recent + frequent"]
```

| Module | Responsibility |
| --- | --- |
| `intent/` | Pure Kotlin parser, normaliser, and typed `LauncherIntent` |
| `apps/` | PackageManager discovery, alias table, confidence-aware `AppResolver`, launching |
| `execution/` | `ActionValidator` + pure `ActionExecutor`, typed `ExecutionResult`, URL builders |
| `memory/` | Opt-in DataStore memory, pure `MemoryPolicy`, opaque `MemoryCodec` |
| `launcher/` | `RoleManager.ROLE_HOME`, settings fallback, role status |
| `ui/` | Compose screen, view model, icons, suggestions, settings, dark Material 3 theme |

Resolution is tiered rather than a single fuzzy score: alias and exact label/package matches are
definitive, prefix and full-token matches are reliable when unique, and weak partial matches never
launch. The margin between the top two candidates decides ambiguity, so `WhatsApp` stays a clean
match even with `WhatsApp Business` installed.

## Install

### Download the APK

1. Open the [latest release](https://github.com/Shubham-Valesha/intent-launcher/releases/latest).
2. Download `intent-launcher-3.0.apk`.
3. Sideload it (the file manager will ask you to allow installs from that app), or:

```bash
adb install -r intent-launcher-3.0.apk
```

> **Version 3.0** (versionCode 5) requires **Android 10 (API 29)** or newer. Published release APKs
> are signed with a maintainer release key. Builds produced locally without the
> `INTENT_LAUNCHER_RELEASE_*` signing variables are unsigned verification builds, not installable
> release packages. See [CHANGELOG.md](CHANGELOG.md) for release notes.

### Make it your Home app

Open **Intent Launcher** once and either:

- tap **Set as Home app** and confirm the system prompt, or
- go to **Settings → Apps → Default apps → Home app → Intent Launcher**.

Once the role is held, press Home. That’s the whole setup — no account, no onboarding wizard.
If you cancel the system prompt, the launcher stays usable and shows a direct link back to setup.

## Build from source

**Requirements:** JDK 17, Android SDK with platform 35 and build-tools 35.0.0. Point
`local.properties` at the SDK (`sdk.dir=/path/to/android-sdk`).

```bash
git clone https://github.com/Shubham-Valesha/intent-launcher.git
cd intent-launcher

./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # JVM tests, no device needed
```

On Windows use `gradlew.bat`. The project uses Gradle 8.9 (wrapper included), AGP 8.7.3,
Kotlin 2.0.21, and the Compose BOM 2024.12.01.

### Release builds and signing

Release builds enable R8 and resource shrinking. Signing credentials are read only from the build
environment, so no keystore or password ever enters the repository:

```bash
export INTENT_LAUNCHER_RELEASE_STORE_FILE=/secure/path/intent-launcher-release.jks
export INTENT_LAUNCHER_RELEASE_STORE_PASSWORD=...
export INTENT_LAUNCHER_RELEASE_KEY_ALIAS=...
export INTENT_LAUNCHER_RELEASE_KEY_PASSWORD=...

./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk
```

All four variables must be supplied together; a partial configuration fails the build with the
missing variable names. Without them, `assembleRelease` still builds an unsigned APK for R8 and
packaging verification. The deobfuscation mapping is written to
`app/build/outputs/mapping/release/mapping.txt`.

### Test on a device

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.intentlauncher.app/.MainActivity
./gradlew connectedDebugAndroidTest   # 11 Compose UI tests on the connected device
```

## Privacy

Intent Launcher has **no `INTERNET` permission**, no analytics SDK, no crash reporter, no
`allowBackup`, and no background services. Intentions are parsed locally and only kept in memory.
An optional memory feature stores **destinations, not sentences**: package name, label, count, and
timestamp in a single local DataStore file. Search queries are never written to disk, and clearing
history removes them. A web search is handed to your default browser as a normal Google URL — the app
itself never talks to the network.

Package visibility is limited to launchable apps, Home handlers, HTTPS and Play Store viewers, and
camera intents through the manifest’s `<queries>` element. See [SECURITY.md](SECURITY.md) for the
full model.

## Testing and quality

- **124 JVM unit tests** cover parsing, normalisation, politeness stripping, filler-only input,
  camera phrases, search extraction, the web-request tier, app resolution tiers and ambiguity
  (including the Google Photos and Google Calendar aliases), execution outcomes, URL encoding,
  memory policy/codec privacy, and suggestion filtering.
- **11 Compose instrumentation tests** run on a device: main screen, ambiguous candidate selection,
  empty/recent history, memory-off hiding, settings entry, the settings controls, the clear-all
  confirmation (cancel and confirm paths), and caret placement after chip prefill.
- **On-device verification** on a Nothing Phone 2 (Android 16 / API 36) plus Android 10 (API 29)
  and Android 12 (API 31) emulators: the 3.0 home screen with real icons, default-browser routing,
  Photos/Gallery resolution and missing-app recovery, Settings focus restoration, WhatsApp, YouTube,
  movie searches, Weather ambiguity, Back/Home behaviour, lock/unlock, the Home role surviving an
  in-place update, the landscape two-pane layout in portrait and landscape, keyboard-open usability,
  encoded searches, questions and writing requests, rotation, and the role setup/cancel flow.
  Ambiguity selection, the memory states, and clear-all confirmation are covered by the
  instrumentation tests.
- **GitHub Actions** runs the unit tests and lint, then builds the debug and R8 release APKs on every
  push and pull request.
- The remaining lint notices are dependency-update warnings (Android Gradle Plugin, Compose BOM and
  DataStore) retained for compatibility; `lintDebug` reports zero errors and no code warnings.

## Project structure

```
app/src/main/java/com/intentlauncher/app/
  MainActivity.kt              Home activity, role request, Back/Home behaviour
  ui/                          Compose screen, view model, icons, suggestions, settings, theme
  intent/                      IntentParser, TextNormalizer, LauncherIntent
  apps/                        AppResolver, AppRepository, AppAliases, InstalledApp
  execution/                   ActionValidator, ActionExecutor, ExecutionResult, ActionLauncher
  memory/                      LauncherMemory, MemoryPolicy, MemoryCodec, DataStore store
  launcher/                    LauncherRoleManager (ROLE_HOME)
app/src/test/                  Pure JVM unit tests (124)
app/src/androidTest/           Compose UI tests (11)
docs/                          Banner, demo GIF, and real device screenshots
```

## Roadmap

- [x] **0.1** — deterministic parser, app launch, Google search, Home role, fallbacks, tests
- [x] **0.1.1** — web-request tier (questions, writing, research) and Play Store recovery
- [x] **0.2** — confidence-aware resolution, icons, opt-in recent/frequent memory, settings
- [x] **3.0** — hardened browser/app matching, Photos/Gallery routing, focus and lifecycle fixes
- [ ] Compound commands (“message Mom on WhatsApp”) with clear disambiguation
- [ ] Localisation beyond English
- [ ] Optional light theme / dynamic color

Have a different idea for the next version? Open an issue — the roadmap is intentionally short.

## Contributing

Issues and pull requests are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) first; it
covers the branch/commit conventions, how to run tests, and the rule that the intent engine stays
deterministic and offline. By participating you agree to the
[Code of Conduct](CODE_OF_CONDUCT.md).

## License

[MIT](LICENSE) © 2026 Shubham Valesha

---

<p align="center"><sub>Built with Kotlin and Jetpack Compose. Runs on-device. No cloud AI.</sub></p>
