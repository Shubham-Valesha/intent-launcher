# Security policy

## Supported versions

| Version | Supported |
| --- | --- |
| 0.2.x | Yes |
| 0.1.x | Yes |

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
  HTTPS viewers, Play Store links, and still-image camera intents. `QUERY_ALL_PACKAGES` is not used.
- **Explicit, local actions.** Only app launch intents, a camera fallback, and a browser VIEW
  intent are started. Failures are returned as values, not exceptions.

## Release builds

The published APK is a **debug-signed sideload build**. Treat it as a development artifact: verify
the checksum in the release notes and install it only from this repository. A signed release build
will be introduced with the first production release.

## Reporting a vulnerability

Please use GitHub's private vulnerability reporting on this repository
(**Security → Report a vulnerability**) instead of a public issue.

Include the app version, device/Android version, reproduction steps, and impact. You can expect an
initial response within a few days.
