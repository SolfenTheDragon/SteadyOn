# Progress

Last updated 2026-12-29. **Milestone 2 (phone app) is built but not signed off.** Start at "Next steps".

| Milestone | State |
| --- | --- |
| 0. Foundation | Done on Android and Wear OS. Apple apps: **not compiled** |
| 1. Engine and sync | Done. Exactly-once sync was shown on paired emulators |
| 2. Phone app | All screens built. Checks below still missing |
| 3. Watch apps | Basic three-screen watch app works. Tile and complication not started. Haptics are written but not felt on a real watch |
| 4. Hardening | Not started |

## Later instructions, on top of the brief

- No Apple builds yet. Check that code by logic and tests until the user says otherwise.
- Follow the research and layout in the user's Claude Doc, then the redesign in UX_RESEARCH.md.
- People choose cigarettes or vapes, the price (starting at the US average) and the currency.
- Be kind after a slip, never threatening, and build pride when someone succeeds. See PSYCHOLOGY_RESEARCH.md.
- Work in this repository. It replaces the old `Smoking-app` folder.

## Next steps, in order

**Finish Milestone 2**

1. Screens nobody has looked at: the first day after the last fix (no "0 compared with 0" line, no midnight note after
   a cigarette). Then 200% text, TalkBack, less motion, practice period, editing history, the "hard week"
   note after three slip days, the savings goal once reached.
2. Alerts: a SteadyOn alert shown on the watch and its buttons there; "Start timer" and "Not today"; rescheduling after
   a restart, time zone change and app update; the question after three ignored alerts.
3. Restore a copy with "Restore a copy". Exporting worked; importing has only been tested by automated tests.
4. Buttons on the Help page and "Tell someone".
5. Write the UI tests the brief asks for (setup, craving, slip, undo) on Android and Wear OS. **None exist yet.**
6. On iPhone, "Not today" does not yet do what it does on Android. Fix before the first Apple build.
7. Give the end-of-milestone report, then wait for a go-ahead.

**Then:** Milestone 3 and 4, as in the brief.

**Only the user can do these:** open the CDC and 988 links by hand, run the keystore script, try real devices, and approve
the Apple workflow (paid by the minute, started by hand only).

## What was actually run

| Check | Result |
| --- | --- |
| Shared logic tests | 85 pass, 0 fail |
| Phone and watch release builds | Build. The phone one was signed with a test key and ran on the emulator |
| Shared iPhone Kotlin code | Compiles, before the last small change to Today |
| Swift watch logic (`iosApp/WatchCore`) | 18 tests passed in Docker earlier. Swift screens, widget and Xcode project: not compiled |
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

**Known traps**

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
| Hand checks for sync | [SYNC_CHECKLIST.md](SYNC_CHECKLIST.md) (steps 3, 5-7, 9 and 10 not run) |
| Alerts on each platform | [ALERTS.md](ALERTS.md) |
| Sources for health facts and prices | [CONTENT_SOURCES.md](CONTENT_SOURCES.md) |
| Ideas not to start yet | [LATER.md](LATER.md) |
