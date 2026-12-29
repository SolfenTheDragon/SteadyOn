# Manual sync checklist

For a paired phone and watch with both apps installed. Counts must match on both devices after each step, and each
tap must add exactly one. Write "not run" for anything you skip.

| # | Do this | Expect |
| --- | --- | --- |
| 1 | On the phone, tap "Use sample settings" | The watch stops asking for setup and shows 5 days |
| 2 | Tap "Log passed craving" on the watch once | Watch count rises at once; the phone follows within seconds; "Waiting to sync" goes away |
| 3 | Tap "Log a passed craving" on the phone once | The watch count rises by one |
| 4 | Turn off Bluetooth **and Wi-Fi** on the phone. Tap three times on the watch | Watch count rises by three and shows "Waiting to sync" |
| 5 | Turn them back on without opening either app | Phone count rises by exactly three |
| 6 | Repeat step 4, then restart the watch before reconnecting | The three taps are still there and arrive once |
| 7 | Repeat step 4, then restart the phone, unlock it and reconnect | They arrive once, without opening the phone app |
| 8 | Tap once on the watch, then close the watch app at once by swiping | It still arrives once |
| 9 | Swipe the phone app away from recents, then tap on the watch | It still arrives once |
| 10 | Tap five times quickly on the watch | Both counts rise by exactly five |

Bluetooth off alone isn't enough for step 4: Android may carry the data over Wi-Fi or the internet, end-to-end
encrypted. Also, **Force stop** in Android settings blocks an app from receiving anything until it is opened again.
This is an Android rule; the watch keeps its events until then.

## Results on emulators, 2026-12-29

Phone: Android 16. Watch: Wear OS, Android 14 image. Counts read from the phone's database and the watch's queue.

| Check | Result |
| --- | --- |
| Phone's existing data appears on the watch | Passed |
| One tap on the watch arrives once | Passed: 1 new event, queue empty |
| Answer given while disconnected waits on the watch | Passed: 1 waiting, nothing on the phone |
| It survives a force stop of the watch app while disconnected | Passed |
| It arrives once after reconnecting | Passed, after refreshing the emulator link (below) |
| Milestone 3: ten events made with the watch's network off, then a watch restart (steps 5 and 6) | Passed: each arrived once, with neither app opened |
| Steps 3, 7, 9 and 10, and anything on real devices | **Not run** |

After the cut, Google's service kept a dead network connection open and did not redial within a minute. The refresh
command below fixed it. Real watches use Bluetooth, so check steps 4 to 7 on real devices.

## Pairing two emulators without Android Studio

The phone needs the Google Pixel Watch app from the Play Store.

```
adb -s <phone> forward tcp:5601 tcp:5601
adb -s <phone> shell am start -n com.google.android.apps.wear.companion/.EmulatorActivity --es emulator-name <watch AVD>
adb -s <watch> shell am broadcast -a com.google.android.gms.wearable.EMULATOR --es operation refresh-emulator-connection
```

Run the first line again whenever the phone emulator or adb restarts.
