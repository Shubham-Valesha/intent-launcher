<p align="center">
  <img src="docs/banner.svg" alt="Intent Launcher — type what you want to do. It opens." width="100%">
</p>

<p align="center">
  <a href="https://github.com/Shubham-Valesha/intent-launcher/actions/workflows/android.yml"><img alt="Android CI" src="https://github.com/Shubham-Valesha/intent-launcher/actions/workflows/android.yml/badge.svg?branch=main"></a>
  <img alt="Release 3.2" src="https://img.shields.io/badge/release-3.2-brightgreen?style=for-the-badge">
  <img alt="223 JVM tests passing" src="https://img.shields.io/badge/tests-223%20passing-brightgreen?style=for-the-badge">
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
  <a href="#install"><b>Install 3.2</b></a> ·
  <a href="#what-can-you-type"><b>Try it</b></a> ·
  <a href="#whats-new-in-32"><b>What's new</b></a> ·
  <a href="#how-it-works"><b>How it works</b></a> ·
  <a href="#build-from-source"><b>Build</b></a>
</p>

---

## The idea

Android home screens are filing cabinets: pages of icons, folders, and widgets. But you rarely
wake your phone to *browse apps* — you wake it to **do one thing**. Open WhatsApp. Take a photo.
Find out whether that restaurant is open.

Intent Launcher is a home screen built around that moment. Type the intention in plain English and
it opens the right app, runs a Google search, calculates the answer locally, or prepares a timer,
alarm, map lookup, note, or reminder for the right Android app. No app drawer, no cloud AI, no
account, no waiting.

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
| 🛡️ **No runtime permissions** | The manifest requests zero runtime permissions, declares only Android's normal `SET_ALARM` hand-off permission, and does not use `QUERY_ALL_PACKAGES`. |
| 🎯 **Confidence-aware matching** | Clear names open instantly. Reliable partial names resolve safely. Ambiguous words show the real matching apps and wait for one tap. |
| 🧭 **Respects the Home contract** | Back never exits the launcher, Home returns to a clean question, and cancelling the role prompt keeps a clear setup path. |

## What's new in 3.2

**Version 3.2** (`versionCode 7`) adds everyday Android hand-offs on top of the 3.1 Action Engine.
Everything stays deterministic, offline, and free of runtime permissions.

| Area | 3.2 improvement |
| --- | --- |
| **Timers** | `Set a timer for 15 minutes` validates seconds, minutes, and hours up to **24 hours (86,400 s)** and hands `AlarmClock.ACTION_SET_TIMER` with `EXTRA_LENGTH` and optional `EXTRA_MESSAGE` to your clock app, never with `EXTRA_SKIP_UI`. |
| **Alarms** | `Set an alarm for 7 AM` validates explicit AM/PM or 24-hour times and hands `AlarmClock.ACTION_SET_ALARM` with `EXTRA_HOUR`, `EXTRA_MINUTES`, and optional `EXTRA_MESSAGE`. Bare hours ask for AM/PM; no date or repeat pattern is invented. |
| **Maps** | `Navigate to Surat railway station` opens `ACTION_VIEW` with an encoded `geo:0,0?q=…` URI. No coordinates, geocoding, or location permission are used. Multiple handlers show the system chooser; Google Maps is never silently forced. |
| **Notes (preview + confirm)** | `Save a note about Android development` shows a **NOTE PREVIEW** and, only after **Share note**, opens the system chooser with `Intent.ACTION_SEND` (`text/plain`, `EXTRA_SUBJECT` title, `EXTRA_TEXT` body). This path was verified to prefill Google Keep's share receiver; no package is forced and other receivers may interpret the fields differently. Feedback never claims the note was transferred or saved. |
| **Reminders (preview + confirm)** | `Remind me to call Mom tomorrow at 5 PM` shows **REMINDER DETAILS** with the interpreted date/time and sends `Intent.ACTION_CREATE_REMINDER` with `EXTRA_TITLE`, optional `EXTRA_TEXT`, and `EXTRA_TIME` on Android 11 (API 30+). Supports 24-hour times, month-name dates, `DD/MM` dates, and explicit years; ambiguous wording is rejected instead of guessed. Confirmation rechecks the planned timestamp and asks for a new time if it expired. No background scheduler is used. |
| **Honest hand-offs** | `HANDED_OFF` status distinguishes "opened the receiving app or chooser" from confirmed execution. Failures (no handler, security denial, activity not found, failed start) return safe explanations and recovery actions. |
| **Coverage** | **223 JVM tests** and **35 instrumentation tests** cover parsing/precedence, date/time parsing, validation/limits, rollovers/leap days/timezones, preview-expiry revalidation, API guards at 29/30/31/33/34/36, intent extras/URIs, handlers, confirmation gating, no payload memory persistence, previews, Back/Home lifecycle, and fake-dispatcher execution. All 35 instrumentation tests pass on a Nothing Phone 2 (Android 16 / API 36). |

See [CHANGELOG.md](CHANGELOG.md) for the complete 3.2 release notes, including API limitations.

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
| `What is 18% of 5000?` | Calculates locally: **900**. |
| `Add 18% to 5000` | Percentage increase: **5,900**. `Subtract 18% from 5000` returns **4,100**. |
| `Calculate 18% GST on 5000` | Shows **Tax (18%): 900** and **Total (incl. GST): 5,900**, stating that 5,000 is treated as before tax (GST exclusive). |
| `What is (10 + 5) * 2?` | Local arithmetic with parentheses: **30**. |
| `best calculator app` | Still a Google search, not a calculation. |
| `Set a timer for 15 minutes` | Opens your clock app with a 15-minute timer; confirm it there to start it. Optional: `called Tea`. Maximum 24 hours. |
| `Set an alarm for 7 AM` | Opens your clock app with a 7:00 AM alarm; confirm it there to save it. Bare `7` asks for AM/PM. |
| `Navigate to Surat railway station` | Opens Maps with `geo:0,0?q=Surat%20railway%20station` (or a chooser if several map apps exist). |
| `Save a note about Android development` | Shows a **NOTE PREVIEW**; after you tap **Share note**, opens the system share chooser with the note as `text/plain`. |
| `Remind me to call Mom tomorrow at 5 PM` | Shows **REMINDER DETAILS** with the interpreted time; after you tap **Open in reminders app**, sends the reminder on Android 11+. |
| `Remind me to call Mom 25 December at 18:30` | Shows **REMINDER DETAILS** for `25 December <year> at 6:30 PM`; yearless dates use their next occurrence and the preview shows the year. |
| `Remind me to call Mom 25/12/2026 at 09:15` | Numeric dates use **DD/MM** (day first), not MM/DD. Malformed months/days or non-four-digit years are rejected. |
| `Remind me to call Mom tomorrow` | Asks what time tomorrow instead of guessing a time. |
| `Search for a timer app` · `Search for notes apps` | Still Google searches — keyword mentions never hijack search or app launch. |
| `Open Google Maps` · `Open my reminders app` | Still app launches. `Navigate to Google Maps` is a map lookup for the destination text "Google Maps". |

Everyday actions follow these platform rules:

- **Timers/alarms** hand off through `AlarmClock.ACTION_SET_TIMER` / `ACTION_SET_ALARM` without
  `EXTRA_SKIP_UI`; the receiving clock app still shows its confirmation UI. The manifest declares
  the normal install-time `com.android.alarm.permission.SET_ALARM` permission for these hand-offs.
- **Maps** uses `Intent.ACTION_VIEW` with `geo:0,0?q=<encoded destination>`, built with Android
  `Uri.Builder` helpers. It never fabricates coordinates or uses current location. A Google-specific
  URI is used only when you explicitly say e.g. `Navigate to Surat in Google Maps`. Feedback reads
  **Opening `<destination>` in Maps.** and does not claim navigation has started.
- **Notes** uses `Intent.ACTION_SEND` with MIME type `text/plain`, `EXTRA_SUBJECT` for the title,
  and `EXTRA_TEXT` for the body. With multiple share targets the system chooser lets you pick the
  receiving app; no package is forced. This path was verified on a physical device to prefill
  Google Keep's share receiver with the previewed title and body. Other receivers may present or
  ignore fields differently, so feedback asks you to pick an app and save there, and never claims
  the note was transferred or saved.
- **Reminders** requires Android 11 (API 30+) for `Intent.ACTION_CREATE_REMINDER` with
  `EXTRA_TITLE`, optional `EXTRA_TEXT`, and optional `EXTRA_TIME`. Supported times include relative
  durations (`in 30 minutes`), relative days (`today at 6 PM`, `tomorrow at 18:30`), and explicit
  calendar dates (`25 December at 9 AM`, `25/12 at 18:30`, `25/12/2026 at 09:15`,
  `25 December 2026 at 6:30 PM`). **Numeric dates use the documented DD/MM convention** (25/12 is
  25 December); invalid days/months and non-four-digit years are rejected rather than reinterpreted.
  A date without a year resolves to its next occurrence and the preview shows the full interpreted
  date and time; explicit past dates and past times today are rejected. Bare `tomorrow`, bare
  `at 5 PM`, and weekday wording ask for clarification. Before dispatch, confirmation revalidates
  the planned timestamp against the current clock; if the preview expired, nothing is sent and you
  are asked to choose a new time while the original reminder text stays in the input field. API 29
  explains the limit. Intent Launcher has no background scheduler and does not claim the reminder
  is scheduled until you save it in the app.

Calculator requests support addition, subtraction, multiplication, division, parentheses, decimals,
and unary negatives. GST wording that does not state whether the amount includes or excludes tax
is rejected with a request to clarify rather than guessed. Results appear in a compact card with a
**Copy result** action, and calculations are never opened in another app or saved to memory.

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
| **Scoped package visibility** | `<queries>` is limited to launchable apps, Home handlers, HTTPS and Play Store viewers, `geo`/`google.navigation` map links, `SET_TIMER`/`SET_ALARM` hand-offs, `SEND` with `text/plain` note sharing, `CREATE_REMINDER` hand-offs, and camera intents. `QUERY_ALL_PACKAGES` is not used. |
| **Explicit local actions** | App launch, camera fallback, browser VIEW, local calculation, timer/alarm hand-offs, maps lookup, and previewed/confirmed note and reminder hand-offs are performed. The receiving app still confirms/saves; failures return as values, not crashes. |

### Memory (opt-in)

Turn on **Settings → Remember recent actions** and the empty state gains up to five **RECENT**
destinations and the three most-used apps. It is off by default, and the records it keeps are
deliberately minimal: destination kind, package name (or `google_search`), display label, use count,
and last-used time. **Typed intentions and search queries are never stored**, there is no cloud
sync, and the whole store lives in one local DataStore file that is never backed up.

**Clear recent history** removes recency but keeps how often you use an app; **Clear all stored
history** removes everything. Turning memory off hides saved history without deleting it, so you can
turn it back on or clear it explicitly. Local calculations and 3.2 hand-offs have no remembered
destination, so calculation input/results, note title/body, reminder text/time, timer/alarm labels,
and map destinations are never recorded.

Read the full model in [SECURITY.md](SECURITY.md).

## How it works

```mermaid
flowchart LR
    A["What's your intention?"] --> B["IntentParser<br/>deterministic rules"]
    B --> P["ActionPlanner<br/>validate + typed ActionPlan"]
    P -->|OPEN_APPLICATION| C["ActionRegistry + app handler<br/>pure destination resolution"]
    P -->|WEB_SEARCH| D["ActionRegistry + search handler<br/>encoded Google URL"]
    P -->|CALCULATE| K["ActionRegistry + calculator<br/>bounded local evaluator"]
    P -->|TIMER / ALARM / MAPS| Q["Platform handler + intent builder<br/>resolve, then hand off"]
    P -->|NOTE / REMINDER| V["Preview + explicit confirmation<br/>in FeedbackPanel"]
    V -->|Confirm| Q
    Q -->|Handed off| O["Honest feedback<br/>never remembered"]
    Q -->|No handler / denied / failed| E
    P -->|UNKNOWN / INVALID / UNSUPPORTED API| E["Feedback panel<br/>+ recovery actions"]
    C -->|Exact / Single| F["Launch app"]
    C -->|Ambiguous| G["Choose an app<br/>real icons + tap"]
    C -->|NotFound| E
    K --> R["Result card<br/>+ Copy result"]
    E -->|Search Google| D
    F --> H["Optional local memory<br/>recent + frequent"]
    D --> H
```

| Module | Responsibility |
| --- | --- |
| `intent/` | Pure Kotlin parser, normaliser, duration/time parsers, anchored everyday-action detector, typed `LauncherIntent` |
| `action/` | Typed `ActionPlan`, `ActionPlanner`, `ActionRegistry`, confirmation gate, independent action handlers under `handlers/` |
| `calculator/` | Bounded expression parser, local interpreter, `BigDecimal` engine, number formatting |
| `apps/` | PackageManager discovery, alias table, confidence-aware `AppResolver`, browser resolution, launching |
| `execution/` | `ActionValidator` + `ActionExecutor`, typed `ExecutionResult`, URL builders, pure `PlatformIntentBuilder`, injectable `PlatformDispatcher` / `AndroidPlatformDispatcher` |
| `memory/` | Opt-in DataStore memory, pure `MemoryPolicy`, opaque `MemoryCodec` |
| `launcher/` | `RoleManager.ROLE_HOME`, settings fallback, role status |
| `ui/` | Compose screen, view model, preview/confirmation card, icons, suggestions, settings, dark Material 3 theme |

The pipeline is deliberately simple: `IntentParser` → `ActionPlanner` validates and builds a typed
plan → `ActionRegistry` routes the plan to one independent handler (app launch, web search, local
calculator, or an everyday platform handler) → destination resolution/intent construction/execution
→ typed `ExecutionResult` → Compose presentation. Notes and reminders stop at
`NeedsConfirmation` until the user taps the explicit confirmation button; `executeConfirmed` then
runs the same handler and reports `HandedOff` rather than claiming the external app completed the
save. Resolution is tiered rather than a single fuzzy score: alias and exact label/package matches
are definitive, prefix and full-token matches are reliable when unique, and weak partial matches
never launch. The margin between the top two candidates decides ambiguity, so `WhatsApp` stays a
clean match even with `WhatsApp Business` installed. Invalid or ambiguous input is rejected during
planning and can never reach an executor.

## Install

### Download the APK

1. Open the [latest release](https://github.com/Shubham-Valesha/intent-launcher/releases/latest).
2. Download `intent-launcher-3.2.apk`.
3. Sideload it (the file manager will ask you to allow installs from that app), or:

```bash
adb install -r intent-launcher-3.2.apk
```

> **Version 3.2** (`versionCode 7`) requires **Android 10 (API 29)** or newer. Notes share via
> `ACTION_SEND` on all supported versions; reminders require Android 11 (API 30+) and older
> versions get an honest explanation and fallback. Release signing credentials are supplied only
> through `INTENT_LAUNCHER_RELEASE_*` environment variables; no keystore or permanent release key
> is stored in the repository. Builds produced locally without those variables are unsigned
> verification builds, not installable release packages. See [CHANGELOG.md](CHANGELOG.md) for
> release notes.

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
./gradlew testDebugUnitTest    # 223 JVM tests, no device needed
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

./gradlew assembleRelease      # signed APK under app/build/outputs/apk/release/
```

All four variables must be supplied together; a partial configuration fails the build with the
missing variable names. Without them, `assembleRelease` still builds an unsigned APK for R8 and
packaging verification at `app/build/outputs/apk/release/app-release-unsigned.apk`. The
deobfuscation mapping is written to `app/build/outputs/mapping/release/mapping.txt`.

### Test on a device

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.intentlauncher.app/.MainActivity
./gradlew connectedDebugAndroidTest   # 35 UI/executor instrumentation tests on the connected device
```

## Testing and quality

| Check | Result | Coverage |
| --- | --- | --- |
| **JVM unit tests** | **223 passing** | Parsing, normalisation, politeness stripping, filler-only input, camera phrases, search extraction, web-request tier, app resolution tiers and ambiguity, Photos/Gallery routing, browser selection, Watched/search precedence, Action Engine planning/registry/policy, calculator parser precedence, arithmetic, decimal/percentage semantics, GST basis interpretations, safe failure and bounds, URL encoding, memory policy/codec privacy, suggestion filtering, duration/time parsing, reminder ambiguity, 24-hour/month-name/DD-MM dates, rollovers/leap days/timezones, expired preview revalidation, 3.2 parser precedence, validation/limits, API guards (29/30/31/33/34/36), `ACTION_SEND` note extras, intent extras/URIs, handler outcomes, confirmation gating, and no-payload memory checks. |
| **Instrumentation** | **35 passing on device** | 14 `IntentScreenTest` + 6 `CalculatorScreenTest` + 8 `EverydayActionScreenTest` UI tests (timer/alarm/maps feedback, note preview/share, reminder details/no-time, cancel, note failure fallback) + 4 real-ViewModel Back/Home/confirmation/expiry tests + 3 fake-dispatcher `EverydayActionExecutorInstrumentedTest` executor tests. All 35 pass on a Nothing Phone 2 (Android 16 / API 36). |
| **Android lint** | **Clean** | `lintDebug` reports zero errors and 30 dependency-update warnings retained for compatibility. |
| **GitHub Actions** | **Passing** | Runs `testDebugUnitTest`, `lintDebug`, `assembleDebug`, and `assembleRelease` on every push and pull request. |

**On-device verification:** 3.2 was verified on a Nothing Phone 2 (Android 16 / API 36). All 35
instrumentation tests passed via `connectedDebugAndroidTest`. The 3.2 debug build
(`versionName 3.2`, `versionCode 7`) was installed and launched on the device; manual checks
covered calculator, app launch, Google search, timer/alarm/maps hand-offs, note share preview and
Google Keep `ACTION_SEND` title/body prefill, reminder details, Back/Home behaviour, and logcat
crash inspection. `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest`,
and minified `assembleRelease` build successfully. The merged manifest declares only
`com.android.alarm.permission.SET_ALARM` as an added normal permission with scoped `<queries>`
entries; it still has no `INTERNET`, no `QUERY_ALL_PACKAGES`, and no
location/contacts/storage permissions. API 29/30/31/33/34 runtime testing was not repeated for
3.2 because no emulator was available; those levels are covered by JVM API-guard tests at
29/30/31/33/34/36 and the minSdk 29 baseline rather than a new emulator rerun.

## Project structure

```text
app/src/main/java/com/intentlauncher/app/
  MainActivity.kt              Home activity, role request, Back/Home behaviour
  ui/                          Compose screen, view model, icons, suggestions, settings, theme
  intent/                      IntentParser, EverydayActionParser, DurationParser, TimeOfDayParser, LauncherIntent
  action/                      ActionPlan, ActionPlanner, ActionRegistry, handlers/ (5 everyday handlers)
  calculator/                  Bounded parser, interpreter, BigDecimal engine, formatting
  apps/                        AppResolver, AppRepository, AppAliases, InstalledApp
  execution/                   ActionValidator, ActionExecutor, ExecutionResult, PlatformActions, AndroidPlatformDispatcher, ActionLauncher
  memory/                      LauncherMemory, MemoryPolicy, MemoryCodec, DataStore store
  launcher/                    LauncherRoleManager (ROLE_HOME)
app/src/test/                  Pure JVM unit tests (223)
app/src/androidTest/           UI/executor instrumentation tests (35)
docs/                          Banner, demo GIF, and real device screenshots
```

## Roadmap

- [x] **0.1** — deterministic parser, app launch, Google search, Home role, fallbacks, tests
- [x] **0.1.1** — web-request tier (questions, writing, research) and Play Store recovery
- [x] **0.2** — confidence-aware resolution, icons, opt-in recent/frequent memory, settings
- [x] **3.0** — hardened browser/app matching, Photos/Gallery routing, focus and lifecycle fixes
- [x] **3.1** — Action Engine foundation, safe local calculator, percentages and GST, result card
- [x] **3.2** — Timer/alarm/maps hand-offs, previewed notes and reminders, API guards, confirmation gate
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
