<p align="center">
  <img src="docs/banner.svg" alt="Intent Launcher — type what you want to do. It opens." width="100%">
</p>

<p align="center">
  <a href="https://github.com/Shubham-Valesha/intent-launcher/actions/workflows/android.yml"><img alt="Android CI" src="https://github.com/Shubham-Valesha/intent-launcher/actions/workflows/android.yml/badge.svg?branch=main"></a>
  <img alt="Release 3.0" src="https://img.shields.io/badge/release-3.0-brightgreen?style=for-the-badge">
  <img alt="124 JVM tests passing" src="https://img.shields.io/badge/tests-124%20passing-brightgreen?style=for-the-badge">
  <img alt="Android 10+" src="https://img.shields.io/badge/Android-10%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white">
  <img alt="Kotlin 2.0" src="https://img.shields.io/badge/Kotlin-2.0-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose Material 3" src="https://img.shields.io/badge/Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white">
  <img alt="MIT license" src="https://img.shields.io/badge/license-MIT-blue?style=for-the-badge">
</p>

<p align="center">
  <b>Your phone has an app drawer. You have an intention.</b><br>
  Intent Launcher replaces icon hunting with one focused question:<br>
  <i>“What did you unlock your phone to do?”</i>
</p>

<p align="center">
  <code>100% on-device</code> · <code>zero runtime permissions</code> · <code>no cloud AI</code> · <code>no accounts</code>
</p>

<p align="center">
  <a href="#install"><b>Install 3.0</b></a> ·
  <a href="#what-can-you-type"><b>Try it</b></a> ·
  <a href="#whats-new-in-30"><b>What's new</b></a> ·
  <a href="#how-it-works"><b>How it works</b></a> ·
  <a href="#build-from-source"><b>Build</b></a>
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
<p align="center"><sub><b>Type it. It opens.</b> No app drawer, no icons to hunt.</sub></p>

<p align="center">
  <img src="docs/screenshots/home.png" width="280" alt="Intent Launcher home screen with the question What's your intention and four suggestion chips">
  &nbsp;&nbsp;
  <img src="docs/screenshots/unknown.png" width="280" alt="An unclear request stays on the launcher and offers Search Google instead">
</p>
<p align="center"><sub><b>Home</b> — focused and ready &nbsp;·&nbsp; <b>Recovery</b> — useful next steps, never a dead end</sub></p>

## Why it feels different

| Feature | What it means |
| :---: | --- |
| ⚡ **Intention, not navigation** | One field, always focused, ready before your thumb reaches the screen. |
| 🧠 **Deterministic, not generative** | Pure Kotlin rules instead of network round-trips. The same input always produces the same intent. |
| 🔒 **Local-first by design** | No backend, no analytics, no accounts, no remote LLM. Airplane mode changes nothing about app launches. |
| 🛡️ **No runtime permissions** | The manifest requests zero runtime permissions and does not use `QUERY_ALL_PACKAGES`. |
| 🎯 **Confidence-aware matching** | Clear names open instantly. Reliable partial names resolve safely. Ambiguous words show the real matching apps and wait for one tap. |
| 🧭 **Respects the Home contract** | Back never exits the launcher, Home returns to a clean question, and cancelling the role prompt keeps a clear setup path. |

## What's new in 3.0

**Version 3.0** (`versionCode 5`) is a reliability and device-compatibility release. It keeps the
launcher deterministic and offline while hardening the moments where guesses used to happen.

| Area | 3.0 improvement |
| --- | --- |
| **Browser routing** | `browser`, `web browser`, and `default browser` resolve through the system's default HTTPS/VIEW handler. Multiple handlers without an explicit default now ask instead of silently picking Chrome. |
| **Photos & Gallery** | `photos` opens Google Photos and `gallery` opens Nothing Gallery directly when both are installed. Missing results offer Play Store and web-search recovery. |
| **Camera safety** | Camera fallback uses an exact normalized query set. Phrases that merely contain `camera`, or ask for `photos`, never fall back to the camera. |
| **Safer matching** | Requests that only start with a shorter installed label — such as `phonepe` when only Phone is installed — never launch the shorter app. Alias and package-name matching are more precise. |
| **Focus & lifecycle** | Closing Settings via Done or Back restores input focus and the keyboard. Installed apps refresh when returning Home, and landscape uses display orientation rather than keyboard-squeezed constraints. |
| **Expanded coverage** | **124 JVM unit tests** and **11 Compose instrumentation tests** cover parsing, matching, browser selection, Photos/Gallery routing, watch/search precedence, memory privacy, settings, and caret placement. |

See [CHANGELOG.md](CHANGELOG.md) for the complete 3.0 release notes.

## What can you type

| You type | What happens |
| --- | --- |
| `Open YouTube` | Launches YouTube. |
| `open whatsapp` | Launches WhatsApp — case, articles, and “please” don’t matter. |
| `open youtube music` | Multi-word installed app names resolve precisely. |
| `watch movies` | Opens Watched when installed. `search for movies` still searches the web instead of being hijacked by an alias. |
| `Open browser` | Opens your system default browser. `browser`, `web browser`, and `default browser` all resolve the same way. |
| `open photos` · `open gallery` | Opens Google Photos or Nothing Gallery directly. |
| `Take a photo` | Opens the camera. `open camera scanner` stays an app request instead of falling back to the camera. |
| `Search for AI news` | Opens Google with `q=AI news` in your default browser. |
| `google best restaurants in Surat` | Runs an encoded Google search for `best restaurants in Surat`. |
| `I want to watch YouTube` | Understands the intent and launches YouTube. |
| `write a poem about rain` | No local app can write a poem, so it searches Google for those exact words. |
| `what is a black hole?` | Questions go straight to the web instead of dead-ending. |
| `best restaurants in Surat` | Research-style phrases search for what you typed. |
| `open music` | If several music apps are installed, asks which one instead of guessing. |
| `open an app you don't have` | Offers **Get it on Play Store** and **Search Google instead**. |

The engine understands open verbs (`open`, `launch`, `start`, `watch`, `go to`), search verbs
(`search`, `google`, `find`, `look up`), camera phrases, polite openers (`please`, `i need`,
`i wanna`, …), built-in app aliases, and installed app names. Requests that only the web can
satisfy — questions, writing, research — become a search for your exact words, so a clear intention
never gets a shrug. Anything genuinely ambiguous stays honest and never launches a random app.

App matching is confidence-aware. A clear name (`WhatsApp`, `YouTube Music`) is an exact match and
opens instantly. A reliable partial name (`whatsa`) is a single match. A generic word (`music`) that
fits several installed apps becomes **Ambiguous**: the launcher shows the real apps with their icons
and waits for one tap. Loose guesses never launch anything.

## Privacy

Intent Launcher is local-first by construction, not by policy promise.

| Guarantee | How it works |
| --- | --- |
| **No network access** | The app has no `INTERNET` permission. A web search is handed to your default browser as a normal Google URL — the launcher itself never talks to the network. |
| **No tracking** | No analytics SDK, no crash reporter, no accounts, no remote configuration, and no `allowBackup`. |
| **No background access** | No accessibility service, overlay, device-admin, or background service. |
| **Scoped package visibility** | `<queries>` is limited to launchable apps, Home handlers, HTTPS and Play Store viewers, and camera intents. `QUERY_ALL_PACKAGES` is not used. |
| **Explicit local actions** | Only app launch intents, a camera fallback, and a browser VIEW intent are started. Failures return as values, not crashes. |

### Memory (opt-in)

Turn on **Settings → Remember recent actions** and the empty state gains up to five **RECENT**
destinations and the three most-used apps. It is off by default, and the records it keeps are
deliberately minimal: destination kind, package name (or `google_search`), display label, use count,
and last-used time. **Typed intentions and search queries are never stored**, there is no cloud
sync, and the whole store lives in one local DataStore file that is never backed up.

**Clear recent history** removes recency but keeps how often you use an app; **Clear all stored
history** removes everything. Turning memory off hides saved history without deleting it, so you can
turn it back on or clear it explicitly.

Read the full model in [SECURITY.md](SECURITY.md).

## How it works

```mermaid
flowchart LR
    A["What's your intention?"] --> B["IntentParser<br/>deterministic rules"]
    B -->|OPEN_APPLICATION| C["AppResolver<br/>browser + confidence-aware match"]
    B -->|WEB_SEARCH| D["Google search URL<br/>properly encoded"]
    B -->|UNKNOWN| E["Feedback panel<br/>+ recovery actions"]
    C -->|Exact / Single| F["Launch app"]
    C -->|Ambiguous| G["Choose an app<br/>real icons + tap"]
    C -->|NotFound| E
    E -->|Search Google| D
    F --> H["Optional local memory<br/>recent + frequent"]
```

| Module | Responsibility |
| --- | --- |
| `intent/` | Pure Kotlin parser, normaliser, and typed `LauncherIntent` |
| `apps/` | PackageManager discovery, alias table, confidence-aware `AppResolver`, browser resolution, launching |
| `execution/` | `ActionValidator` + pure `ActionExecutor`, typed `ExecutionResult`, URL builders |
| `memory/` | Opt-in DataStore memory, pure `MemoryPolicy`, opaque `MemoryCodec` |
| `launcher/` | `RoleManager.ROLE_HOME`, settings fallback, role status |
| `ui/` | Compose screen, view model, icons, suggestions, settings, dark Material 3 theme |

The pipeline is deliberately simple: `IntentParser` → `AppResolver` / `AppRepository` →
`ActionValidator` → pure `ActionExecutor` + `ActionLauncher` → `ExecutionResult`. Resolution is
tiered rather than a single fuzzy score: alias and exact label/package matches are definitive, prefix
and full-token matches are reliable when unique, and weak partial matches never launch. The margin
between the top two candidates decides ambiguity, so `WhatsApp` stays a clean match even with
`WhatsApp Business` installed.

## Install

### Download the APK

1. Open the [latest release](https://github.com/Shubham-Valesha/intent-launcher/releases/latest).
2. Download `intent-launcher-3.0.apk`.
3. Sideload it (the file manager will ask you to allow installs from that app), or:

```bash
adb install -r intent-launcher-3.0.apk
```

> **Version 3.0** (`versionCode 5`) requires **Android 10 (API 29)** or newer. Published release APKs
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
./gradlew testDebugUnitTest    # 124 JVM tests, no device needed
./gradlew lintDebug            # Android lint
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

## Testing and quality

| Check | Result | Coverage |
| --- | --- | --- |
| **JVM unit tests** | **124 passing** | Parsing, normalisation, politeness stripping, filler-only input, camera phrases, search extraction, web-request tier, app resolution tiers and ambiguity, Photos/Gallery routing, browser selection, Watched/search precedence, execution outcomes, URL encoding, memory policy/codec privacy, and suggestion filtering. |
| **Compose instrumentation** | **11 tests** | Main screen, ambiguous candidate selection, empty/recent history, memory-off hiding, settings entry, settings controls, clear-all confirmation (cancel and confirm paths), and caret placement after chip prefill. |
| **Android lint** | **Clean** | `lintDebug` reports zero errors and no code warnings; remaining notices are dependency-update warnings for AGP, Compose BOM, and DataStore retained for compatibility. |
| **GitHub Actions** | **Passing** | Runs `testDebugUnitTest`, `lintDebug`, `assembleDebug`, and `assembleRelease` on every push and pull request. |

**On-device verification** on a Nothing Phone 2 (Android 16 / API 36) plus Android 10 (API 29) and
Android 12 (API 31) emulators covered the 3.0 home screen with real icons, default-browser routing,
Photos/Gallery resolution and missing-app recovery, Settings focus restoration, WhatsApp, YouTube,
movie searches, Weather ambiguity, Back/Home behaviour, lock/unlock, the Home role surviving an
in-place update, the landscape two-pane layout in portrait and landscape, keyboard-open usability,
encoded searches, questions and writing requests, rotation, and the role setup/cancel flow.

## Project structure

```text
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

Have a different idea for the next version? [Open an issue](https://github.com/Shubham-Valesha/intent-launcher/issues)
— the roadmap is intentionally short.

## Contributing

Issues and pull requests are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) first; it
covers the branch/commit conventions, how to run tests, and the rule that the intent engine stays
deterministic and offline. By participating you agree to the [Code of Conduct](CODE_OF_CONDUCT.md).

Before opening a pull request:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## License

[MIT](LICENSE) © 2026 Shubham Valesha

---

<p align="center">
  <a href="https://github.com/Shubham-Valesha/intent-launcher/issues">Issues</a> ·
  <a href="CHANGELOG.md">Changelog</a> ·
  <a href="CONTRIBUTING.md">Contributing</a> ·
  <a href="SECURITY.md">Security</a>
</p>

<p align="center">
  <sub>Built with Kotlin and Jetpack Compose. Runs on-device. No cloud AI.</sub>
</p>
