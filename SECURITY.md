# Security policy

## Supported versions

| Version | Supported |
| --- | --- |
| 3.2.x | Yes |
| 3.1.x | Yes |

## Design model

The development build includes an optional voice assistant.

- **Voice.** Microphone access is opt-in. Vosk processes wake audio in memory on unlocked Home. FunctionGemma offline mode uses local Vosk for commands as well. Outside offline mode, Android’s selected speech service handles commands and may send audio to its provider. This launcher does not record audio files.
- **Messages.** Recognized messaging commands use local parsing before model planning. The Android contact picker can grant access to one phone row. Optional READ_CONTACTS enables name-filtered lookups on the device. No contact list, selected number or draft is stored in launcher history. After review, a package-specific WhatsApp link or Android SMS composer receives the number and draft. The destination app controls delivery. No SEND_SMS permission is used.
- **Network.** The app downloads a checksum-pinned English model from alphacephei.com on first use of wake detection or offline speech. With offline mode disabled and a key configured, other voice transcripts and explicit Ask agent text go to OpenRouter and its provider. Provider retention policies apply. The launcher sends neither raw audio nor an installed-app list to OpenRouter.
- **Credentials.** Android Keystore protects the AES-GCM key used to encrypt the OpenRouter credential in private preferences. Removing the saved credential disables future requests. Revoke compromised credentials at OpenRouter.
- **Action boundary.** The model proposes one action. Local validation restricts direct settings writes to bounded brightness, media volume, auto-rotation and display timeout changes. Review is required before dispatch. Settings destinations come from a fixed table. Model text never selects arbitrary intent URIs or shell commands.
- **Opt-in local memory only.** If the user enables memory, the app stores destination records
  (kind, package name or fixed id, display label, count, last-used timestamp) in one DataStore file.
  Raw typed sentences and search queries are never stored, and the app exposes clear-recent and
  clear-all controls. `android:allowBackup="false"` keeps the file off cloud backups.
- **No background services.** No accessibility service, overlay, device-admin, or unlock
  interception.
- **Scoped package visibility.** `<queries>` is limited to launcher activities, Home handlers,
  HTTPS viewers, SMS composers, Play Store links, maps links (`geo` / `google.navigation`), timer/alarm hand-offs,
  `ACTION_SEND` handlers for `text/plain` note sharing, `CREATE_REMINDER` hand-offs, and
  still-image camera intents. `QUERY_ALL_PACKAGES` is not used.
- **Permissions.** SET_ALARM enables timer and alarm hand-offs. INTERNET supports the features above. RECORD_AUDIO is requested for wake detection or offline speech. MODIFY_AUDIO_SETTINGS supports media volume. WRITE_SETTINGS requires separate Android approval for display changes.
- **Explicit, local actions.** App launch, camera fallback, browser VIEW, calculator, clock
  timer/alarm hand-offs, maps VIEW lookup, and previewed/confirmed note and reminder intents are
  started. Notes open the system share chooser for `ACTION_SEND` `text/plain` instead of forcing a
  package; the receiving app or chooser still asks the user to choose and save, and reminders are
  revalidated at confirmation so an expired preview is never dispatched. Failures are returned as
  values, not exceptions.
- **No new content storage.** Note title/body, reminder text/time, destinations, and timer/alarm
  labels are never written to launcher memory or logs. Commands submitted to the agent are subject to the network behavior above.

## Release builds

Release signing material is supplied only through the build environment
(`INTENT_LAUNCHER_RELEASE_*` variables described in `app/build.gradle.kts`). No keystore,
password, or permanent maintainer release key is stored in this repository, and the project does
not currently ship a debug-signed release APK. Building `assembleRelease` without those variables
produces an unsigned verification APK (`app-release-unsigned.apk`) that is not an installable
release artifact; all four variables must be provided together to sign a release build. When
installing any distributed APK, use only the release artifact published from this repository.

## Reporting a vulnerability

Please use GitHub's private vulnerability reporting on this repository
(**Security → Report a vulnerability**) instead of a public issue.

Include the app version, device/Android version, reproduction steps, and impact. You can expect an
initial response within a few days.
