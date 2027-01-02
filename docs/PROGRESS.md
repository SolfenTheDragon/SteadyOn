# Progress

Last updated 2027-01-01. **Milestone 4 (hardening) is finished as far as emulators allow. What is left needs real devices, the real key, or approval for Apple builds.**

| Milestone | State |
| --- | --- |
| 0. Foundation | Done on Android and Wear OS. Apple apps: **not compiled** |
| 1. Engine and sync | Done. Exactly-once sync was shown on paired emulators |
| 2. Phone app | Built and checked on emulators. Mirrored alerts and spoken TalkBack need real devices |
| 3. Watch apps | Wear OS: done and checked on the emulator pair, with the tile and complication. Apple Watch: screens, haptics and complication written, **not compiled** |
| 4. Hardening | Android and Wear OS: done on emulators. Signed builds, installs and updates were run with a throwaway key. The real key and real devices are left |

## Later instructions, on top of the brief

- No Apple builds yet. Check that code by logic and tests until the user says otherwise.
- Follow the research and layout in the user's Claude Doc, then the redesign in UX_RESEARCH.md.
- People choose cigarettes or vapes, the price (starting at the US average) and the currency.
- Be kind after a slip, never threatening, and build pride when someone succeeds. See PSYCHOLOGY_RESEARCH.md.
- The watch may have pages in the timer and one question after a craving or slip (2026-12-30, D50). This relaxes "three screens at most".
- Work in this repository. It replaces the old `Smoking-app` folder.

## Next steps, in order

1. Back up the release key, made 2026-12-31 at the user's request, then install both apps by following [ANDROID_INSTALL.md](ANDROID_INSTALL.md).
2. Better watch apps ([WATCH_RESEARCH.md](WATCH_RESEARCH.md)). Built 2026-12-30: timer pages for breathing, your plan and moving, credit and one question
   after a craving, undo for everything, a way back to a running timer (Wear OS), and today's count and daily numbers when cutting down.
   Wear OS is tested on emulators. Apple Watch has the same screens, **not compiled with Apple's tools**. The rest of step 2 and step 3 wait for the user.
3. Apple builds, on hold at the user's request (2026-12-30). The first paid run (2026-12-29) stopped after 3.5 minutes at downloading the code, so **nothing Apple was built or tested**. Cause: this
   repository uses SHA-256 commit IDs, which `actions/checkout@v4` can't download. Version 7 supports them; not run yet. The Apple code was reviewed line by line first; see "Apple review" below.

**Only the user can do these:**

- With a real phone and watch: does an alert appear on the watch, and do its three buttons work there? The emulator pair
  mirrors no notifications at all, not even a plain system one.
- With TalkBack on a real phone: swipe through Today and a craving and listen. On the emulator, focus started in a sensible
  place and the touch targets checked had names and were at least 48 dp, but swiping and speech could not be driven.
- On a real watch: can you follow the breathing vibrations without looking? Do they go on when you lower your wrist? They
  stop if you cover the screen to turn it off (D39). Also add the tile and the complication from the watch's own menus.
- Back up the key and its password in two places, then follow ANDROID_INSTALL.md on real devices. Losing either means no more updates.
- Open the CDC and 988 links by hand, and approve the Apple workflow (paid by the minute, started by hand only).

**Cutting-down schedule on the phone: built (2026-12-30).** People choose to stop all at once, cut down and then stop, or just cut
down. Four weeks is suggested and can be changed, as can every number. Today shows the count and when the next one fits. The user decided that
the app must never remind anyone to smoke. Reasons and rules: [CUTTING_DOWN_RESEARCH.md](CUTTING_DOWN_RESEARCH.md) and D60 to D65. Smoke-free and
vape-free times, a button for the stop day, and keeping these in a saved copy were added the same day (D66 to D68). The watch does not know smoke-free
times, so it then shows only the count.

**Free times and waits for vaping: built (2026-12-31).** Free times can follow waking up or bedtime, every free time has its own weekly
steps, and people who vape can set a wait between vapes. It is shown only on Today, never as an alert (D73, D74). "After I wake up" uses the usual
wake-up time. The watch shows neither. **Open question for users:** does a wait without a sound still help?

**CI and releases (2026-12-31):** CI runs the shared tests, lint, both Android builds and the Apple Watch logic on every push. Releases
are one button on GitHub, as in DrawSplay: it picks the version, signs, checks, writes the notes and publishes ([RELEASING.md](RELEASING.md)). Test
versions and releases made on the website work too, as in Burnout. The newest test version is `v0.1.2-rc4` (2027-01-01), with the prettier look and the features
below. Both files have the right key, version, checksums and proof of origin, and on an emulator the phone app updated from rc3 and kept its entry. The watch file was not installed. The first test version
was `v0.1.2-rc2`; earlier tags were removed when the history was rewritten on 2026-12-31 to take out personal details. In a public repository it also runs the phone
and watch UI tests on emulators. In
the review before going public, the app's privacy page was corrected: it left out amounts, schedule, waking hours and triggers sent to the watch.

**Open-source licenses: built (2026-12-31).** Settings > Open-source licenses shows the notices of the 236 libraries in the two Android apps. The watch
app carries the same file but has no page for it. `scripts/licenses.py` writes it and stops at a license it doesn't know. **Before sharing the Apple apps,**
their own libraries, such as Skia, must be added. The project itself has no license, by the user's decision (2026-12-31).
**Never describe a real person's habits in this repository,** not even without a name (user, 2026-12-31).
On GitHub, secret scanning, push protection and private security reports are on, and an issue form asks people to leave out health details.

**README pictures:** all phone pictures were taken again on 2027-01-01, and two of the watch on 2026-12-31, from the real screens, with made-up data. Five more were added on 2027-01-02: dark mode, the day-by-day card, getting ready and medicine. An extra Wi-Fi icon in the emulator's status bar was painted over in those five.

**Features from the effectiveness research: built on the phone (2027-01-01).** What and why: [EFFECTIVENESS_RESEARCH.md](EFFECTIVENESS_RESEARCH.md) and D75 to D84.

- Setup suggests a stop day in one week, makes the first plan, and offers one check-in a day. Help no longer gives people who vape the advice meant for smoking.
- Around the stop day: 33 short cards (some worded differently for vaping), a "Getting ready" list, and one card the day after a slip.
- Medicine: one question, an optional daily reminder, and a line about gum or lozenges during a craving for people who use them.
- New triggers and triggers in the person's own words, four exercises that take turns, and a timer that opens on what helped before.
- "Cut down, then stop" for vaping, and a wait suggested from the person's own log.

Left for later: the watch has the two new triggers but no cards, exercises or medicine. 
No study tested these features in SteadyOn, so ask the first users whether one card a day feels helpful or like too much.

**A prettier look: built on the phone (2027-01-01).** What was read and why it looks this way: "A prettier look" in [UX_RESEARCH.md](UX_RESEARCH.md),
D85 and D86. A drawn landscape that follows the time of day, a new typeface, a warm second color, icons, softer shapes and a clearer breathing
circle, in light and dark. The README has new phone pictures. The watch looks as before.

**Waiting for a decision:** whether to support other habits. The research and a proposal are in
[GENERALIZING_RESEARCH.md](GENERALIZING_RESEARCH.md). Only its two plan improvements are built (D47, D48), and they were checked at 200% text on a
320 x 533 dp screen too.

**New cravings card in History: built (2026-12-30).** It starts with "You got through 27 cravings", then says when they come and offers a
plan. The chart is behind "See the details". Reasons: [STATS_RESEARCH.md](STATS_RESEARCH.md) and D70 to D72. No study shows that it helps people quit, so ask the
first users how the page makes them feel.

## What was actually run

| Check | Result |
| --- | --- |
| A prettier look (2027-01-01) | All 49 phone UI tests pass on Android 16. The new one checks that text has at least 4.5 to 1 contrast on every background, light and dark. Eight screen checks pass on 320 x 533 dp at 200% text, before a last color change to the breathing circle. Looked at by hand on the emulator in light and dark. Lint passes and the shared code compiles for iPhone. While taking the README pictures, one setup step timed out once; it then passed 10 of 10 times, and the cause was **not found**. **Not run:** Android 8, where the typeface loads differently, real devices, TalkBack, and how any of it looks on an iPhone |
| Features from the effectiveness research (2027-01-01) | 88 domain, 50 storage and 9 protocol tests pass, 7 of them new. All 48 phone UI tests pass on Android 16, 15 of them new, one of which opens all 33 cards as someone who vapes and looks for words about smoking. Eight screen checks also pass on 320 x 533 dp at 200% text. All 17 watch UI tests pass on Wear OS 5, and lint passes. By hand on the emulator: setup, the 8 PM alarm, and both notifications with their buttons. They were set off by a command, not by waiting for the time. Found and fixed: a screen left open past midnight kept yesterday's card. Setup tests were changed to the new steps, and the check for reading room now skips dialogs that fit without scrolling. The shared code compiles for iPhone, and the 27 Swift tests pass, but the iPhone reminder was **not run** and the changed trigger list on Apple Watch was **not compiled**. **Not run:** Android 8, Wear OS 3, TalkBack, real devices, setup time by a person |
| Shared logic tests | 123 pass, 0 fail (2026-12-30, before smoke-free times and the cravings card). They include 3,000 random trips across 11 time zones where watch and phone must count the same days, and an update from the first database version with habits, events, plans, reasons and settings in it |
| UI tests on the emulators | Phone 24 pass on Android 16 (2026-12-30). An earlier set of 13 also passed on Android 8, the oldest supported; it was not run again since. Watch 17 pass on Wear OS 5 and 3, the oldest supported |
| Times after waking and before bed, and the wait between vapes (2026-12-31) | 81 domain, 50 storage and 9 protocol tests pass. All 32 phone UI tests pass on Android 16, 3 of them new. The five screen checks pass on 320 x 533 dp at 200% text, and the new pages were looked at. A label was then shortened, and only the 3 new tests ran again. The shared code compiles for iPhone but was **not run** there. **Not run:** Android 8, TalkBack, a real phone, turning the phone in the new dialogs |
| Licenses page (2026-12-31) | All 33 phone UI tests pass on Android 16, 1 of them new. Names were then shortened, and the 2 tests that open the page ran again, also on 320 x 533 dp at 200% text. That size found names that broke in two; fixed. Looked at. The signed build passed the release check, which refused a watch app without the notices. The shared code compiles for iPhone but was **not run** there |
| Smoke-free times and stop day (2026-12-30), with the code of all three sessions | 77 domain and 48 storage tests pass. All 29 phone UI tests pass on Android 16, and the four screen checks on 320 x 533 dp at 200% text. The shared code compiles for iPhone but was **not run** there. **Not run:** Android 8, TalkBack, a real phone |
| Cutting-down schedule (2026-12-30) | Shared tests: 69 domain, 45 storage and 9 protocol pass, including an update from database version 2 to 3. Phone UI: all 24 pass on Android 16, 10 of them new; after a last padding fix only the 2 tests of that screen ran again. The four screen checks also pass on 320 x 533 dp at 200% text. This found and fixed the "Logged" message covering "I smoked", where a second tap could hit Undo. The shared code compiles for iPhone but was **not run** there. **Not run:** Android 8, TalkBack, a real phone |
| Cravings card in History (2026-12-30) | All 71 domain tests pass, 2 of them new. All 29 phone UI tests pass on Android 16, 2 of them new. The 3 tests that open History also pass on 320 x 533 dp at 200% text. Looked at in light and dark; at 200% text only the top of the card was looked at, the chart was only checked by the test. **Not run:** Android 8, TalkBack, iPhone, a real phone |
| Every control on 21 phone screens and dialogs | Has its own name for a screen reader, is at least 48 dp, and breaks no word, also on a 320 x 533 dp screen at 200% text. This found and fixed: repeated "Remove" buttons, broken words, no room to read Today, and setup steps opening half-way down |
| Power cut right after a save | The old database mode lost the entry 2 of 2 times. Fixed (D41): kept 3 of 3 times. Found because a test entry had vanished |
| Signed release builds | Both signed with one throwaway key and verified. Fresh install, then an update from version 1 to 2: the phone kept its entry. A different key was refused on the phone and an older version on both, with nothing changed on the phone |
| Key script | A short password, a mismatch and an existing key were refused. A good password made a working key |
| Battery, on the emulator | No wake locks or scheduled jobs. An alert wakes the phone once at its time and nothing repeats. 0.08 s of processor time in 45 s in the background. **Not measured on real devices** |
| Color contrast | Calculated: text at least 7.5:1, outlines at least 4.1:1, in light and dark |
| Every watch action with the watch's network off | 10 events waited through a force stop and a watch restart, then arrived exactly once without opening either app. 8 more did the same in a second round |
| Entry stuck on the watch | One old answer was never delivered, even after the watch reconnected and restarted. Fixed (D49): it arrived at once, and exactly once. Watch UI tests run again on Wear OS 5: 9 pass |
| New watch screens (2026-12-30) | 17 UI tests pass on Wear OS 5 and on Wear OS 3, the oldest supported. Looked at every screen on a large watch and on the smallest round size with the largest text. A long plan was cut off there; fixed (D53) |
| Daily numbers on the watch | 2,400 random moments, with the phone near or away, matched the phone's own rules for the number, today's count and the next time. They cross midnight, a new step and the stop day |
| Way back to a running timer | On the Wear OS 5 emulator: icon on the watch face only while a timer runs outside the app, no sound or vibration, a tap returns to the timer, gone after stopping. Permission is offered once. After "Don't allow" everything else works |
| Schedule from phone to watch, on the emulator pair | A schedule made on the phone reached the watch. One entry on the watch showed "1 of 9" and the same next time on both. The answer "Coffee" reached History. Both started the new day at midnight |
| Date on Today at midnight | It stayed on yesterday while the screen was open. Fixed and seen to change. The 24 phone UI tests in that build pass |
| Lint on the watch app | Passes with 7 small warnings. It found that an old library could lose the answer to the permission question; fixed as on the phone |
| Tile and complication | Both open the timer. A second tap returns to the running timer and adds no craving. A time zone change is handled |
| Midnight with the phone away | The watch face went from 12 to 13 at once, the tile within about 18 seconds |
| Watch vibrations | Android's log shows the breathing pulses played while the screen was on. Not felt by anyone |
| Smallest round watch screen (192 dp) with the largest watch text | Looked at every screen and the tile. The clock hid the day count and "Logged."; fixed. No square screen was tried |
| Seen at 200% text | Today, craving, after a slip, plan, history and its editor, achievements, Help, top of Settings. The "History" tab broke in two and was fixed |
| Practice period, less motion, "hard week" note, reached savings goal, first day after a cigarette | Looked at, correct |
| Alert buttons on the phone | "Start timer" opens it. "Not today" kept a second alert that day silent, and the next day's came |
| Three ignored alerts | Asked once on Today. "Keep it" is remembered |
| Alerts after a restart, time zone change and app update | Still set for the same clock time, without opening the app |
| Save a copy, delete all, restore during setup | Everything came back through the real file picker, and the watch followed |
| Help buttons | Dialer opens with 1-800-784-8669 and 988, messages opens a new conversation. Nothing dialed or sent. The prefilled text and the links were checked only by the automated test |
| Phone and watch release builds | Build, also with the latest code. An earlier phone one was signed with a test key and ran on the emulator |
| Shared iPhone Kotlin code | Compiles for iPhone and simulator. The new storage test for the simulator also compiles but **has not run** |
| Swift watch logic (`iosApp/WatchCore`) | 27 tests pass with Swift 6.3.3 on Windows, with small replacements for four file calls that Windows lacks. The Apple-only `F_FULLFSYNC` line was not compiled |
| Swift apps and widget | Type-checked again 2026-12-30 in strict mode against hand-written stand-ins for Apple's modules, no errors. **Not compiled with Apple's SDK** |
| New user to first passed craving | 1 min 41 s, tapped by a script |
| Update from the Milestone 1 build | Kept all 8 events |
| Craving timer after a force-stop | Kept running |
| Delete all my data | Phone went back to setup and the watch cleared |
| Slip, plan and Undo | Totals restored |
| Vapes, euros, cut-down goal, dark mode | Looked at on the emulator. Amounts checked by hand |
| Check-in alert | Arrived about a minute late, with discreet text. "All good" logged one check-in |
| Start-up time | 2.6 to 3.7 s for a release build on a very busy PC. **Not measured on a real phone** |

Debug builds froze twice at first launch right after installing ("isn't responding"). The traces showed ordinary
drawing on an overloaded PC, not the app's own code. Release builds have not done it. Watch for it on a real phone.

## Apple review (2026-12-29)

Nothing here has been built with Apple's tools or run. Found and fixed:

- **The iPhone app would have stopped at launch.** Compose requires a setting in Info.plist that was written in a form
  Xcode ignores.
- The watch app was not marked as a watch app, for the same reason, and its version differed from the phone's.
- Answering an alert could crash the app, because iOS was told "done" on the wrong thread.
- Alerts had no sound, and never came on phones set to a non-Western calendar.
- A reinstalled watch app could stay on "Open SteadyOn on your phone", and an older update could replace a newer one.
- The watch face didn't update until the watch app was opened. The app now wakes for updates from the phone.
- Breathing taps could stop when the wrist dropped, if the timer was opened from the watch face.
- The newest entry could be lost with a flat battery (D44).
- App icons, screen rotation and the watch-face switch were missing from the project.
- The Apple workflow now also checks that both apps stay open, that the watch app is inside the iPhone app with matching
  versions, runs a storage test in the simulator and builds for real devices.

Most likely to need another fix on the first real build: the Swift screens, where a stand-in differs from Apple's SDK,
and linking the Kotlin framework, which Windows can't do.

## Open questions for real users

- Does "I slipped" feel all right?
- Does the card for reaching a total feel warm, or patronizing?
- Someone who chooses "Today" is credited from midnight, even if they smoked that morning. Is that acceptable?

## Working here

In Git Bash, from the project folder:

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
./gradlew.bat :shared:domain:jvmTest :shared:protocol:jvmTest :shared:data:jvmTest --max-workers=3
./gradlew.bat :androidApp:assembleDebug :wearApp:assembleDebug --max-workers=3
```

**UI tests** draw the real screens with their own temporary data, so the installed app's data is safe. Run them like this, not
with `connectedAndroidTest`, which uninstalls the app and its history afterward. For the watch, use `wearApp` and port 5556:

```bash
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
./gradlew.bat :androidApp:assembleDebug :androidApp:assembleDebugAndroidTest --max-workers=3
"$ADB" -s emulator-5554 install -r -t androidApp/build/outputs/apk/debug/androidApp-debug.apk
"$ADB" -s emulator-5554 install -r -t androidApp/build/outputs/apk/androidTest/debug/androidApp-debug-androidTest.apk
"$ADB" -s emulator-5554 shell am instrument -w dev.steadyon.app.test/androidx.test.runner.AndroidJUnitRunner
```

`local.properties` holds the Android SDK location and is not in Git. On another computer, create it or open the project
in Android Studio.

**Emulators** (already created and paired on the main PC): start `SteadyOn_Phone` on port 5554 and `SteadyOn_Watch` on
port 5556. If they stop talking after a restart:

```bash
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
"$ADB" -s emulator-5554 forward tcp:5601 tcp:5601
MSYS_NO_PATHCONV=1 "$ADB" -s emulator-5556 shell am broadcast -a com.google.android.gms.wearable.EMULATOR --es operation refresh-emulator-connection
```

**Tapping through the app:** `python scripts/ui.py 5554 "tap=Settings" show "shot=screen.png"`. Run one at a time per device.

**Tile and complication on the watch emulator:** run these with `adb -s emulator-5556 shell`. Not every watch face has a free slot; this one does.

```bash
am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component dev.steadyon.app/dev.steadyon.wear.CravingTile
am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0
FACE=com.google.android.wearable.watchface.rwf/com.google.android.wearable.watchface.accessible.AccessibleWatchFaceService
am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation set-watchface --ecn component $FACE
am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation set-complication --ecn component dev.steadyon.app/dev.steadyon.wear.DaysComplication --ecn watchface $FACE --ei slot 0 --ei type 3
```

**Known traps**

- To really cut the watch off, use `cmd connectivity airplane-mode enable` and `svc wifi disable` on the watch. Removing
  the port forward alone leaves the old connection working.
- After `am force-stop`, Android ignores taps on the app's complication and sends it no broadcasts until it is opened.

- If an emulator dies while starting, add `-no-window -no-audio -no-snapshot -gpu swiftshader_indirect`. That fixed it on 2026-12-29.
- Restarting the phone emulator drops its link to the watch. Run the two commands above again.
- To test alerts, turn off `auto_time` and move the clock with `adb shell cmd alarm set-time <milliseconds>`.
- Android does not speed up debug builds, so judge speed only on release builds, after
  `adb shell cmd package compile -m speed -f dev.steadyon.app`.
- Phone and watch must be signed with the same key or they won't connect.
- `androidx.fragment` is pinned because Play services asks for a version that breaks the file picker.
- Don't edit sources while Gradle is compiling them.
- Check free disk space before starting emulators. Each new one takes 7 to 8 GB. On 2026-12-29 the disk filled up. The
  `SteadyOn_Watch_API30` emulator was scrambled (reset since) and Docker stopped answering, probably for the same reason.
- UI tests must not close their database while a screen is still open. That crashes SQLite.
- A watch emulator that is plugged in opens its charging screen a few seconds after starting, on top of any test ("No compose hierarchies found").
  CI first runs `adb shell dumpsys battery unplug`. With that, 8 of 8 runs passed; without it, 5 of 8 failed, four of them for this reason.
- To save a picture of each screen while testing, add `-e shots true` after `-w`. They land in the app's `files/shots`.

## Where things are

| Looking for | File |
| --- | --- |
| Why something is the way it is | [DECISIONS.md](DECISIONS.md) |
| Versions and machine setup | [PLAN.md](PLAN.md) |
| Watch research and proposal | [WATCH_RESEARCH.md](WATCH_RESEARCH.md) |
| Phone and watch messages | [PROTOCOL.md](PROTOCOL.md) |
| Hand checks for sync | [SYNC_CHECKLIST.md](SYNC_CHECKLIST.md) (steps 3, 7, 9 and 10 not run) |
| What would help most, and the best defaults | [EFFECTIVENESS_RESEARCH.md](EFFECTIVENESS_RESEARCH.md) |
| Cutting down: research and rules | [CUTTING_DOWN_RESEARCH.md](CUTTING_DOWN_RESEARCH.md) |
| Releases and the signing key | [RELEASING.md](RELEASING.md) |
| Alerts on each platform | [ALERTS.md](ALERTS.md) |
| Sources for health facts and prices | [CONTENT_SOURCES.md](CONTENT_SOURCES.md) |
| Ideas not to start yet | [LATER.md](LATER.md) |
