<!-- The original project brief, unchanged. Later instructions that changed it are listed in PROGRESS.md. -->



# Build a local-first habit-quitting app (Android, Wear OS, iOS, Apple Watch)

## Settings

- App name: `SteadyOn` (working name; keep it neutral, never mention smoking in the name or icon)
- Application ID / bundle ID: `dev.steadyon.app` (permanent once installed on someone's phone)
- Users: a few specific people, installed privately. No store release.
- Default region: United States

## Your job

Build a quit-smoking app with a reusable engine for other habits. The phone app is the product. The watch app is a supplement for glancing, getting through a craving, and logging with one tap.

Work through the milestones in order. At the end of each one, run the checks, commit, and give me a short report: what works, what you actually ran, what is untested, and what I need to try on a real device. Then stop and wait for my go-ahead.

Before writing code, inspect the machine (OS, JDK, Android SDK, whether Xcode is available), write a short plan in `docs/PLAN.md`, and ask me anything that would change the architecture. Pick sensible defaults for everything else and record them in `docs/DECISIONS.md`.

## Hard constraints

1. **No server, account, analytics, ads, or crash-reporting service.** The Android phone and watch apps must not send user data anywhere except through the official phone-watch link.
2. **The phone holds the only full copy of the data.** The watch stores the latest snapshot plus an outbox of unsent events.
3. **Everything works offline.** The watch must log events and run the craving timer with the phone off or away.
4. **No Apple signing for now.** I have no paid Apple developer account. See "Apple without signing".
5. **Never commit secrets,** including keystores, passwords and personal data.
6. **Never say something was tested if you didn't run it.** Mark it "compiles only" or "not run".

## Stack

Look up the current stable, mutually compatible versions before adding dependencies. Use a Gradle version catalog and pin everything. Don't use alpha releases without asking me.

| Part | Choice |
| --- | --- |
| Shared code | Kotlin Multiplatform: `androidTarget`, `iosArm64`, `iosSimulatorArm64` |
| Phone UI | Compose Multiplatform, shared by Android and iOS |
| Database | Room (multiplatform) over SQLite, with exported schemas and tested migrations |
| Wear OS | Kotlin, Compose for Wear OS, a tile and a complication; may reuse the shared domain and protocol code |
| Apple Watch | Native Swift and SwiftUI, plus a WidgetKit complication |
| Sync | Wearable Data Layer on Android, WatchConnectivity on Apple, behind one shared interface |
| Alerts | Local notifications only |

Do not add watchOS targets to the Kotlin modules. Kotlin's support for some watchOS targets carries no compatibility guarantee, and the watch app is small. The Swift and Kotlin sides share a documented JSON protocol instead.

Suggested layout; adjust it if current tooling favors something else, and say why:

```
shared/domain      models, event rules, calculations (pure Kotlin, no platform code)
shared/data        Room database, repositories, export and import
shared/protocol    phone-watch messages and serialization
shared/ui          Compose Multiplatform screens
androidApp/        Android phone app
wearApp/           Wear OS app
iosApp/            Xcode project: iPhone app, watch app, watch widget extension
protocol-fixtures/ sample JSON messages tested by both Kotlin and Swift
docs/
```

Minimum versions: propose Android 8 (API 26) for the phone, Wear OS 3 (API 30) for the watch, and an iOS/watchOS pair about two major versions behind current. Confirm that the dependencies support them.

## Apple without signing

Build the complete iPhone and Apple Watch apps now, so signing can be added later without code changes.

- Target the iOS and watchOS **simulators**, which need no signing. Build with `CODE_SIGNING_ALLOWED=NO`.
- Keep all signing values in one `iosApp/Config/Signing.xcconfig`, with `DEVELOPMENT_TEAM` empty and automatic signing selected. Nothing else may hard-code a team or profile.
- Generate the Xcode project from a text definition (such as XcodeGen) if that lets you maintain it without opening Xcode.
- Apple binaries need macOS with Xcode. If this machine isn't a Mac:
  - Build and test all Android and shared code locally.
  - Add a GitHub Actions workflow on an Apple silicon macOS runner. It should build the iPhone and watch apps for simulators, run the shared iOS tests and Swift tests, and save simulator screenshots as artifacts. Tell me about any runner cost before I enable it on a private repository.
  - Don't push, create a repository, or trigger paid runs without asking.
  - Until that workflow has run, report all Apple code as **not compiled**.
- Avoid capabilities that need a paid membership, such as push notifications and iCloud. The watch complication may need an App Group to read the snapshot; check whether a free account allows one, and isolate that code so the app still works without it.
- Write `docs/APPLE_SIGNING.md` covering: running on my own device with a free account (installs expire after 7 days), and the later steps for a paid account with ad hoc distribution, including registering both iPhone and watch device IDs.

## Android signing

- Use one release key for both the phone and Wear OS apps. They also need the same application ID, or the Data Layer won't connect them.
- Provide a script that I run myself to create the keystore. Read its path and passwords from an untracked file or environment variables. Never ask me to paste passwords into chat.
- Add keystores and secret files to `.gitignore` before anything else.
- Write `docs/ANDROID_INSTALL.md` covering keystore backup, building both APKs, `adb install -r` for the phone, and pairing and installing over Wi-Fi on the watch. State clearly that a build signed with a different key can't update the app, and that uninstalling deletes the person's history.

## Data model

Generic engine, smoking content. A **habit** has: id, name, type, goal (stop or cut down), unit, baseline units per day, cost per unit, currency, quit date (nullable), and content pack id.

**Events are append-only.** Each has: UUID, habit id, kind, occurred-at in UTC, time zone ID at that moment, source device, schema version, and optional quantity, strength (1-5), trigger, note, craving outcome and target event id.

Kinds: `craving`, `use`, `medication`, `check_in`, `correction`, `deletion`. Corrections and deletions refer to an earlier event by ID. Never change or remove event rows. The exception is "delete all my data", which must truly erase everything on the phone and tell the watch to erase its copy.

Also store **plans** (trigger, chosen response), **reasons** (text) and **alerts** (local time, days, enabled, ignored count).

Calculate these from events; never store them as editable totals:

- **Smoke-free days:** completed local calendar days since the quit date with no `use` event. A slip removes only that day.
- **Current run:** time since the last `use` event, or since the quit date. Show it as secondary information.
- **Cravings passed:** craving events whose outcome is `passed`.
- **Money saved:** baseline cost for the elapsed time, minus the cost of logged use, never below zero. During the practice period, show "not started yet".

For a cut-down goal, compare logged use with the baseline and don't call days smoke-free unless use was zero.

## Phone-watch sync

Write `docs/PROTOCOL.md` first. Version every message and ignore unknown fields.

1. A watch tap creates an event with its own UUID and saves it to the outbox **before** any confirmation or haptic.
2. The watch sends the event through the platform's background queue.
3. The phone inserts it, ignoring UUIDs it already has. It acknowledges only after the database write succeeds.
4. The phone recalculates and sends a new snapshot with an increasing revision and the IDs it recently received.
5. The watch removes acknowledged IDs from its outbox and resends anything still unacknowledged. Resending must always be safe.
6. The watch displays the snapshot **plus** its unacknowledged events, so a tap shows immediately.

- **Android:** `DataClient` with one data item per event, removed after it is saved, plus one snapshot item. Use `MessageClient` only as a faster nudge.
- **Apple:** `transferUserInfo` for events, `updateApplicationContext` for the latest snapshot, and `sendMessage` only when the other side is reachable.
- Keep snapshots small. Include only what the watch shows: day count, cravings passed, current plan prompt, revision and acknowledged IDs. Never send notes or full history.
- On Android, this traffic may be relayed through Google's servers, end-to-end encrypted, when Bluetooth is unavailable. Say so on the privacy screen.
- Cover these cases: watch app reinstalled, phone app reinstalled, two watches, wrong clock, duplicate delivery, out-of-order delivery, either side restarting mid-sync, and a wiped phone whose old watch still holds queued events.

## Phone app

**Tabs:** Today, Plan, History. Settings opens from Today.

**Today**
- Smoke-free days, cravings passed and money saved.
- A large "Craving right now" button in thumb reach. It is the main action on the screen.
- Smaller buttons for "I slipped" and "Used medication".
- One if-then plan the person wrote.

**Craving flow**
- Starts immediately with a 3-minute timer. No questions first.
- Offer: a paced breathing guide, a short "notice it and let it pass" exercise, the person's own reasons, and their if-then plan.
- End with: "It passed", "Still here" (restart or try something else), "I smoked". Trigger and strength are optional and come last.
- The timer must survive backgrounding, rotation and process death by storing its end time.

**After a slip**
- Neutral, kind wording. No red screens, "failed", "relapse" or "start over".
- Keep every total and show the slip in context, such as "11 of 12 days smoke-free".
- Offer one useful next step: note the trigger, adjust a plan, or get human help.

**Onboarding (under two minutes)**
- Goal, usual amount, cost, common triggers, one reason, and a quit date or "not sure yet".
- Everything except the goal can be skipped and edited later.
- Before the quit date, run a practice period where the person only logs. Explain that this finds their triggers.
- Ask for notification permission only when they set their first alert.

**History**
- Events by day, editable and deletable through correction events.
- Simple views of cravings by hour and by trigger. Don't claim a pattern from fewer than 10 events.

**Help**
- Call 1-800-QUIT-NOW, message a chosen person, and links to CDC and Smokefree.gov quitting pages.
- Use the system dialer and message composer with nothing sent automatically. Don't request contacts, call or SMS permissions.
- Say that counseling plus medication gives the best chance of quitting, and to ask a doctor or pharmacist about medication.
- Include 911 for emergencies and 988 for crisis support in the US.

**Settings**
- Discreet mode (on by default for alert text), alerts, text and motion preferences, export, import, delete all data, and a plain-language privacy screen.

## Watch apps

Three screens at most, with matching behavior on Wear OS and Apple Watch:

1. **Status:** day count, "Craving" button, "Slipped" button, "Used medication" by scrolling.
2. **Timer:** 3 minutes, a breathing guide with haptics that works without looking, and a stop button.
3. **Result:** "It passed", "Still here", "I smoked".

- A complication on both, plus a tile on Wear OS. Tapping opens straight to the craving timer.
- Slips need a brief undo, implemented as a deletion event.
- No typing, charts, settings or history.
- Show a small "waiting to sync" mark only when events are queued. Don't block anything on it.
- If the phone app isn't set up, explain that in one sentence.

## Alerts

- The phone schedules all alerts. The watch shows them through normal notification mirroring. Prevent duplicates.
- The person chooses the times. Default to none, and suggest no more than two a day.
- Actions: "Start timer", "All good", "Not today". Check how each platform handles an action tapped on the watch. If "Start timer" can't reliably open the watch timer, make tapping the notification open it, or fall back to the phone, and document the behavior.
- After three ignored alerts at the same time, ask once in the app whether to move or remove it. Never increase alerts automatically.
- Reschedule after a restart, time zone change, daylight saving change and app update. Use inexact alarms on Android so no exact-alarm permission is needed.
- Discreet text example: "Time for a quick check-in?" Never mention smoking on the lock screen in discreet mode.

## Export, import and backup

- Export to one passphrase-encrypted file that can be imported on either Android or iOS.
- Use a maintained cryptography library with authenticated encryption and a modern password-based key derivation function. Don't write your own cryptography.
- A wrong passphrase or damaged file must fail safely without changing existing data. Import merges by event UUID.
- Warn that a forgotten passphrase can't be recovered.
- Keep the database out of iCloud and Google cloud backup. Allow direct device-to-device transfer where the platform separates the two. Remind the person to export after two weeks of use.

## Safety and content

- This is support and tracking, not treatment. Don't make medical claims or predict success.
- No dose calculator and no dose recommendations. Medication logging only records that it was taken.
- Any health fact shown must come from the CDC, Smokefree.gov or a similar authority. List each one with its URL in `docs/CONTENT_SOURCES.md`. If you can't open the source, leave the fact out.
- Ship only the smoking pack in version 1. Keep the engine generic, but don't offer custom habits yet.
- Never offer alcohol, opioid or benzodiazepine packs. Stopping these suddenly can be dangerous, so document in the code that they need clinical review.
- Put all wording in resource or content files, not inside screens.

## Design

- Calm, plain and adult. No mascots, guilt, confetti, leaderboards or streak-loss warnings.
- Support light and dark mode, large text up to 200%, screen readers, reduced motion, and touch targets of at least 48 dp. Never use color alone to carry meaning.
- Watch text must be readable at a glance, and it must fit the smallest supported round and square screens.

## Milestones

**0. Foundation.** Repository, `.gitignore`, modules, version catalog, empty apps for all four devices, and the macOS workflow file.
*Done when:* Android and Wear OS builds run on emulators. Apple builds pass in simulators, or are clearly reported as not compiled.

**1. Engine and sync proof.** Domain model, event rules, database, protocol document and fixtures. Bare phone and watch screens with one button that syncs. Build both platform transports.
*Done when:* automated tests cover duplicates, reordering, retries and restarts, and one tap crosses between a paired Android phone and Wear OS watch or emulator pair exactly once. Give me a manual checklist for Bluetooth off, phone restart and watch app closed.

**2. Phone app.** Onboarding, Today, craving flow, slip flow, Plan, History, Help, Settings, alerts, export and import.
*Done when:* a new user can go from install to a completed craving in under three minutes, and data survives an update from the Milestone 1 build.

**3. Watch apps.** Full Wear OS and Apple Watch apps, complications, tile, haptics and offline use.
*Done when:* every watch flow works with the phone disconnected and syncs correctly afterward.

**4. Hardening.** Migrations, accessibility, small screens, time zones, battery use, install documents and release-signed Android APKs.
*Done when:* all tests pass and I can follow the install documents without help.

Don't start pattern-based alerts, weekly summaries, home screen widgets or other habits. List ideas in `docs/LATER.md`.

## Tests required

- **Domain:** day counts across time zones, daylight saving, midnight, future quit dates, no quit date, corrections, deletions and cut-down goals.
- **Sync:** every failure case listed above, using a fake transport. Use property-based or randomized ordering tests to show both sides reach the same totals.
- **Protocol:** Kotlin and Swift both decode and encode the same fixture files.
- **Database:** a migration test for every schema change, using data from the previous version.
- **Export:** round trip, wrong passphrase, corrupted file and repeated import.
- **UI:** onboarding, craving, slip and undo on Android and Wear OS. Add equivalent iOS and watchOS simulator tests where practical.

Write tests with the code, not at the end. Fix failing tests by fixing the cause, never by weakening the test.

## Start here

Inspect the environment, write `docs/PLAN.md`, list the versions you intend to use with links to where you confirmed them, and ask your questions. Then begin Milestone 0 once I reply.
