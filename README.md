# Intent Launcher

<p align="center">
  <a href="https://github.com/Shubham-Valesha/intent-launcher/actions/workflows/android.yml"><img alt="Android CI" src="https://github.com/Shubham-Valesha/intent-launcher/actions/workflows/android.yml/badge.svg?branch=main"></a>
  <img alt="Voice preview" src="https://img.shields.io/badge/main-voice%20preview-blue?style=for-the-badge">
  <img alt="248 JVM tests passing" src="https://img.shields.io/badge/tests-248%20passing-brightgreen?style=for-the-badge">
  <img alt="Android 10+" src="https://img.shields.io/badge/Android-10%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white">
  <img alt="Kotlin 2.2" src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose Material 3" src="https://img.shields.io/badge/Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white">
  <img alt="MIT license" src="https://img.shields.io/badge/license-MIT-blue?style=for-the-badge">
</p>

Say **“Hey Intent”**, wait for **Listening**, then ask **“Set brightness to sixty percent.”** Intent Launcher shows the action and waits for you to confirm. You can also tap to speak or type a command.

**[Build the voice preview](#build-from-source)** · [Set up offline speech](#functiongemma-experiment) · [Try typed commands](#what-can-you-type) · [Install the preview](#install) · [Test results](#testing-and-quality)

> The voice and glass UI preview is on `main`. The [latest published APK](https://github.com/Shubham-Valesha/intent-launcher/releases/latest) is v0.2.0. Build from source for voice, widgets and the 3.2 action engine.

## What’s on Home

- Two glass tiles share the blue theme. The battery tile uses Android’s current level and charging state. The year tile has a 19-column grid with a dot for each day, including leap day. Bright dots mark completed days. The count includes today and refreshes at local midnight, after a time zone change and when Home resumes.
- The launcher leaves the clock to Android. The widgets, battery fill and voice state animate as they change.
- The optional **Hey Intent** listener runs on an empty, unlocked launcher screen. Typing or leaving Home releases the microphone. You can try the app before setting it as your default Home.
- Say **“Open Bluetooth settings”** or **“Set media volume to thirty percent.”** Volume, manual brightness, auto-rotation and screen timeout run directly without a separate review dialog. Display changes require Android’s **Modify system settings** access. For protected switches such as Wi-Fi, the launcher opens the relevant Android panel.
- Type **“Calculate 18% GST on 5000 and copy the total.”** Review the tax and total, then tap **Copy total (5900)**. The calculation leaves the clipboard alone until you tap.

## Message someone

Try these by voice or type one and tap **Continue** or **Review message**.

| Request | Next step |
| --- | --- |
| Message Mom on WhatsApp | Choose the right phone number, then review the chat. |
| Message Mom on WhatsApp saying I am on my way | Edit the draft before opening WhatsApp. |
| Open WhatsApp so I can message Rahul | Pick Rahul’s number and optionally write a draft. |
| Message Sam | Choose WhatsApp, WhatsApp Business, or SMS. |
| Message Alex via SMS: Meet at 6? | Review the number and body before opening the SMS composer. |

**Pick one contact** opens Android’s phone-number picker without granting access to the address book. **Find matches** asks for Contacts access. Once granted, the launcher looks up the requested name locally and shows matching names and numbers. Identical numbers are grouped. It waits for your choice even with a single match. You can also enter an international number beginning with `+`.

Check the recipient’s full number and draft, then tap **Open WhatsApp**, **Open WhatsApp Business** or **Open SMS**. The receiving app handles the final **Send** tap. An empty draft opens the conversation for you to type. The launcher never sends messages automatically. If the selected app is missing, the launcher reports the failure and keeps the original request. It never falls back to opening a WhatsApp link in the browser.

Recognized messaging commands bypass FunctionGemma and OpenRouter. Android’s speech service may process speech online when offline mode is disabled. For private messages, type or use offline speech and review the transcript, especially names. Common Vosk spellings of WhatsApp such as “what’s up” or “what sir” stay the channel, not the recipient; an ambiguous merged recipient is rejected instead of guessed. Only one recipient and one app are supported per request.

## FunctionGemma experiment

Build the debug app on a machine with ADB and use a 64-bit Android phone. Set `SERIAL` to the device identifier shown by `adb devices -l`.

```bash
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb -s "$SERIAL" install -r -t app/build/outputs/apk/debug/app-debug.apk
scripts/install-local-model.sh "$SERIAL"
adb -s "$SERIAL" shell am force-stop com.intentlauncher.app
adb -s "$SERIAL" shell am start -n com.intentlauncher.app/.MainActivity
```

The installer downloads the 270M-parameter [FunctionGemma Mobile Actions model](https://huggingface.co/litert-community/functiongemma-mobile-actions_q8_ekv1024.litertlm) separately from the APK and verifies the 284 MB file before and after transfer. See the [Gemma terms](https://ai.google.dev/gemma/terms). This setup uses ADB's debug-only run-as command. Uninstalling the app removes its private model copy.

**Settings → FunctionGemma · Offline** defaults on when this model is installed. Tap to speak, grant microphone access, and wait for **Listening**. English voice capture uses Vosk. The first use downloads its 40 MB model if missing. After both models are installed, recognition and planning work locally. No OpenRouter key is needed. Turning offline mode off restores the speech and cloud options below.

Try “Open WiFi settings”, “Show Surat on the map” or “Set brightness to 60%”. For typed tests, enter a command and tap **Run local command**. **Continue** bypasses the model. Local commands run through FunctionGemma or the local rules directly, without a **Review action** dialog. The launcher checks tool arguments against the request before applying an action. It does not automatically retry in the cloud. Opening an external app can use that app’s network connection.

### Offline checks on a debug device

After setting up both models, install the instrumented tests. Run the ten text prompts with the command below. The test logs only predefined examples under `IntentBenchmark`. The `proposal` field shows the validated model output, and `reviewed` includes any local fallback. These tests never apply a proposed setting.

```sh
adb -s "$SERIAL" install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s "$SERIAL" shell am instrument -w -e class com.intentlauncher.app.voice.LocalAgentDeviceTest com.intentlauncher.app.test/androidx.test.runner.AndroidJUnitRunner
adb -s "$SERIAL" shell logcat -d -s IntentBenchmark:I
```

To check recognition without opening the microphone, use Python with `piper-tts` 1.9.2, FFmpeg, tar and a local English Piper voice with its matching JSON file. Run `python scripts/replay-offline-speech.py "$SERIAL" /path/to/voice.onnx`. Deterministic Piper settings keep repeated isolated and full replays on identical PCM. The script generates twelve artificial samples and removes them from the app cache after the test. Sample 6 tracks the pronunciation of Surat separately because place names can vary across voices. Add `--full` to run the full suite, which launches the UI and writes test values to the clipboard.

## Voice settings

1. In **Settings**, switch on **Listen for “Hey Intent”** and allow microphone access. Keep Settings open during the one-time 40 MB [Vosk English model](https://alphacephei.com/vosk/models) download. The launcher verifies the archive before installation.
2. Return to an empty, unlocked Home screen. Wait for **Say “Hey Intent”**, say the phrase, then wait for **Listening** in offline mode or the Android speech prompt otherwise. The wake listener stops outside Home. With offline mode off, tap to speak uses Android’s speech service, which may process commands online.
3. To try cloud planning, turn off FunctionGemma offline mode and enter a spending-limited OpenRouter key in Settings. Saving it enables sending the recognized command text and explicit **Ask agent** requests to [GPT-4.1 Nano](https://openrouter.ai/openai/gpt-4.1-nano) through OpenRouter. Review provider privacy and pricing before enabling it. Remove the key to disable cloud planning.
4. Try “Set brightness to 60%”, “Set media volume to 30%”, “Turn on auto rotation”, “Set screen timeout to 60 seconds”, or “Open Wi-Fi settings”. The command runs without a **Review action** dialog. If Android requests **Modify system settings**, grant access only if desired, then repeat the request. Protected settings require completing the change in Android.
5. Typed **Continue** uses the existing local parser. **Run local command** includes settings when the agent is off. The assistant handles one action at a time.

## Earlier keyboard interface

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

## Launcher features

| Feature | What it means |
| :---: | --- |
| ⚡ **Voice and keyboard** | Speak first or tap the field to type. |
| 🧠 **Local fallback** | Pure Kotlin rules instead of network round-trips. The same input always produces the same intent. |
| 🔒 **Local-first by design** | OpenRouter is optional. Airplane mode changes nothing about app launches. |
| 🛡️ **User-granted controls** | Microphone access enables wake detection. Modify system settings access enables approved display changes. |
| 🎯 **Confidence-aware matching** | Clear names open instantly. Reliable partial names resolve safely. Ambiguous words show the real matching apps and wait for one tap. |
| 🧭 **Respects the Home contract** | Back never exits the launcher, Home returns to a clean question, and cancelling the role prompt keeps a clear setup path. |

## 3.2 action engine

**Version 3.2** (`versionCode 7`) adds everyday Android hand-offs on top of the 3.1 Action Engine.
The original 3.2 actions work locally.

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

The voice preview adds optional network features to local launcher actions.

| Guarantee | How it works |
| --- | --- |
| **Network access** | The launcher downloads Vosk on first use of wake detection or offline speech. With offline mode off and a key saved, voice transcripts and Ask agent requests go to OpenRouter, except for locally recognized messaging commands. Android speech services may also use a network connection. Web searches open in the browser. |
| **No tracking** | No analytics SDK, no crash reporter, no accounts, no remote configuration, and no `allowBackup`. |
| **No background access** | No accessibility service, overlay, device-admin, or background service. |
| **Scoped package visibility** | `<queries>` is limited to launchable apps, Home handlers, SMS composers, HTTPS and Play Store viewers, `geo`/`google.navigation` map links, `SET_TIMER`/`SET_ALARM` hand-offs, `SEND` with `text/plain` note sharing, `CREATE_REMINDER` hand-offs, and camera intents. `QUERY_ALL_PACKAGES` is not used. |
| **Explicit local actions** | App launch, camera fallback, browser VIEW, local calculation, timer/alarm hand-offs, maps lookup, and previewed/confirmed note and reminder hand-offs are performed. The receiving app still confirms/saves; failures return as values, not crashes. |

### Memory (opt-in)

Turn on **Settings → Remember recent actions** and the empty state gains up to five **RECENT**
destinations and the three most-used apps. It is off by default, and the records it keeps are
deliberately minimal: destination kind, package name (or `google_search`), display label, use count,
and last-used time. **Launcher memory excludes typed intentions and search queries**, there is no cloud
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
    W["Hey Intent or tap"] --> S["Vosk offline or Android speech"]
    S -->|Messaging| B
    S -->|Other commands| M["Local model, local rules or opt-in OpenRouter"]
    T["Typed preview"] --> M
    M --> X["Validate and review"]
    X -->|Confirm setting| Y["PhoneActions or Android settings"]
    X -->|Confirm launcher action| B
    A["Typed Continue"] --> B["IntentParser<br/>deterministic rules"]
    B --> P["ActionPlanner<br/>validate + typed ActionPlan"]
    P -->|OPEN_APPLICATION| C["ActionRegistry + app handler<br/>pure destination resolution"]
    P -->|WEB_SEARCH| D["ActionRegistry + search handler<br/>encoded Google URL"]
    P -->|CALCULATE| K["ActionRegistry + calculator<br/>bounded local evaluator"]
    P -->|TIMER / ALARM / MAPS| Q["Platform handler + intent builder<br/>resolve, then hand off"]
    P -->|COMPOSE_MESSAGE| Z["Select app and number, review draft"]
    Z -->|Confirm| Q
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
| `voice/` | Wake detection, English recognition, model suggestions, local rules, phone settings and optional OpenRouter |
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

### Install the preview

[Build the debug APK](#build-from-source) or download the `intent-launcher-debug` artifact from a successful [Android CI run on main](https://github.com/Shubham-Valesha/intent-launcher/actions/workflows/android.yml?query=branch%3Amain) and extract it. Android 10 or later is required. The optional local model requires a 64-bit phone.

```bash
adb devices -l
export SERIAL="your-device-serial"
adb -s "$SERIAL" install -r -t app-debug.apk
adb -s "$SERIAL" shell am start -n com.intentlauncher.app/.MainActivity
```

Set `SERIAL` to your device identifier and adjust the APK path as needed. Android requires the same signing key to update an existing installation. Keep using the original build environment to preserve app data. For fully local English commands, follow the [FunctionGemma setup](#functiongemma-experiment) after installing. The model files are separate from the APK.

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
./gradlew testDebugUnitTest    # 248 JVM tests, no device needed
./gradlew lintDebug            # Android lint
```

On Windows use `gradlew.bat`. The project uses Gradle 8.9 (wrapper included), AGP 8.7.3,
Kotlin 2.2.21, and the Compose BOM 2024.12.01.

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
./gradlew connectedDebugAndroidTest   # Optional checks require models and speech fixtures
```

## Testing and quality

The preview was tested on a Nothing Phone (2) running Android 16. The [Android workflow](https://github.com/Shubham-Valesha/intent-launcher/actions/workflows/android.yml) builds both variants, runs JVM tests and checks Android lint. Physical-device tests run separately.

| Check | Result |
| --- | --- |
| JVM | 250 passed, including widget rollovers, command validation, speech normalization, Vosk channel spellings, negative requests and calculator confirmation |
| Android instrumentation | 46 of 46 passed twice in full-suite replays after removing the **Review action** dialog and fixing short offline messaging. All draft UI tests and cancellation checks passed. Both WhatsApp speech samples passed in three isolated replays and both full runs. |
| Offline text proposals | 7 of 8 supported requests matched through FunctionGemma. Local rules handled “Open WhatsApp”. The launcher declined both negative controls (“Tell me a joke” and “Do not open WiFi settings”). |
| Model latency | Median 679 ms across those 10 prompts, including engine startup on CPU. Range 625–1,030 ms, excluding speech recognition. |
| Synthetic English speech | 11 of 12 matched in two full runs. Both “Message Mom on WhatsApp” and “Message Mom on WhatsApp saying I am on my way” passed consistently. The separately tracked Surat sample missed (“show seurat on the map”); the typed request worked. |

The offline checks use fixed prompts and deterministic synthetic English speech. They measure recognition and the resulting local action. They do not establish accuracy for live microphones, accents or arbitrary commands. These results exclude live OpenRouter requests.

## Project structure

```text
app/src/main/java/com/intentlauncher/app/
  MainActivity.kt              Home activity, role request, Back/Home behaviour
  voice/                       Vosk, FunctionGemma, command validation, OpenRouter and settings actions
  ui/                          Compose screen, view model, icons, suggestions, settings, theme
  intent/                      IntentParser, EverydayActionParser, DurationParser, TimeOfDayParser, LauncherIntent
  action/                      ActionPlan, ActionPlanner, ActionRegistry, handlers/ (including message composition)
  calculator/                  Bounded parser, interpreter, BigDecimal engine, formatting
  apps/                        AppResolver, AppRepository, AppAliases, InstalledApp
  execution/                   ActionValidator, ActionExecutor, ExecutionResult, PlatformActions, AndroidPlatformDispatcher, ActionLauncher
  memory/                      LauncherMemory, MemoryPolicy, MemoryCodec, DataStore store
  launcher/                    LauncherRoleManager (ROLE_HOME)
app/src/test/                  Pure JVM unit tests
app/src/androidTest/           UI, executor, model and speech instrumentation tests
scripts/                       Verified model installer and synthetic speech replay
docs/                          Banner, demo GIF, and real device screenshots
```

## Roadmap

- [x] **0.1** — deterministic parser, app launch, Google search, Home role, fallbacks, tests
- [x] **0.1.1** — web-request tier (questions, writing, research) and Play Store recovery
- [x] **0.2** — confidence-aware resolution, icons, opt-in recent/frequent memory, settings
- [x] **3.0** — hardened browser/app matching, Photos/Gallery routing, focus and lifecycle fixes
- [x] **3.1** — Action Engine foundation, safe local calculator, percentages and GST, result card
- [x] **3.2** — Timer/alarm/maps hand-offs, previewed notes and reminders, API guards, confirmation gate
- [x] **Preview on main** — glass widgets, voice controls, optional on-device or cloud planning and reviewed settings
- [x] Compound messaging requests with explicit app, recipient and draft review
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
  <sub>Built with Kotlin and Jetpack Compose. Local actions with optional voice and OpenRouter.</sub>
</p>
