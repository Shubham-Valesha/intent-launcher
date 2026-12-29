# Intent Launcher

[![Android CI](https://github.com/Shubham-Valesha/intent-launcher/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/Shubham-Valesha/intent-launcher/actions/workflows/android.yml)
![Android 10+](https://img.shields.io/badge/Android-10%2B-147a52)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-6750a4)
[![License](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

An Android home screen for saying or typing what you want to do. Open an app, call someone by a nickname, prepare a message, calculate a total or adjust a setting from one input.

![Intent Launcher on Android showing a contact shortcut](docs/showcase.png)

[Watch the calling demo](docs/calling.mp4) · [Watch message review](docs/messaging.mp4) · [Command reference](docs/commands.md) · [Device testing](docs/verification.md)

**3.3 source preview** · Build from main to try these features. The demo uses the real Compose screens with fictional contacts and intercepted actions. No calls or messages leave the test.

## Teach it a name

1. Say **“Call Mom”** or type **“Call Maya Patel”** and tap **Continue**.
2. Choose **Find matching contacts** for local lookup, or **Choose from contacts** to pick one number without sharing the full address book. If the saved name is different, select the person you mean.
3. Check the name and number. **Remember and call** saves the shortcut and requests Android Phone access. Cancel before saving if the match looks wrong.
4. Repeat the same command on an unlocked phone. With Phone permission, the launcher starts a direct call to the saved number. Android may still ask which SIM to use.

The same flow works for other names and nicknames. Give two people distinct phrases like “Alex work” and “Alex home”. Matching ignores capitalization. Different numbers stay separate. For duplicate numbers the local match list shows the longest name and retains matches against shorter names. The launcher never edits your Google address book.

**A shortcut stores a fixed number.** If a number changes, use **Settings → Clear call shortcuts** and teach it again. Denying Phone access prevents a call but does not erase a saved shortcut. Voice recognition can mishear names. Anyone within earshot of an active microphone may speak a command. Leave wake listening off when that matters. Use the system dialer for emergency calls.

## Try it

| Say or type | What happens |
| --- | --- |
| Open YouTube | Opens a matching installed app or offers recovery. |
| Open Wi-Fi settings | Opens Android’s Wi-Fi controls. |
| Set media volume to thirty percent | Applies a validated change directly. Brightness and some other controls may require Modify system settings. |
| Message Maya on WhatsApp saying I am on my way | Review the recipient, channel and editable draft. Send from the destination app. |
| Calculate 18% GST on 5000 and copy the total | Shows the tax and total. Tap **Copy total (5900)** to copy it. Use typed numerals for reliable arithmetic. |
| Set a timer for 15 minutes | Hands the request to the clock app. |

Home shows battery and year progress. Recent and frequent shortcuts are optional. Try the launcher before making it your default, then use Android’s Home app settings to switch back at any time.

## Build and install

Use JDK 17, Android SDK 35, platform-tools and the checked-in Gradle wrapper. On Windows substitute `.\gradlew.bat` for `./gradlew`. Choose your phone from `adb devices -l` and replace SERIAL below.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease
adb -s SERIAL install -r -t app/build/outputs/apk/debug/app-debug.apk
adb -s SERIAL shell am start -n com.intentlauncher.app/.MainActivity
```

Use the original signing key for updates. An incompatible APK cannot replace an installed copy while preserving its data. CI publishes a debug APK. Release output is unsigned unless all four signing variables described in [the build file](app/build.gradle.kts) are supplied.

## Offline voice

On a 64-bit Android phone with the debug build installed, run the following from Bash with ADB, curl and sha256sum available.

```sh
bash scripts/install-local-model.sh SERIAL
adb -s SERIAL shell am force-stop com.intentlauncher.app
adb -s SERIAL shell am start -n com.intentlauncher.app/.MainActivity
```

The installer verifies the [Qwen3 0.6B LiteRT-LM model](https://huggingface.co/litert-community/Qwen3-0.6B) before and after transfer. It installs 343,490,560 bytes separately from the APK. Existing FunctionGemma files are left alone.

Turn on **Qwen3 0.6B · Offline** in Settings. Tap **Tap to speak** and allow microphone access. The first use downloads an English Vosk model of about 40 MB. Wait for **Listening** before speaking. Optional **Hey Intent** wake detection runs only on empty, unlocked Home. Use one command at a time.

## Privacy and execution

- Recognized call and message commands bypass the model planner. Call shortcuts live in private, non-backed-up storage. The optional Contacts permission reads phone entries locally. Android’s picker can share just one number.
- Vosk processes audio in memory. With offline mode disabled, Android’s speech service may process audio online. Optional OpenRouter planning requires a key and may incur charges. External apps may use their own network connections.
- Qwen3 proposes a single action. Validation and local fallback precede dispatch. Valid local controls can run immediately. **Continue** uses the local parser, while **Run local command** can invoke the offline planner.
- See [security notes](SECURITY.md) for permission boundaries and reporting issues.

## Development

Kotlin and Jetpack Compose implement Home and the action screens. The [source package](app/src/main/java/com/intentlauncher/app) separates intent parsing, action planning, execution, voice, calculator, app resolution and UI. [Unit tests](app/src/test) cover deterministic logic. [Android tests](app/src/androidTest) exercise the UI, local inference, speech replay and platform handoffs.

[Contributing](CONTRIBUTING.md) · [Changelog](CHANGELOG.md) · [Roadmap](ROADMAP.md) · [MIT license](LICENSE)
