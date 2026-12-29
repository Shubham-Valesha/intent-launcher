# Command reference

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
