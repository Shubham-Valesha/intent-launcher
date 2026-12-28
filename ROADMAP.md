# Intent Launcher — Product Roadmap

**Product direction:** Personal Operating Platform  
**Current baseline:** Intent Launcher 3.2 (`versionCode 7`)
**Preview on main** — voice-first Home, live widgets and user-reviewed settings actions.

**Next milestone:** 3.3 - Compound intentions and workflows

Intent Launcher is evolving from an app-opening launcher into an intent-driven interface for accomplishing tasks on Android. The user expresses an outcome in natural language; Intent Launcher interprets the request, constructs a safe and explainable action plan, and executes it through built-in capabilities or supported Android applications.

The goal is not to replace Android or become a general-purpose chatbot. The goal is to provide a fast, predictable, privacy-conscious layer between what a person wants to do and the tools that can do it.

---

## 1. Product vision

**Say what you want to accomplish. Intent Launcher figures out the safest supported way to do it.**

The product should grow across three capabilities:

1. **Understand** — identify the user's intended task, its parameters, and any ambiguity.
2. **Execute** — perform supported actions directly or hand off to the right Android application.
3. **Adapt** — learn user-approved preferences and make repeated tasks easier without collecting unnecessary personal data.

Applications are destinations and tools, not the product's organizing principle. Some intentions should open an app; others should return a result directly or prepare an Android action for the user to confirm.

## 2. Product principles

- **Local-first:** core interpretation and built-in actions work offline. No backend is required.
- **Predictable:** deterministic parsing and typed action plans are preferred over opaque guesses.
- **Fail safely:** ambiguity produces a choice or clarification, never an arbitrary action.
- **User remains in control:** paid, destructive, externally visible, or sensitive actions require an appropriate confirmation or explicit hand-off.
- **Permission-minimal:** preserve the zero-runtime-permission baseline wherever possible. A capability that genuinely requires a permission is not added silently; its value, scope, privacy impact, and permission flow must be reviewed first.
- **Transparent:** show what Intent Launcher understood and what it is about to do when that is not obvious.
- **Modular:** new capabilities are added as independent actions, not as an ever-growing set of special cases in the parser.
- **Compatible:** preserve the working Home/unlock experience and test supported Android versions before release.
- **Private by default:** do not store raw intentions, message contents, or search queries. Any optional local personalization must be user-controlled.

## 3. Current foundation — shipped

| Version | Focus | Highlights |
| --- | --- | --- |
| **0.1** | Core launcher | Deterministic parser, app launch, web search, Home role, missing-app recovery, initial tests. |
| **0.1.1** | Web-request tier | Questions, writing and research phrases become searches; Play Store recovery; unknown-request copy. |
| **0.2** | Smarter matching and memory | Confidence-aware resolution, app icons, opt-in recent/frequent memory, Settings. |
| **3.0** | Reliability and compatibility | Browser-handler resolution, Photos/Gallery routing, safer camera fallback, focus and lifecycle fixes, expanded regression coverage. |
| **3.1** | Action Engine + Calculator | Typed action plans, registry/policy, bounded local calculator, percentages and GST, result card. |
| **3.2** | Everyday Android actions | Timer/alarm/maps hand-offs, previewed note and reminder hand-offs with API guards, dedicated handlers, confirmation gate, `HANDED_OFF` status, scoped manifest queries. |

The 3.0 baseline should remain stable while the action platform is built incrementally. Existing app launching, search routing, ambiguity handling, optional local memory, Settings, and the verified unlock/Home experience are regression requirements for every milestone.

---

## 4. Roadmap

### 3.1 — Action Engine foundation + Calculator

**Status: Implemented in 3.1 (`versionCode 6`).** The Action Engine, calculator, parser precedence,
and JVM tests are in place and verified. All 20 Compose instrumentation tests pass on a Nothing
Phone 2 (Android 16 / API 36). API 29/31 emulator reruns remain pending where no emulator was
available.

**Priority: Done**

Establish the architecture for executing tasks, then ship the first built-in action: a reliable calculator that works without opening another app.

#### Action Engine foundation

- Introduce a typed action model, such as `ActionPlan`, with an action identifier, validated parameters, confidence/resolution state, and execution policy.
- Introduce an `ActionRegistry` that maps supported action types to independent handlers.
- Keep interpretation, validation, destination resolution, execution, and result presentation separate.
- Provide explicit outcomes such as `SUCCESS`, `NEEDS_USER_SELECTION`, `NEEDS_CONFIRMATION`, `NOT_SUPPORTED`, and `FAILED`.
- Keep the existing app-launch and web-search paths working through the new architecture; migrate incrementally rather than rewriting the launcher.
- Do not let an untrusted or ambiguous parse call an executor directly.

#### Calculator — first built-in capability

Support common arithmetic and natural-language calculations locally:

- Addition, subtraction, multiplication, division, parentheses, decimals, and unary negative values.
- Percentage calculations, for example: “What is 18% of 5000?”
- Percentage increase/decrease, for example: “Add 18% to 5000.”
- Common GST calculations, returning the tax amount and total separately. State the interpretation used; distinguish an amount before tax from a tax-inclusive amount rather than guessing.
- Clear formatting, sensible decimal precision, and locale-aware number entry/display where practical.
- A compact result surface in the launcher, with a copy-result action.
- A helpful recovery response for malformed expressions, divide-by-zero, unsupported functions, or ambiguous wording.

#### Calculator safety and implementation requirements

- Use a small, bounded expression parser/evaluator; never use `eval`, JavaScript execution, or arbitrary code evaluation.
- Use decimal-safe arithmetic (for example, `BigDecimal`) for financial and percentage calculations.
- Bound expression length, nesting depth, and numeric magnitude to prevent pathological input.
- Do not silently infer tax-inclusive versus tax-exclusive calculations.
- Do not require network access or runtime permissions.

#### 3.1 acceptance criteria

- “Calculate 18% GST on 5000” shows the tax amount and payable total with the stated assumption.
- “What is 18% of 5000?” returns 900.
- “Add 18% to 5000” returns 5900.
- Basic arithmetic and parentheses work correctly.
- Division by zero and invalid expressions fail safely.
- Search requests such as “best calculator app” remain searches, not calculator expressions.
- Existing application launching, web search, ambiguous-app selection, Settings, memory controls, and Home/unlock behaviour remain intact.
- Unit tests cover valid expressions, invalid expressions, numeric boundaries, percentage semantics, GST interpretations, and parser precedence.
- Device tests confirm the result UI, keyboard dismissal/focus behavior, Back/Home navigation, and no crashes.

### 3.2 — Everyday Android actions

**Status: Implemented in 3.2 (`versionCode 7`).** All five capabilities ship as independent
handlers behind the Action Engine with JVM and instrumentation coverage. All 35 instrumentation
tests pass on a Nothing Phone 2 (Android 16 / API 36). API 29/30/31/33/34 runtime verification
remains pending where no emulator was available; API guards are covered by JVM tests at API
29/30/31/33/34/36.

Add a small set of useful actions that hand off through documented Android intents or supported app links.

Delivered capabilities:

- **Timers and alarms:** `AlarmClock.ACTION_SET_TIMER` (1–86,400 seconds, optional message) and
  `AlarmClock.ACTION_SET_ALARM` (validated hour/minute, optional message) hand off to the clock app
  without `EXTRA_SKIP_UI`. No-handler, security-denial, and failure outcomes are explained safely.
- **Navigation:** `Intent.ACTION_VIEW` with `geo:0,0?q=<encoded destination>` built via `Uri.Builder`
  helpers; no coordinates or geocoding; multiple handlers get the system chooser and Google Maps is
  never forced. Wording is `Opening <destination> in Maps.`
- **Notes:** preview + explicit confirmation, then `Intent.ACTION_SEND` (`text/plain`) with
  `EXTRA_SUBJECT`/`EXTRA_TEXT` through the system share chooser on all supported API levels. The
  path was verified to prefill Google Keep; no package is forced and the launcher never claims the
  note was transferred or saved.
- **Reminders:** preview + explicit confirmation, then `Intent.ACTION_CREATE_REMINDER` with
  `EXTRA_TITLE`, optional `EXTRA_TEXT`/`EXTRA_TIME` on API 30+. Relative times, 24-hour times,
  month-name dates, DD/MM dates, and explicit years are resolved and shown in preview; invalid or
  ambiguous wording is rejected, expired previews are revalidated and never dispatched, and no
  background scheduler is used.

The normal install-time permission `com.android.alarm.permission.SET_ALARM` and scoped `<queries>`
entries for the new intents were added; there is still no `INTERNET` or `QUERY_ALL_PACKAGES`.

### 3.3 — Compound intentions and workflows

The preview supports calculation followed by confirmed copy and single-recipient messaging. “Message Mom on WhatsApp” resolves an app and phone number, asks for draft review, then opens the composer. Android’s picker and manual number entry work without granting Contacts access. Arbitrary chains and automatic sending remain outside this implementation.

Examples:

- “Calculate 18% GST on 5000 and copy the total.”
- “Find directions to Surat railway station.”
- “Open WhatsApp so I can message Rahul.”

Requirements:

- Represent each step explicitly; do not hide multiple actions inside one parser branch.
- Validate required parameters before execution.
- Show a concise preview when a request contains multiple steps or a consequential action.
- Require confirmation before sending, publishing, purchasing, deleting, or otherwise causing an external/destructive effect.
- Support partial failure and explain which steps succeeded or did not run.
- Never claim that an external app completed an action when Intent Launcher only handed off to it.

### 3.4 — Personalisation and preferences

Make repeated tasks faster without turning the launcher into a surveillance or telemetry product.

Potential capabilities:

- User-defined aliases and shortcuts.
- Preferred browser, maps app, calculator, and notes app.
- Pin or reorder favorite actions.
- Optional local action history using minimal metadata.
- Clear controls for disabling and deleting stored preferences/history.
- Contextual suggestions derived only from user-approved local interactions.

Do not store full raw requests, search terms, message content, or sensitive entities for personalization.

### 3.5 — Language and accessibility

Expand beyond English while retaining deterministic behavior.

- Add Hindi and Gujarati intent phrases and localized UI strings.
- Support localized installed-app labels while preserving package and alias matching.
- Add language-specific tests for positive, negative, and ambiguous cases.
- Improve screen-reader labels, touch targets, contrast, font scaling, and keyboard navigation.
- Preserve a clear fallback when a phrase is not supported in the selected language.

### 3.6 — Appearance and interaction polish

- Optional light theme and Android dynamic color where available.
- Keep the existing dark, lime-accented appearance as the default unless the user changes it.
- Refine landscape and keyboard layouts across device sizes.
- Keep animations restrained and avoid delaying task execution.
- Ensure visual changes do not compromise accessibility or the primary intention input.

---

## 5. Platform architecture direction

The intended architecture is:

`Natural-language input → Intent understanding → Validated ActionPlan → ActionRegistry → Action handler → Result / hand-off`

Core components should have clear responsibilities:

- **Intent interpreter:** recognizes the task and extracts candidate parameters. It does not execute actions.
- **Resolver:** identifies applications, contacts, places, or other entities only when the capability requires them.
- **Action plan validator:** checks required parameters, ambiguity, limits, and execution policy.
- **Action registry:** discovers the supported built-in handlers.
- **Action handler:** performs one bounded capability through Android APIs or supported app hand-off.
- **Result presenter:** reports success, asks for clarification, requests confirmation, or explains failure.

The deterministic local interpreter remains the baseline. The preview adds offline speech and FunctionGemma planning, plus opt-in OpenRouter. Typed commands remain usable without a model or account. Every model proposal requires review.

---

## 6. Not on the roadmap

The following remain out of scope unless the product direction is explicitly reconsidered:

- Required backend services or automatic cloud fallback.
- Accounts, cloud sync, analytics, telemetry, or remote configuration.
- `QUERY_ALL_PACKAGES` or broad package visibility when narrower queries suffice.
- Accessibility services, overlays, device-admin access, or always-running background services as a shortcut to control other apps.
- Unlock interception beyond the currently verified Android launcher behavior.
- Sending commands to remote models without the user choosing a cloud provider and submitting a request.
- Silent execution of payments, purchases, messages, posts, deletions, or other consequential actions.

Any proposed exception must include a concrete user benefit, Android policy/compatibility review, permission and privacy assessment, a safe fallback, and explicit user control.

---

## 7. Quality and release gates

Every milestone must:

1. Preserve existing launcher, app-resolution, web-search, memory, and Home/unlock behavior unless a change is explicitly approved.
2. Add unit tests for parsing, parameter validation, action execution, ambiguity, and failure paths.
3. Add instrumentation tests for Android-specific hand-offs and UI/lifecycle behavior.
4. Build debug and minified release variants successfully.
5. Run lint and CI checks.
6. Test on the Nothing Phone 2 and maintain compatibility coverage for API 29, API 31, and a current Android version where feasible.
7. Verify that permissions, package visibility, and data storage have not expanded unintentionally.
8. Update README, CHANGELOG, and this roadmap with only implemented and verified functionality.

A feature is not considered shipped because its intent is recognized; its execution and failure behavior must also be tested.

---

## 8. How to propose work

A roadmap proposal should include:

- The exact phrases or user flow to support.
- The expected result and failure/ambiguity behavior.
- Whether it is an in-app action or an Android/app hand-off.
- Required permissions, package visibility, and stored data.
- Offline behavior and a deterministic fallback.
- Unit and device tests that demonstrate completion.

Keep the roadmap limited to a small number of high-impact milestones. The next implementation task is **3.3: Compound intentions and workflows**.
