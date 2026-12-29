# Progress

Last updated 2026-12-29. **Milestone 3 (watch apps) is finished on Wear OS, except for real-device checks. The Apple Watch app is written but not compiled. Milestone 4 waits for a go-ahead.**

| Milestone | State |
| --- | --- |
| 0. Foundation | Done on Android and Wear OS. Apple apps: **not compiled** |
| 1. Engine and sync | Done. Exactly-once sync was shown on paired emulators |
| 2. Phone app | Built and checked on emulators. Mirrored alerts and spoken TalkBack need real devices |
| 3. Watch apps | Wear OS: done and checked on the emulator pair, with the tile and complication. Apple Watch: screens, haptics and complication written, **not compiled** |
| 4. Hardening | Not started |

## Later instructions, on top of the brief

- No Apple builds yet. Check that code by logic and tests until the user says otherwise.
- Follow the research and layout in the user's Claude Doc, then the redesign in UX_RESEARCH.md.
- People choose cigarettes or vapes, the price (starting at the US average) and the currency.
- Be kind after a slip, never threatening, and build pride when someone succeeds. See PSYCHOLOGY_RESEARCH.md.
- Work in this repository. It replaces the old `Smoking-app` folder.

## Next steps, in order

**Milestone 4 (hardening), as in the brief, after the user's go-ahead.** Some checks from Milestones 2 and 3 need real
devices (see "Only the user can do these").

**Only the user can do these:**

- With a real phone and watch: does an alert appear on the watch, and do its three buttons work there? The emulator pair
  mirrors no notifications at all, not even a plain system one.
- With TalkBack on a real phone: swipe through Today and a craving and listen. On the emulator, focus started in a sensible
  place and the touch targets checked had names and were at least 48 dp, but swiping and speech could not be driven.
- On a real watch: can you follow the breathing vibrations without looking? Do they go on when you lower your wrist? They
  stop if you cover the screen to turn it off (D39). Also add the tile and the complication from the watch's own menus.
- Open the CDC and 988 links by hand, run the keystore script, try real devices, and approve
  the Apple workflow (paid by the minute, started by hand only).

## What was actually run

| Check | Result |
| --- | --- |
| Shared logic tests | 90 pass, 0 fail |
| UI tests on the emulators | Phone 11 pass (before Milestone 3, which didn't change the phone screens). Watch 9 pass: every button, double taps, opening from the tile |
| Every watch action with the watch's network off | 10 events waited through a force stop and a watch restart, then arrived exactly once without opening either app. 8 more did the same in a second round |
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
| Shared iPhone Kotlin code | Compiles |
| Swift watch logic (`iosApp/WatchCore`) | 21 tests pass in Docker. Swift screens, widget and Xcode project: **not compiled**, only checked for syntax errors |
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

## Where things are

| Looking for | File |
| --- | --- |
| Why something is the way it is | [DECISIONS.md](DECISIONS.md) |
| Versions and machine setup | [PLAN.md](PLAN.md) |
| Phone and watch messages | [PROTOCOL.md](PROTOCOL.md) |
| Hand checks for sync | [SYNC_CHECKLIST.md](SYNC_CHECKLIST.md) (steps 3, 7, 9 and 10 not run) |
| Alerts on each platform | [ALERTS.md](ALERTS.md) |
| Sources for health facts and prices | [CONTENT_SOURCES.md](CONTENT_SOURCES.md) |
| Ideas not to start yet | [LATER.md](LATER.md) |
