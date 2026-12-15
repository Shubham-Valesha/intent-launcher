# Security policy

## Supported versions

| Version | Supported |
| --- | --- |
| 3.2.x | Yes |
| 3.1.x | Yes |

## Design model

Intent Launcher is local-first by construction:

- **No `INTERNET` permission.** The app cannot make network requests; Google searches are handed
  to the default browser as a standard `https://www.google.com/search` URL.
- **No data collection.** No analytics, crash reporting, accounts, or remote configuration.
- **Opt-in local memory only.** If the user enables memory, the app stores destination records
  (kind, package name or fixed id, display label, count, last-used timestamp) in one DataStore file.
  Raw typed sentences and search queries are never stored, and the app exposes clear-recent and
  clear-all controls. `android:allowBackup="false"` keeps the file off cloud backups.
- **No background services.** No accessibility service, overlay, device-admin, or unlock
  interception.
- **Scoped package visibility.** `<queries>` is limited to launcher activities, Home handlers,
  HTTPS viewers, Play Store links, maps links (`geo` / `google.navigation`), timer/alarm hand-offs,
  `ACTION_SEND` handlers for `text/plain` note sharing, `CREATE_REMINDER` hand-offs, and
  still-image camera intents. `QUERY_ALL_PACKAGES` is not used.
- **One normal install-time permission.** `com.android.alarm.permission.SET_ALARM` is declared
  because Android's `AlarmClock.ACTION_SET_TIMER` and `ACTION_SET_ALARM` hand-offs expect it. It
  is a normal permission granted automatically at install; the app has no runtime permissions and
  cannot read or modify existing alarms. No location, contacts, storage, or `INTERNET` permission
  is requested.
- **Explicit, local actions.** App launch, camera fallback, browser VIEW, calculator, clock
  timer/alarm hand-offs, maps VIEW lookup, and previewed/confirmed note and reminder intents are
  started. Notes open the system share chooser for `ACTION_SEND` `text/plain` instead of forcing a
  package; the receiving app or chooser still asks the user to choose and save, and reminders are
  revalidated at confirmation so an expired preview is never dispatched. Failures are returned as
  values, not exceptions.
- **No new content storage.** Note title/body, reminder text/time, destinations, and timer/alarm
  labels are never written to launcher memory or logs. They are shown only in the transient
  preview/confirmation UI and handed to the chosen Android app after explicit confirmation.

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
